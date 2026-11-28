"""End-to-end test: checkout website Magnum -> B2C CRM (public/index.html).

Menjalankan aplikasi asli di Chromium headless dan menguji alur nyata:
checkout pelanggan baru, pembelian ulang, anti-duplikasi, batal/refund,
Loyalty Level (Bronze/Silver/Gold), dashboard/laporan, hak akses Admin/Staff,
persistensi setelah logout/login, serta tampilan HP & desktop.

Cara menjalankan (dari root repo):
    pip install playwright && python -m playwright install chromium
    python tests/e2e/b2c_crm_test.py            # tambahkan --shots <folder> untuk screenshot

Exit code 0 = semua lulus.
"""
import argparse
import contextlib
import functools
import http.server
import json
import os
import socketserver
import sys
import threading
import time

from playwright.sync_api import sync_playwright

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', 'public'))
RESULTS = []


def check(name, cond, detail=''):
    RESULTS.append((name, bool(cond), detail))
    print(('PASS ' if cond else 'FAIL ') + name + (f'  [{detail}]' if detail else ''), flush=True)


@contextlib.contextmanager
def serve(directory):
    handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=directory)
    handler.log_message = lambda *a, **k: None
    httpd = socketserver.TCPServer(('127.0.0.1', 0), handler)
    t = threading.Thread(target=httpd.serve_forever, daemon=True)
    t.start()
    try:
        yield f'http://127.0.0.1:{httpd.server_address[1]}/index.html'
    finally:
        httpd.shutdown()


class App:
    def __init__(self, page, url):
        self.p, self.url, self.errors = page, url, []
        page.on('pageerror', lambda e: self.errors.append(str(e)))

    def js(self, expr):
        return self.p.evaluate(expr)

    def open(self, hash_=''):
        self.p.goto(self.url + hash_)
        self.p.wait_for_function('typeof B2C !== "undefined" && typeof renderApp === "function"')

    def go_hash(self, hash_):
        self.js(f'location.hash = {json.dumps(hash_)}')
        self.p.wait_for_timeout(150)

    def checkout(self, name, email, phone, items=((1, 1),), city='Jakarta Selatan', pay=True, method='QRIS'):
        """Pelanggan memilih produk -> checkout lewat formulir asli -> (opsional) konfirmasi bayar."""
        self.go_hash('products')
        for pid, qty in items:
            self.js(f'AppState.addToCart({pid}, {qty}, false)')
        self.go_hash('checkout')
        self.p.fill('#co-name', name)
        self.p.fill('#co-phone', phone)
        self.p.fill('#co-email', email)
        self.p.fill('#co-address', 'Jl. Pengujian No. 1')
        self.p.fill('#co-city', city)
        if method != 'QRIS':
            self.p.check(f'input[name=payment_method][value="{method}"]')
        self.p.click('#checkout-form button[type=submit]')
        self.p.wait_for_function('location.hash.startsWith("#payment")')
        order_no = self.js('AppState.pageParams.order')
        if pay:
            self.p.click('button:has-text("Saya Sudah Membayar")')
            self.p.wait_for_function('location.hash.startsWith("#order-success")')
        return order_no

    def cust(self, email):
        return self.js(f'''(() => {{ const r = B2C.findCustomer({{ email: {json.dumps(email)} }}); if (!r) return null;
            const x = B2C.compute().byId[r.c.id]; return {{ id: r.c.id, code: r.c.customer_code, count: x.count, level: x.level,
            spent: x.spent, orders: x.orders.length, progress: x.progress, segment: x.segment, alt_emails: r.c.alt_emails }}; }})()''')

    def login(self, ident, pw):
        self.js('AppState.user = null; localStorage.removeItem("magnum_crm_active_session_v1")')
        self.go_hash('crm-auth')
        self.p.fill('#login-id', ident)
        self.p.fill('#login-pw', pw)
        self.p.click('button[type=submit]:has-text("Masuk Sekarang")')
        self.p.wait_for_timeout(300)

    def crm(self, module, **params):
        self.js(f'AppState.currentPage = "crm"; location.hash = "crm"; Object.assign(AppState.b2c, {json.dumps(params)}); AppState.crmModule = {json.dumps(module)}; renderApp()')
        self.p.wait_for_timeout(120)

    def text(self):
        return self.p.inner_text('#app')


