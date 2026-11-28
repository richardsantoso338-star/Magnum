package com.simplecrm.portal.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [
        CompanyEntity::class,
        UserEntity::class,
        CustomerEntity::class,
        ProductEntity::class,
        CartItemEntity::class,
        TransactionEntity::class,
        TransactionItemEntity::class,
        NotificationEntity::class,
        SupportMessageEntity::class,
        PasswordResetTokenEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class CrmDatabase : RoomDatabase() {
    abstract fun companyDao(): CompanyDao
    abstract fun userDao(): UserDao
    abstract fun customerDao(): CustomerDao
    abstract fun productDao(): ProductDao
    abstract fun cartDao(): CartDao
    abstract fun transactionDao(): TransactionDao
    abstract fun notificationDao(): NotificationDao
    abstract fun supportMessageDao(): SupportMessageDao
    abstract fun passwordResetTokenDao(): PasswordResetTokenDao

    companion object {
        private const val DB_NAME = "simple_crm_portal.db"
        private val seedMutex = Mutex()

        @Volatile
        private var INSTANCE: CrmDatabase? = null

        fun getInstance(context: Context): CrmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun createInMemory(context: Context): CrmDatabase {
            return Room.inMemoryDatabaseBuilder(context.applicationContext, CrmDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        }

        private fun buildDatabase(appContext: Context): CrmDatabase {
            return Room.databaseBuilder(appContext, CrmDatabase::class.java, DB_NAME)
                .fallbackToDestructiveMigration()
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialCompanySettingsIfEmpty(getInstance(appContext))
                        }
                    }
                })
                .build()
        }

        /**
         * Seeds company profile (PT Mangun Magnum Indonesia), verified Magnum product catalog,
         * and system staff/admin accounts (@admin / #internal).
         * Serialized via Mutex to prevent concurrent seed races on UNIQUE indexes.
         */
        suspend fun seedInitialCompanySettingsIfEmpty(database: CrmDatabase): Long = seedMutex.withLock {
            val companyDao = database.companyDao()
            val existing = companyDao.getDefaultCompany()
            val now = System.currentTimeMillis()
            val companyId = if (existing != null) {
                if (existing.name.contains("Nusantara", ignoreCase = true)) {
                    companyDao.updateCompany(
                        existing.copy(
                            name = "PT Mangun Magnum Indonesia",
                            email = "support@mangun-magnum.co.id",
                            address = "Mangun Culinary Tower Lt. 8, Jl. Jend. Sudirman Kav. 52, Jakarta Selatan 12190"
                        )
                    )
                }
                existing.id
            } else {
                companyDao.insertCompany(
                    CompanyEntity(
                        name = "PT Mangun Magnum Indonesia",
                        logoKey = "img_company_logo",
                        email = "support@mangun-magnum.co.id",
                        phone = "+62 21 5550 8899",
                        address = "Mangun Culinary Tower Lt. 8, Jl. Jend. Sudirman Kav. 52, Jakarta Selatan 12190",
                        operatingHours = "Senin - Minggu, 08:00 - 21:00 WIB",
                        latestAnnouncement = "Selamat datang di Magnum Online Store by PT Mangun Magnum Indonesia. Pesan varian cokelat Belgia favorit Anda dengan pengiriman rantai dingin dan lacak pesanan kapan saja.",
                        announcementUpdatedAt = now,
                        createdAt = now
                    )
                )
            }

            val productDao = database.productDao()
            val defaultCatalog = listOf(
                ProductEntity(
                    companyId = companyId,
                    sku = "MGN-CLS-01",
                    name = "Magnum Classic",
                    flavorVariant = "Belgian Milk Chocolate & Vanilla",
                    category = "Classic Stick",
                    packageSize = "90 ml • 1 Stick",
                    description = "Es krim vanila lembut khas Madagaskar berbalut lapisan cokelat susu Belgia tebal yang renyah saat digigit.",
                    imageKey = "img_magnum_classic",
                    unitPrice = 18000.0,
                    stock = 45,
                    isFeatured = true,
                    promoActive = false,
                    promoDiscountPercent = 0,
                    promoLabel = "",
                    isActive = true,
                    createdAt = now - 60_000L
                ),
                ProductEntity(
                    companyId = companyId,
                    sku = "MGN-ALM-02",
                    name = "Magnum Almond",
                    flavorVariant = "Roasted Almond & Milk Chocolate",
                    category = "Nutty & Crunch",
                    packageSize = "90 ml • 1 Stick",
                    description = "Perpaduan ikonik es krim vanila lembut dengan balutan cokelat susu Belgia dan potongan kacang almond panggang pilihan.",
                    imageKey = "img_magnum_almond",
                    unitPrice = 19500.0,
                    stock = 38,
                    isFeatured = true,
                    promoActive = false,
                    promoDiscountPercent = 0,
                    promoLabel = "",
                    isActive = true,
                    createdAt = now - 50_000L
                ),
                ProductEntity(
                    companyId = companyId,
                    sku = "MGN-WHT-03",
                    name = "Magnum White Almond",
                    flavorVariant = "Belgian White Chocolate & Almond",
                    category = "White Chocolate",
                    packageSize = "90 ml • 1 Stick",
                    description = "Es krim vanila lembut dibalut cokelat putih Belgia yang creamy dan taburan almond panggang renyah.",
                    imageKey = "img_magnum_almond",
                    unitPrice = 19500.0,
                    stock = 26,
                    isFeatured = false,
                    promoActive = false,
                    promoDiscountPercent = 0,
                    promoLabel = "",
                    isActive = true,
                    createdAt = now - 40_000L
                ),
                ProductEntity(
                    companyId = companyId,
                    sku = "MGN-DBL-04",
                    name = "Magnum Double Chocolate",
                    flavorVariant = "Double Chocolate Ganache",
                    category = "Double Indulgence",
                    packageSize = "88 ml • 1 Stick",
                    description = "Es krim cokelat kaya rasa dengan saus cokelat pekat di antara dua lapisan cokelat Belgia premium.",
                    imageKey = "img_magnum_classic",
                    unitPrice = 21000.0,
                    stock = 20,
                    isFeatured = true,
                    promoActive = false,
                    promoDiscountPercent = 0,
                    promoLabel = "",
                    isActive = true,
                    createdAt = now - 30_000L
                ),
                ProductEntity(
                    companyId = companyId,
                    sku = "MGN-MNP-05",
                    name = "Magnum Mini Classic & Almond",
                    flavorVariant = "Assorted Classic & Almond",
                    category = "Multipack Box",
                    packageSize = "Box Isi 6 x 45 ml",
                    description = "Kemasan kotak multipack berisi 6 batang Magnum ukuran mini varian Classic dan Almond untuk dinikmati bersama.",
                    imageKey = "img_magnum_hero",
                    unitPrice = 68000.0,
                    stock = 14,
                    isFeatured = false,
                    promoActive = false,
                    promoDiscountPercent = 0,
                    promoLabel = "",
                    isActive = true,
                    createdAt = now - 20_000L
                ),
                ProductEntity(
                    companyId = companyId,
                    sku = "MGN-PNT-06",
                    name = "Magnum Pint Classic",
                    flavorVariant = "Cracking Shell & Vanilla Bean",
                    category = "Pint Tub",
                    packageSize = "440 ml • 1 Pint Tub",
                    description = "Es krim vanila dalam kemasan pint dengan cangkang cokelat Belgia khas Magnum yang siap diremukkan sebelum disendok.",
                    imageKey = "img_magnum_hero",
                    unitPrice = 89000.0,
                    stock = 10,
                    isFeatured = true,
                    promoActive = false,
                    promoDiscountPercent = 0,
                    promoLabel = "",
                    isActive = true,
                    createdAt = now - 10_000L
                )
            )
            defaultCatalog.forEach { prod ->
                if (productDao.getProductBySkuAndCompany(companyId, prod.sku) == null) {
                    productDao.insertProduct(prod)
                }
            }

            val userDao = database.userDao()
            if (userDao.getUserByEmail("@admin") == null) {
                val adminSalt = com.simplecrm.portal.security.SecurityUtils.generateSalt()
                val adminHash = com.simplecrm.portal.security.SecurityUtils.hashPassword("@admin", adminSalt)
                userDao.insertUser(
                    UserEntity(
                        companyId = companyId,
                        email = "@admin",
                        passwordHash = adminHash,
                        passwordSalt = adminSalt,
                        role = UserRole.ADMIN,
                        status = AccountStatus.ACTIVE,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
            if (userDao.getUserByEmail("#internal") == null) {
                val internalSalt = com.simplecrm.portal.security.SecurityUtils.generateSalt()
                val internalHash = com.simplecrm.portal.security.SecurityUtils.hashPassword("#internal", internalSalt)
                userDao.insertUser(
                    UserEntity(
                        companyId = companyId,
                        email = "#internal",
                        passwordHash = internalHash,
                        passwordSalt = internalSalt,
                        role = UserRole.INTERNAL,
                        status = AccountStatus.ACTIVE,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }

            companyId
        }
    }
}
