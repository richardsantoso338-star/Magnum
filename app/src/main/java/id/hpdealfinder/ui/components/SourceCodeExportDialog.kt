package id.hpdealfinder.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import id.hpdealfinder.ui.theme.LocalMallHuntColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

private data class BundledSourceFile(
    val path: String,
    val content: String,
    val lineCount: Int,
    val byteSize: Int
)

private data class SourceCodeBundleState(
    val fullText: String = "",
    val htmlPreview: String = "",
    val files: List<BundledSourceFile> = emptyList(),
    val chunks: List<String> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

@Composable
fun SourceCodeExportDialog(
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalMallHuntColors.current
    val scope = rememberCoroutineScope()

    var bundleState by remember { mutableStateOf(SourceCodeBundleState()) }
    var filterQuery by remember { mutableStateOf("") }
    var expandedFilePath by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var copiedLabel by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        bundleState = withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.assets.open("source_code_bundle.txt")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val htmlPreview = runCatching {
                    context.assets.open("mallhunt_preview.html")
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                }.getOrDefault("")
                val parsedFiles = parseBundleFiles(raw)
                val safeChunks = splitIntoClipboardChunks(parsedFiles, maxCharsPerChunk = 75_000)
                SourceCodeBundleState(
                    fullText = raw,
                    htmlPreview = htmlPreview,
                    files = parsedFiles,
                    chunks = safeChunks,
                    isLoading = false
                )
            }.getOrElse { err ->
                SourceCodeBundleState(
                    isLoading = false,
                    error = err.localizedMessage ?: "Gagal memuat bundel kode."
                )
            }
        }
    }

    val saveTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && bundleState.fullText.isNotBlank()) {
            scope.launch {
                isExporting = true
                val writeRes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            os.write(bundleState.fullText.toByteArray(Charsets.UTF_8))
                        } ?: error("OutputStream tidak tersedia")
                    }
                }
                isExporting = false
                val msg = if (writeRes.isSuccess) {
                    "File .TXT berhasil disimpan!"
                } else {
                    "Gagal menyimpan .TXT: ${writeRes.exceptionOrNull()?.localizedMessage}"
                }
                statusNotice = msg
                onShowMessage(msg)
            }
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null && bundleState.files.isNotEmpty()) {
            scope.launch {
                isExporting = true
                statusNotice = "Membuat file PDF (${bundleState.files.size} file)..."
                val writeRes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            writeSourceBundlePdf(bundleState.files, os)
                        } ?: error("OutputStream PDF tidak tersedia")
                    }
                }
                isExporting = false
                val msg = if (writeRes.isSuccess) {
                    "File PDF semua kode berhasil disimpan!"
                } else {
                    "Gagal membuat PDF: ${writeRes.exceptionOrNull()?.localizedMessage}"
                }
                statusNotice = msg
                onShowMessage(msg)
            }
        }
    }

    fun copyToClipboard(label: String, text: String, tagKey: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            statusNotice = "Clipboard tidak tersedia di perangkat ini."
            return
        }
        val res = runCatching {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        }
        if (res.isSuccess) {
            copiedLabel = tagKey
            val kb = (text.toByteArray(Charsets.UTF_8).size / 1024).coerceAtLeast(1)
            val msg = "$label tersalin ($kb KB)!"
            statusNotice = msg
            onShowMessage(msg)
        } else {
            val msg = "Ukuran teks terlalu besar untuk 1x clipboard. Gunakan Salin Bagian 1..${bundleState.chunks.size} atau Download PDF."
            statusNotice = msg
            onShowMessage(msg)
        }
    }

    fun downloadDirectPdf() {
        if (isExporting || bundleState.files.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scope.launch {
                isExporting = true
                statusNotice = "Membuat kode.pdf langsung ke folder Downloads..."
                val res = withContext(Dispatchers.IO) {
                    saveToDownloadsMediaStore(
                        context = context,
                        fileName = "kode.pdf",
                        mimeType = "application/pdf"
                    ) { os ->
                        writeSourceBundlePdf(bundleState.files, os)
                    }
                }
                isExporting = false
                val msg = res.fold(
                    onSuccess = { "kode.pdf tersimpan langsung di folder Downloads/kode.pdf!" },
                    onFailure = { "Gagal menyimpan ke Downloads: ${it.localizedMessage}" }
                )
                statusNotice = msg
                onShowMessage(msg)
            }
        } else {
            savePdfLauncher.launch("kode.pdf")
        }
    }

    fun downloadDirectTxt() {
        if (isExporting || bundleState.fullText.isBlank()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scope.launch {
                isExporting = true
                statusNotice = "Menyimpan .TXT langsung ke folder Downloads..."
                val res = withContext(Dispatchers.IO) {
                    saveToDownloadsMediaStore(
                        context = context,
                        fileName = "MallHuntAI_AllCode.txt",
                        mimeType = "text/plain"
                    ) { os ->
                        os.write(bundleState.fullText.toByteArray(Charsets.UTF_8))
                    }
                }
                isExporting = false
                val msg = res.fold(
                    onSuccess = { ".TXT tersimpan langsung di folder Downloads/MallHuntAI_AllCode.txt!" },
                    onFailure = { "Gagal menyimpan .TXT: ${it.localizedMessage}" }
                )
                statusNotice = msg
                onShowMessage(msg)
            }
        } else {
            saveTxtLauncher.launch("MallHuntAI_AllCode.txt")
        }
    }

    fun shareExportedFile(asPdf: Boolean, targetGmail: Boolean = false) {
        if (isExporting || bundleState.files.isEmpty()) return
        scope.launch {
            isExporting = true
            statusNotice = if (asPdf) "Menyiapkan kode.pdf..." else "Menyiapkan MallHuntAI_AllCode.txt..."
            val fileRes = withContext(Dispatchers.IO) {
                runCatching {
                    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val fileName = if (asPdf) "kode.pdf" else "MallHuntAI_AllCode.txt"
                    val outFile = File(exportDir, fileName)
                    outFile.outputStream().use { os ->
                        if (asPdf) {
                            writeSourceBundlePdf(bundleState.files, os)
                        } else {
                            os.write(bundleState.fullText.toByteArray(Charsets.UTF_8))
                        }
                    }
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        outFile
                    )
                }
            }
            isExporting = false
            fileRes.onSuccess { uri ->
                val mime = if (asPdf) "application/pdf" else "text/plain"
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    if (targetGmail) {
                        putExtra(Intent.EXTRA_EMAIL, arrayOf("richardsantoso338@gmail.com"))
                        putExtra(Intent.EXTRA_SUBJECT, "kode")
                        putExtra(Intent.EXTRA_TEXT, "Terlampir file kode.pdf (Full Source Code MallHunt AI).")
                        setPackage("com.google.android.gm")
                    } else {
                        putExtra(Intent.EXTRA_SUBJECT, "kode")
                    }
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val launched = runCatching {
                    if (targetGmail) {
                        context.startActivity(shareIntent)
                    } else {
                        context.startActivity(Intent.createChooser(shareIntent, "Kirim / Simpan kode ke HP"))
                    }
                }.isSuccess
                if (!launched) {
                    val fallback = Intent(shareIntent).apply { setPackage(null) }
                    runCatching {
                        context.startActivity(Intent.createChooser(fallback, "Pilih Aplikasi Email / Bagikan"))
                    }.onFailure { err ->
                        val msg = "Tidak ada aplikasi Email/bagikan: ${err.localizedMessage}"
                        statusNotice = msg
                        onShowMessage(msg)
                    }
                }
            }.onFailure { err ->
                val msg = "Gagal menyiapkan file: ${err.localizedMessage}"
                statusNotice = msg
                onShowMessage(msg)
            }
        }
    }

    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_close_code_export")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Tutup Ekspor Kode"
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Salin, Unduh PDF & Bagikan Kode",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val totalKb = bundleState.fullText.toByteArray(Charsets.UTF_8).size / 1024
                                    Text(
                                        text = if (bundleState.isLoading) {
                                            "Memuat seluruh file proyek..."
                                        } else {
                                            "${bundleState.files.size} file sumber • ~$totalKb KB"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Primary Export Actions Row 1: Copy All + Direct PDF + Direct TXT
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    copyToClipboard(
                                        label = "MallHunt AI Full Source",
                                        text = bundleState.fullText,
                                        tagKey = "ALL"
                                    )
                                },
                                enabled = !bundleState.isLoading && !isExporting && bundleState.fullText.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("btn_copy_all_code")
                            ) {
                                Icon(
                                    imageVector = if (copiedLabel == "ALL") Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(5.dp))
                                Text(
                                    text = if (copiedLabel == "ALL") "Tersalin" else "Salin Semua",
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = { downloadDirectPdf() },
                                enabled = !bundleState.isLoading && !isExporting && bundleState.files.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("btn_export_pdf")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = "Unduh PDF langsung ke Downloads",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Unduh PDF", maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = { downloadDirectTxt() },
                                enabled = !bundleState.isLoading && !isExporting && bundleState.fullText.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("btn_save_txt_file")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = "Unduh .TXT langsung ke Downloads",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(".TXT", maxLines = 1)
                            }
                        }

                        // Row 2: Send kode.pdf to Gmail or Share directly
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { shareExportedFile(asPdf = true, targetGmail = true) },
                                enabled = !bundleState.isLoading && !isExporting && bundleState.files.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("btn_email_gmail_pdf")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Email,
                                    contentDescription = "Kirim kode.pdf ke Gmail",
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.size(5.dp))
                                Text("Kirim kode.pdf ke Gmail", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = { shareExportedFile(asPdf = true, targetGmail = false) },
                                enabled = !bundleState.isLoading && !isExporting && bundleState.files.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(42.dp)
                                    .testTag("btn_share_pdf")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Bagikan kode.pdf",
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.size(5.dp))
                                Text("Bagikan PDF", maxLines = 1)
                            }
                        }

                        if (bundleState.htmlPreview.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(
                                        label = "HTML Preview (Gemini/Claude/ChatGPT)",
                                        text = bundleState.htmlPreview,
                                        tagKey = "HTML_PREVIEW"
                                    )
                                },
                                enabled = !bundleState.isLoading && !isExporting,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .testTag("btn_copy_html_preview")
                            ) {
                                Icon(
                                    imageVector = if (copiedLabel == "HTML_PREVIEW") Icons.Outlined.Check else Icons.Outlined.Code,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (copiedLabel == "HTML_PREVIEW") {
                                        "HTML Preview Tersalin (Tempel di Gemini/Claude)"
                                    } else {
                                        "Salin Preview HTML (Bisa Dirender AI Manapun)"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Honest note about Streaming Emulator vs downloading straight to personal phone/PC
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Di Preview Browser, file PDF/TXT tersimpan ke emulator ini. Agar masuk langsung ke HP sendiri: unduh proyek (ZIP/APK) lewat menu pengaturan AI Studio, lalu pakai tombol Unduh PDF atau Bagikan PDF langsung dari HP Anda.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Safe Chunk Copy Chips (prevents Android Binder clipboard limits)
                        if (bundleState.chunks.size > 1) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Salin Bertahap (anti batas clipboard Android):",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    itemsIndexed(bundleState.chunks) { idx, chunk ->
                                        val key = "CHUNK_$idx"
                                        val kb = (chunk.toByteArray(Charsets.UTF_8).size / 1024).coerceAtLeast(1)
                                        AssistChip(
                                            onClick = {
                                                copyToClipboard(
                                                    label = "Bagian ${idx + 1}/${bundleState.chunks.size}",
                                                    text = chunk,
                                                    tagKey = key
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (copiedLabel == key) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            },
                                            label = { Text("Bagian ${idx + 1} (${kb}KB)") },
                                            modifier = Modifier.testTag("chip_copy_chunk_$idx")
                                        )
                                    }
                                }
                            }
                        }

                        if (!statusNotice.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = semantic.freeBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = statusNotice.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semantic.freeText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            placeholder = { Text("Cari file (misal: MallHuntApp.kt, PromoCard)...") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (filterQuery.isNotEmpty()) {
                                    IconButton(onClick = { filterQuery = "" }) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Hapus filter")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_filter_code_files")
                        )
                    }
                }

                HorizontalDivider(color = semantic.hairline, thickness = 0.6.dp)

                when {
                    bundleState.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    bundleState.error != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = bundleState.error.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    else -> {
                        val visibleFiles = remember(bundleState.files, filterQuery) {
                            val q = filterQuery.trim().lowercase()
                            if (q.isBlank()) bundleState.files
                            else bundleState.files.filter {
                                it.path.lowercase().contains(q) || it.content.lowercase().contains(q)
                            }
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(visibleFiles, key = { _, f -> f.path }) { idx, file ->
                                val isExpanded = expandedFilePath == file.path
                                val fileKey = "FILE_${file.path}"

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.8.dp, semantic.cardBorder),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    expandedFilePath = if (isExpanded) null else file.path
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Code,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = file.path.substringAfterLast('/'),
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${file.path} • ${file.lineCount} baris",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TextButton(
                                                    onClick = {
                                                        copyToClipboard(
                                                            label = file.path.substringAfterLast('/'),
                                                            text = "// ${file.path}\n${file.content}",
                                                            tagKey = fileKey
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("btn_copy_file_$idx")
                                                ) {
                                                    Text(if (copiedLabel == fileKey) "Tersalin" else "Salin")
                                                }
                                                Icon(
                                                    imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                                    contentDescription = if (isExpanded) "Tutup kode" else "Lihat kode",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        AnimatedVisibility(visible = isExpanded) {
                                            Column {
                                                HorizontalDivider(color = semantic.hairline, thickness = 0.6.dp)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                                        .horizontalScroll(rememberScrollState())
                                                        .padding(12.dp)
                                                ) {
                                                    Text(
                                                        text = file.content,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.sp,
                                                        lineHeight = 15.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun saveToDownloadsMediaStore(
    context: Context,
    fileName: String,
    mimeType: String,
    writer: (OutputStream) -> Unit
): Result<Uri> = runCatching {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        error("Perlu Android 10+ untuk MediaStore Downloads")
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: error("Gagal membuat entri file di Downloads")
    try {
        resolver.openOutputStream(uri)?.use(writer)
            ?: error("Gagal membuka output file")
        val completed = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        resolver.update(uri, completed, null, null)
        uri
    } catch (t: Throwable) {
        runCatching { resolver.delete(uri, null, null) }
        throw t
    }
}

private fun writeSourceBundlePdf(files: List<BundledSourceFile>, out: OutputStream) {
    val pageWidth = 595
    val pageHeight = 842
    val marginLeft = 28f
    val marginTop = 34f
    val bottomLimit = 804f
    val maxCharsPerLine = 104

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(15, 146, 106)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = 12f
    }
    val fileHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(20, 24, 28)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = 9.5f
    }
    val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(34, 34, 34)
        typeface = Typeface.MONOSPACE
        textSize = 7.2f
    }
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(120, 120, 120)
        typeface = Typeface.SANS_SERIF
        textSize = 7.5f
    }

    val pdf = PdfDocument()
    try {
        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = marginTop

        canvas.drawText("MallHunt AI — Full Source Code (${files.size} files)", marginLeft, y, titlePaint)
        y += 18f

        fun nextPage() {
            canvas.drawText("MallHunt AI Source Bundle • Hal $pageNumber", marginLeft, 826f, footerPaint)
            pdf.finishPage(page)
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            y = marginTop
        }

        files.forEachIndexed { idx, file ->
            if (y > bottomLimit - 24f) nextPage()
            canvas.drawText("[${idx + 1}/${files.size}] ${file.path} (${file.lineCount} baris)", marginLeft, y, fileHeaderPaint)
            y += 13f

            file.content.lines().forEach { rawLine ->
                val expanded = rawLine.replace("\t", "    ")
                if (expanded.isEmpty()) {
                    if (y > bottomLimit) nextPage()
                    y += 9.5f
                } else {
                    var offset = 0
                    while (offset < expanded.length) {
                        val end = (offset + maxCharsPerLine).coerceAtMost(expanded.length)
                        if (y > bottomLimit) nextPage()
                        canvas.drawText(expanded.substring(offset, end), marginLeft, y, codePaint)
                        y += 9.5f
                        offset = end
                    }
                }
            }
            y += 10f
        }

        canvas.drawText("MallHunt AI Source Bundle • Hal $pageNumber", marginLeft, 826f, footerPaint)
        pdf.finishPage(page)
        pdf.writeTo(out)
    } finally {
        pdf.close()
    }
}

private fun parseBundleFiles(rawBundle: String): List<BundledSourceFile> {
    val headerRegex = Regex("^===== FILE \\[\\d+/\\d+]: (.+?) =====$")
    val lines = rawBundle.lines()
    val result = mutableListOf<BundledSourceFile>()

    var currentPath: String? = null
    val buffer = StringBuilder()

    fun flushCurrent() {
        val path = currentPath ?: return
        val content = buffer.toString().trimEnd('\n')
        result += BundledSourceFile(
            path = path,
            content = content,
            lineCount = if (content.isEmpty()) 0 else content.count { it == '\n' } + 1,
            byteSize = content.toByteArray(Charsets.UTF_8).size
        )
        buffer.clear()
    }

    lines.forEach { line ->
        val match = headerRegex.matchEntire(line)
        if (match != null) {
            flushCurrent()
            currentPath = match.groupValues[1].trim()
        } else if (currentPath != null) {
            buffer.append(line).append('\n')
        }
    }
    flushCurrent()
    return result
}

private fun splitIntoClipboardChunks(
    files: List<BundledSourceFile>,
    maxCharsPerChunk: Int
): List<String> {
    if (files.isEmpty()) return emptyList()
    val chunks = mutableListOf<String>()
    val current = StringBuilder()

    files.forEach { file ->
        val entry = "===== ${file.path} =====\n${file.content}\n\n"
        if (current.isNotEmpty() && current.length + entry.length > maxCharsPerChunk) {
            chunks += current.toString()
            current.clear()
        }
        if (entry.length > maxCharsPerChunk) {
            var offset = 0
            while (offset < entry.length) {
                val end = (offset + maxCharsPerChunk).coerceAtMost(entry.length)
                chunks += entry.substring(offset, end)
                offset = end
            }
        } else {
            current.append(entry)
        }
    }
    if (current.isNotEmpty()) {
        chunks += current.toString()
    }
    return chunks
}