def run(shots):
    with serve(ROOT) as url, sync_playwright() as pw:
        browser = pw.chromium.launch()
        ctx = browser.new_context(viewport={'width': 1366, 'height': 900}, accept_downloads=True)
        page = ctx.new_page()
        app = App(page, url)

        # ---------- 0. Migrasi data lama (seperti di browser yang sudah memakai CRM) ----------
        # Simulasikan browser yang sudah memakai CRM versi lama: DB v3 tanpa field B2C +
        # satu pesanan checkout lama (format kode lama, tanpa customer_type).
        app.open()
        app.js('''(() => {
          localStorage.removeItem(DB_KEY);
          const d = { products: INITIAL_PRODUCTS, users: INITIAL_USERS, companies: INITIAL_COMPANIES, contacts: INITIAL_CONTACTS,
            deals: INITIAL_DEALS, tasks: INITIAL_TASKS, activities: INITIAL_ACTIVITIES, inventory_logs: INITIAL_INVENTORY_LOGS,
            orders: JSON.parse(JSON.stringify(INITIAL_ORDERS)), customers_b2c: INITIAL_B2C, tickets: INITIAL_TICKETS, settings: INITIAL_SETTINGS };
          d.orders.unshift({ id: 1764300000000, order_number: 'MGN-ORD-20261101-1234', customer_name: 'Pelanggan Lama', customer_phone: '081399990000',
            customer_email: 'lama@example.com', shipping_address: 'Jl. Lama 1, Surabaya 60111', items: [{ product_id: 4, product_name: 'Magnum Double Chocolate Luxe', flavor: '', price: 28000, qty: 3 }],
            total_amount: 99000, payment_method: 'QRIS', user_id: null, created_at: '2026-11-01T10:00:00.000Z', order_status: 'Diproses', payment_status: 'Lunas', tracking_number: 'MGN-123456' });
          localStorage.setItem(DB_KEY, JSON.stringify(d));
        })()''')
        app.open()
        seed = app.js('db.getOrders().length')
        budi = app.cust('pelanggan@gmail.com')
        lama = app.cust('lama@example.com')
        check('Migrasi: pesanan lama dipertahankan', seed == 3, str(seed))
        check('Migrasi: pesanan B2C lama (Budi) tertaut ke profil & dihitung Bronze',
              budi and budi['orders'] == 1 and budi['level'] == 'Bronze', str(budi))
        check('Migrasi: pesanan checkout lama otomatis membuat profil', lama and lama['count'] == 1 and lama['spent'] == 99000, str(lama))
        codes = app.js('db.data.customers_b2c.map(c => c.customer_code)')
        check('Customer ID unik', len(codes) == len(set(codes)), str(codes))
        check('Migrasi: pesanan B2B tidak masuk B2C',
              app.js('db.getOrders().find(o => o.customer_type === "B2B").b2c_customer_id') is None)
        app.open()
        check('Membuka ulang tidak menggandakan profil/riwayat', app.js('db.data.customers_b2c.length') == 3 and app.cust('lama@example.com')['count'] == 1)
        check('Halaman awal tanpa error JavaScript', not app.errors, '; '.join(app.errors))

        # ---------- Fitur lama tetap berjalan ----------
        app.login('@admin', 'admin123')
        check('Login Admin lewat formulir', app.js('AppState.user && AppState.user.role') == 'Admin')
        app.errors.clear()
        for m in ['dashboard', 'orders', 'customers', 'companies', 'contacts', 'deals', 'tasks', 'products', 'inventory', 'reports', 'settings']:
            app.crm(m)
        check('Semua modul CRM lama terbuka tanpa error', not app.errors, '; '.join(app.errors))
        app.js('AppState.logout()')

        # ---------- 1-3. Pelanggan baru membeli ----------
        n_cust0 = app.js('db.data.customers_b2c.length')
        app.errors.clear()
        o1 = app.checkout('Sinta Pengujian', 'sinta.uji@example.com', '0812-1111-2222', items=((2, 2), (1, 1)), pay=False)
        check('Checkout → halaman pembayaran tanpa error', not app.errors and 'Instruksi Pembayaran' in app.text(), '; '.join(app.errors))
        c = app.cust('sinta.uji@example.com')
        check('Pelanggan baru otomatis dibuat di B2C CRM', c is not None and app.js('db.data.customers_b2c.length') == n_cust0 + 1, str(c))
        check('Customer ID otomatis', c and c['code'].startswith('CUST-'), c and c['code'])
        o = app.js(f'db.getOrderByNumber({json.dumps(o1)})')
        check('Transaksi masuk Purchase History (tertaut ke profil)', o['b2c_customer_id'] == c['id'])
        check('Item tersimpan dengan SKU & diskon', o['items'][0]['sku'] == 'MGN-ALM-02' and o['items'][0]['discount_amount'] > 0, json.dumps(o['items'][0]))
        check('Pesanan pending belum dihitung loyalty', c['count'] == 0 and c['level'] is None, str(c))
        app.go_hash(f'payment?order={o1}')
        page.click('button:has-text("Saya Sudah Membayar")')
        page.wait_for_function('location.hash.startsWith("#order-success")')
        c = app.cust('sinta.uji@example.com')
        check('Setelah bayar Lunas → 1 transaksi berhasil, level Bronze', c['count'] == 1 and c['level'] == 'Bronze', str(c))
        check('Progres menuju Silver ditampilkan benar', c['progress']['needed'] == 10 and c['progress']['next'] == 'Silver', str(c['progress']))

        # ---------- Keranjang yang belum checkout tidak dibuat transaksi ----------
        n_orders = app.js('db.getOrders().length')
        app.go_hash('products')
        app.js('AppState.addToCart(3, 2, false)')
        app.go_hash('cart')
        check('Keranjang belum checkout tidak membuat transaksi/pelanggan',
              app.js('db.getOrders().length') == n_orders and app.js('db.data.customers_b2c.length') == n_cust0 + 1)
        app.js('AppState.clearCart()')

        # ---------- Anti transaksi ganda ----------
        app.go_hash('products')
        app.js('AppState.addToCart(1, 1, false)')
        app.go_hash('checkout')
        page.fill('#co-name', 'Sinta Pengujian'); page.fill('#co-phone', '081211112222')
        page.fill('#co-email', 'sinta.uji@example.com'); page.fill('#co-address', 'Jl. Pengujian No. 1')
        n_orders = app.js('db.getOrders().length')
        app.js('const f = document.getElementById("checkout-form"); f.requestSubmit(); try { f.requestSubmit(); } catch (e) {}')
        page.wait_for_timeout(300)
        check('Klik ganda checkout hanya membuat 1 pesanan', app.js('db.getOrders().length') == n_orders + 1)
        last = app.js('db.getOrders()[0]')
        dup = app.js(f'db.createOrder({{ ...{json.dumps({k: last[k] for k in ["customer_name", "customer_email", "customer_phone", "items", "total_amount", "payment_method", "checkout_token", "customer_type"]})} }}).order_number')
        check('Submit ulang dengan token checkout sama mengembalikan pesanan yang sama', dup == last['order_number'] and app.js('db.getOrders().length') == n_orders + 1)
        app.js(f'db.updateOrder({last["id"]}, {{ payment_status: "Lunas", order_status: "Diproses" }})')
        app.js(f'db.updateOrder({last["id"]}, {{ payment_status: "Lunas" }})')
        app.js('B2C.syncAll("status")')
        check('Sinkronisasi ulang / update berulang tidak menggandakan hitungan', app.cust('sinta.uji@example.com')['count'] == 2)

        # ---------- 4-6. Pelanggan lama membeli lagi (email beda huruf, HP format +62, lalu HP saja) ----------
        app.checkout('SINTA P.', 'Sinta.Uji@Example.com', '+62 812 1111 2222')
        app.checkout('Sinta', 'sinta.kantor@example.com', '6281211112222')
        c = app.cust('sinta.uji@example.com')
        n_same = app.js('db.data.customers_b2c.filter(c => c.email === "sinta.uji@example.com" || (c.alt_emails||[]).includes("sinta.kantor@example.com")).length')
        check('Pembelian ulang masuk ke profil lama (email & no. HP dicocokkan)', c['orders'] == 4 and c['count'] == 4, str(c))
        check('Tidak ada pelanggan duplikat untuk orang yang sama', n_same == 1 and 'sinta.kantor@example.com' in (c['alt_emails'] or []), str(n_same))
        nums = app.js('db.getOrders().map(o => o.order_number)')
        check('Tidak ada Order ID duplikat', len(nums) == len(set(nums)))

        # Customer ID (akun website) sebagai identitas utama
        app.js('AppState.setSession(db.register("Rudi Akun", "rudi.akun@example.com", "081377778888", "rahasia1", "Customer").user)')
        o_acc = app.checkout('Rudi (alamat kantor)', 'email.lain@example.com', '089900001111')
        rudi_acc = app.js('B2C.findCustomer({ user_id: AppState.user.id })')
        check('Akun pelanggan login dicocokkan via Customer ID (bukan buat profil baru)',
              rudi_acc and app.js(f'db.getOrderByNumber({json.dumps(o_acc)}).b2c_customer_id') == rudi_acc['c']['id'] and rudi_acc['by'] == 'customer_id', str(rudi_acc and rudi_acc['by']))
        app.js('AppState.logout()')

        # ---------- 7. Batal & refund lewat modul Orders CRM (UI asli) ----------
        app.login('@admin', 'admin123')
        app.crm('orders')
        sinta_orders = app.js('db.getOrders().filter(o => o.customer_email && o.customer_email.toLowerCase().startsWith("sinta")).map(o => o.id)')
        target = sinta_orders[0]
        page.select_option(f'select[onchange="updateCrmPaymentStatus({target}, this.value)"]', 'Dibatalkan')
        page.wait_for_timeout(150)
        c = app.cust('sinta.uji@example.com')
        check('Pesanan dibatalkan: tidak dihitung & tidak dihapus', c['count'] == 3 and c['orders'] == 4 and app.js(f'!!db.getOrders().find(o => o.id === {target})'), str(c))
        page.select_option(f'select[onchange="updateCrmPaymentStatus({target}, this.value)"]', 'Lunas')
        page.wait_for_timeout(150)
        target2 = sinta_orders[1]
        page.select_option(f'select[onchange="updateCrmPaymentStatus({target2}, this.value)"]', 'Refund')
        page.wait_for_timeout(150)
        c = app.cust('sinta.uji@example.com')
        st = app.js(f'B2C.orderState(db.getOrders().find(o => o.id === {target2}))')
        check('Refund: status diperbarui & hitungan dikoreksi', st == 'refunded' and c['count'] == 3, f'{st} {c}')
        check('Riwayat status pesanan tersimpan', app.js(f'db.getOrders().find(o => o.id === {target}).status_history.length') >= 2)

        # ---------- 8-9. Loyalty Level otomatis Bronze → Silver → Gold ----------
        email = 'gold.uji@example.com'
        levels = {}
        t0 = time.time()
        for i in range(1, 32):
            app.checkout('Gilang Gold', email, '085700000031', items=((1 + i % 6, 1),))
            levels[i] = app.cust(email)
        check('5 pembelian = Bronze', levels[5]['level'] == 'Bronze')
        check('10 pembelian = Bronze, progres "1 transaksi lagi menuju Silver"', levels[10]['level'] == 'Bronze' and levels[10]['progress']['needed'] == 1)
        check('11 pembelian = Silver', levels[11]['level'] == 'Silver')
        check('15 pembelian = Silver, progres 16 lagi menuju Gold', levels[15]['level'] == 'Silver' and levels[15]['progress']['needed'] == 16, str(levels[15]['progress']))
        check('30 pembelian = Silver', levels[30]['level'] == 'Silver')
        check('31 pembelian = Gold (level tertinggi)', levels[31]['level'] == 'Gold' and levels[31]['progress']['next'] is None and levels[31]['progress']['pct'] == 100)
        print(f'  (31 checkout lewat UI dalam {time.time() - t0:.1f}s)')
        gid = levels[31]['id']
        # 45 pembelian (contoh brief) via jalur pesanan yang sama
        for i in range(14):
            app.js(f'(() => {{ const o = db.createOrder({{ customer_type: "B2C", customer_name: "Gilang Gold", customer_email: "{email}", customer_phone: "085700000031", items: [{{ product_id: 1, product_name: "Magnum Classic Belgian Chocolate", sku: "MGN-CLS-01", price: 22000, qty: 1 }}], total_amount: 37000, payment_method: "QRIS", payment_status: "Menunggu Pembayaran", order_status: "Pending" }}); db.updateOrder(o.id, {{ payment_status: "Lunas", order_status: "Diproses" }}); }})()')
        c = app.cust(email)
        check('45 pembelian = Gold', c['count'] == 45 and c['level'] == 'Gold', str(c['count']))
        hist = app.js(f'db.data.b2c_level_history.filter(h => h.customer_id === {gid}).map(h => (h.from_level||"-") + ">" + h.to_level).reverse()')
        check('Riwayat perubahan level tersimpan (Bronze → Silver → Gold)', hist == ['->Bronze', 'Bronze>Silver', 'Silver>Gold'], str(hist))
        # refund menurunkan level
        g_orders = app.js(f'db.getOrders().filter(o => o.b2c_customer_id === {gid}).map(o => o.id)')
        for oid in g_orders[:15]:
            app.js(f'db.updateOrder({oid}, {{ payment_status: "Refund" }})')
        c = app.cust(email)
        hist = app.js(f'db.data.b2c_level_history.filter(h => h.customer_id === {gid})[0]')
        check('Refund atas transaksi yang dihitung → level dihitung ulang (Gold → Silver)', c['count'] == 30 and c['level'] == 'Silver' and hist['to_level'] == 'Silver' and hist['from_level'] == 'Gold', f"{c['count']} {c['level']}")

        # ---------- 10. Dashboard, halaman B2C & laporan ikut diperbarui ----------
        app.errors.clear()
        stats = app.js('(() => { const { customers, orders } = B2C.compute(); return { customers: customers.length, success: orders.filter(o => B2C.orderState(o) === "success").length }; })()')
        app.crm('b2c-dashboard')
        kpi = app.js('Object.fromEntries([...document.querySelectorAll("#app .grid > div")].filter(d => d.children.length >= 2).map(d => [d.children[0].innerText.trim(), d.children[1].innerText.trim()]))')
        check('Dashboard B2C menampilkan total pelanggan & transaksi dari data asli',
              kpi.get('TOTAL PELANGGAN', kpi.get('Total Pelanggan')) == str(stats['customers']) and kpi.get('TOTAL TRANSAKSI', kpi.get('Total Transaksi')) == str(stats['success']), f'{stats} {kpi}')
        for m in ['b2c-customers', 'b2c-purchases', 'b2c-loyalty', 'b2c-segments', 'b2c-analytics', 'b2c-followups', 'b2c-support', 'b2c-reports']:
            app.crm(m)
        app.crm('b2c-profile', customerId=gid)
        check('Profil menampilkan badge & progres', 'Silver' in app.text() and 'menuju Gold' in app.text())
        for tab in ['orders', 'products', 'comms', 'notes', 'followups', 'tickets', 'activity']:
            app.crm('b2c-profile', customerId=gid, profileTab=tab)
        rep_rows = {}
        for r in ['growth', 'transactions', 'sales', 'active', 'new', 'loyal', 'repeat', 'products', 'levels']:
            app.crm('b2c-reports', reportType=r)
            rep_rows[r] = app.js(f'b2cBuildReport("{r}", "", "").rows.length')
        check('Semua halaman B2C & 9 laporan terbuka tanpa error', not app.errors, '; '.join(app.errors))
        check('Laporan berisi data transaksi asli', rep_rows['transactions'] == stats['success'] + app.js('B2C.compute().orders.filter(o => B2C.orderState(o) !== "success").length') and rep_rows['levels'] == 4, str(rep_rows))
        with page.expect_download() as dl:
            page.click('button:has-text("Ekspor CSV")')
        check('Ekspor laporan CSV berfungsi', dl.value.suggested_filename.endswith('.csv'), dl.value.suggested_filename)
        app.crm('b2c-customers', search='gilang')
        check('Pencarian pelanggan', 'Gilang Gold' in app.text() and 'Sinta' not in app.text())
        app.crm('b2c-customers', search='', level='Bronze')
        check('Filter Loyalty Level', 'Sinta Pengujian' in app.text() and 'Gilang Gold' not in app.text())
        app.js('b2cResetFilters()')

        # ---------- Follow-up, catatan, keluhan (Admin) ----------
        sid = app.cust('sinta.uji@example.com')['id']
        app.crm('b2c-profile', customerId=sid, profileTab='notes')
        page.fill('#b2c-note-text', 'Suka varian Almond, kirim info promo.')
        page.click('button:has-text("Tambah Catatan")')
        page.click('button:has-text("+ Follow-up")')
        page.fill('#b2c-fu-title', 'Tawarkan promo Almond')
        page.click('button:has-text("Simpan Follow-up")')
        app.crm('b2c-profile', customerId=sid, profileTab='tickets')
        page.click('button:has-text("Catat Keluhan")')
        page.select_option('#b2c-tk-order', index=1)
        page.fill('#b2c-tk-desc', 'Es krim sedikit meleleh saat diterima.')
        page.click('button:has-text("Simpan Tiket")')
        tk = app.js(f'db.data.tickets.find(t => t.customer_id === {sid})')
        check('Catatan, follow-up & tiket tersimpan dan terhubung ke profil',
              app.js(f'db.data.b2c_notes.some(n => n.customer_id === {sid})') and app.js(f'db.data.b2c_followups.some(f => f.customer_id === {sid})')
              and tk and tk['ticket_no'].startswith('TKT-') and tk['order_number'].startswith('MGN-ORD'), str(tk and tk['ticket_no']))

        # ---------- Tiket dari Customer Portal ikut masuk ----------
        app.js('AppState.setSession(db.getUsers().find(u => u.email === "rudi.akun@example.com"))')
        app.js('db.createTicket({ user_id: AppState.user.id, sender_name: "Rudi Akun", sender_email: "rudi.akun@example.com", category: "Pengiriman", subject: "Kapan sampai?", description: "Pesanan belum sampai" })')
        t_portal = app.js('db.data.tickets[0]')
        check('Tiket dari Customer Portal otomatis tertaut ke profil', t_portal['customer_id'] == rudi_acc['c']['id'] and t_portal['support_status'] == 'Open')

        # ---------- 11. Hak akses Staff ----------
        app.login('#internal', 'internal123')
        check('Login Staff', app.js('AppState.user.role') == 'Staff')
        app.crm('b2c-segments')
        check('Staff tidak bisa mengubah aturan segmentasi', page.is_disabled('#b2c-rule-loyal_min_orders') and 'Simpan Aturan' not in app.text())
        app.crm('b2c-profile', customerId=sid)
        page.click('button:has-text("Edit Profil")')
        check('Staff: nama/email & kategori terkunci, telepon boleh diedit',
              page.is_disabled('#b2c-edit-full_name') and page.is_disabled('#b2c-edit-category') and not page.is_disabled('#b2c-edit-phone'))
        page.fill('#b2c-edit-city', 'Bandung')
        page.click('button:has-text("Simpan Perubahan")')
        check('Staff dapat mengedit informasi yang diizinkan', app.js(f'db.data.customers_b2c.find(c => c.id === {sid}).city') == 'Bandung')
        app.crm('b2c-profile', customerId=sid, profileTab='notes')
        page.fill('#b2c-note-text', 'Catatan dari staff.')
        page.click('button:has-text("Tambah Catatan")')
        check('Staff dapat menambahkan catatan', app.js(f'db.data.b2c_notes.filter(n => n.customer_id === {sid}).length') == 2)
        app.crm('settings')
        check('Staff tidak bisa membuka Pengaturan & Staf (khusus Admin)', 'Akses Dibatasi' in app.text())
        # Admin membatasi kontak → Staff melihat data tersamar
        app.js('db.data.b2c_rules.staff_can_view_contact = false; db.saveData()')
        app.crm('b2c-customers')
        check('Izin kontak dicabut → email Staff tersamar', 'si***@example.com' in app.text())
        app.js('db.data.b2c_rules.staff_can_view_contact = true; db.saveData()')

        # ---------- Persistensi setelah logout / login ----------
        snap = app.js('({ c: db.data.customers_b2c.length, o: db.getOrders().length, n: db.data.b2c_notes.length })')
        app.js('AppState.logout()')
        app.open()
        app.login('@admin', 'admin123')
        snap2 = app.js('({ c: db.data.customers_b2c.length, o: db.getOrders().length, n: db.data.b2c_notes.length })')
        check('Data tetap tersimpan setelah logout & login kembali', snap == snap2, f'{snap} vs {snap2}')
        check('Membuka ulang aplikasi tidak menggandakan data', app.cust(email)['count'] == 30)

        # ---------- Admin mengubah aturan kategori ----------
        app.crm('b2c-segments')
        page.fill('#b2c-rule-high_value_min_spend', '100000')
        page.click('button:has-text("Simpan Aturan")')
        check('Admin mengubah aturan kategori → segmentasi diperbarui', app.cust('sinta.uji@example.com')['segment'] == 'High Value Customer', app.cust('sinta.uji@example.com')['segment'])

        # ---------- 12. HP & desktop ----------
        app.errors.clear()
        overflow = {}
        for vw, label in [((390, 844), 'mobile'), ((1366, 900), 'desktop')]:
            page.set_viewport_size({'width': vw[0], 'height': vw[1]})
            for m, extra in [('b2c-dashboard', {}), ('b2c-customers', {}), ('b2c-profile', {'customerId': gid, 'profileTab': 'orders'}), ('b2c-loyalty', {}),
                             ('b2c-purchases', {}), ('b2c-segments', {}), ('b2c-analytics', {}), ('b2c-followups', {}), ('b2c-support', {}), ('b2c-reports', {})]:
                app.crm(m, **extra)
                page.wait_for_timeout(150)
                ov = app.js('document.documentElement.scrollWidth - window.innerWidth')
                if ov > 1:
                    overflow[f'{label}:{m}'] = ov
                if shots and m in ('b2c-dashboard', 'b2c-customers', 'b2c-profile', 'b2c-loyalty', 'b2c-analytics'):
                    os.makedirs(shots, exist_ok=True)
                    page.screenshot(path=os.path.join(shots, f'{label}-{m}.png'), full_page=label == 'mobile')
        check('Tampilan HP (390px) & desktop tanpa scroll horizontal halaman', not overflow, str(overflow))
        check('Tidak ada error JavaScript di HP & desktop', not app.errors, '; '.join(app.errors))
        browser.close()

    failed = [r for r in RESULTS if not r[1]]
    print(f'\n{len(RESULTS) - len(failed)}/{len(RESULTS)} checks passed')
    return 1 if failed else 0


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--shots', default='')
    sys.exit(run(ap.parse_args().shots))
