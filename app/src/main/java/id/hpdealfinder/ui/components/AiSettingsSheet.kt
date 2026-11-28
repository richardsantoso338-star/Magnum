package id.hpdealfinder.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.hpdealfinder.data.SortMode
import id.hpdealfinder.data.ai.AiProviderId
import id.hpdealfinder.data.ai.LocalModelOption
import id.hpdealfinder.data.ai.LocalModelStatus
import id.hpdealfinder.data.local.UserPrefs
import id.hpdealfinder.ui.theme.LocalMallHuntColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiSettingsSheet(
    currentPrefs: UserPrefs,
    modelStatus: LocalModelStatus,
    onDismiss: () -> Unit,
    onPreloadModel: (String) -> Unit,
    onOpenCodeExport: () -> Unit,
    onSaveSettings: (UserPrefs) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantic = LocalMallHuntColors.current

    var localModelId by remember(currentPrefs) { mutableStateOf(currentPrefs.localModelId) }
    var preferredProvider by remember(currentPrefs) { mutableStateOf(currentPrefs.preferredAiProvider) }
    var monitoredHandlesCsv by remember(currentPrefs) { mutableStateOf(currentPrefs.monitoredHandlesCsv) }
    var liveRefreshSeconds by remember(currentPrefs) { mutableIntStateOf(currentPrefs.liveRefreshSeconds) }
    var periodicSyncEnabled by remember(currentPrefs) { mutableStateOf(currentPrefs.periodicSyncEnabled) }
    var periodicIntervalHours by remember(currentPrefs) { mutableIntStateOf(currentPrefs.periodicIntervalHours) }
    var mallSortMode by remember(currentPrefs) { mutableStateOf(currentPrefs.mallSortMode) }
    var promoSortMode by remember(currentPrefs) { mutableStateOf(currentPrefs.promoSortMode) }
    var gratisanSortMode by remember(currentPrefs) { mutableStateOf(currentPrefs.gratisanSortMode) }

    BackHandler(onBack = onDismiss)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Pengaturan Urutan, Live Sync & AI",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 1. Per-Category Ranking Setting (#1 Paling Baru vs Like & Komen Terbanyak)
            SectionHeader(
                icon = Icons.Outlined.SwapHoriz,
                title = "1. Pengaturan Nomor 1 Tiap Kategori"
            )
            Text(
                text = "Pilih prioritas peringkat paling atas (No.1) secara terpisah untuk tiap tab kategori:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            CategorySortRow(
                categoryTitle = "Kategori Mall",
                selected = mallSortMode,
                tagPrefix = "mall",
                onSelect = { mallSortMode = it }
            )
            CategorySortRow(
                categoryTitle = "Kategori Promo",
                selected = promoSortMode,
                tagPrefix = "promo",
                onSelect = { promoSortMode = it }
            )
            CategorySortRow(
                categoryTitle = "Kategori Gratisan",
                selected = gratisanSortMode,
                tagPrefix = "gratisan",
                onSelect = { gratisanSortMode = it }
            )

            HorizontalDivider(color = semantic.cardBorder)

            // 2. Keyless Multi-AI Priority Queue (ZERO API Keys!)
            SectionHeader(
                icon = Icons.Outlined.SwapHoriz,
                title = "2. Multi-AI Gratis (Tanpa API Key)"
            )
            Text(
                text = "Timeout 5 detik per model. Jika sibuk/429, otomatis berpindah AI-1 s/d AI-8 lalu AI Offline v1.0, dan kembali ke AI-1 setelah cooldown selesai.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiProviderId.entries.forEach { provider ->
                    FilterChip(
                        selected = preferredProvider == provider,
                        onClick = { preferredProvider = provider },
                        label = { Text(provider.label) },
                        modifier = Modifier.testTag("chip_ai_${provider.name}")
                    )
                }
            }

            HorizontalDivider(color = semantic.cardBorder)

            // 3. Per-30s / Per-Minute / Per-Hour Live Auto-Refresh
            SectionHeader(
                icon = Icons.Outlined.Schedule,
                title = "3. Live Update Per 30 Detik & Per Menit"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Aktifkan Auto-Update Realtime",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Otomatis menarik semua unggahan terbaru (tanpa batas jumlah) dan memfilter duplikat yang persis sama",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = periodicSyncEnabled,
                    onCheckedChange = { periodicSyncEnabled = it },
                    modifier = Modifier.testTag("switch_periodic_sync")
                )
            }

            if (periodicSyncEnabled) {
                Text(
                    text = "Kecepatan refresh saat app terbuka:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60, 300, 900).forEach { secs ->
                        val label = when {
                            secs < 60 -> "Tiap $secs detik"
                            else -> "Tiap ${secs / 60} menit"
                        }
                        FilterChip(
                            selected = liveRefreshSeconds == secs,
                            onClick = { liveRefreshSeconds = secs },
                            label = { Text(label) },
                            modifier = Modifier.testTag("chip_live_${secs}s")
                        )
                    }
                }

                Text(
                    text = "Sinkronisasi latar belakang (WorkManager):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 6, 12, 24).forEach { hrs ->
                        FilterChip(
                            selected = periodicIntervalHours == hrs,
                            onClick = { periodicIntervalHours = hrs },
                            label = { Text("Tiap $hrs jam") },
                            modifier = Modifier.testTag("chip_interval_${hrs}h")
                        )
                    }
                }
            }

            HorizontalDivider(color = semantic.cardBorder)

            // 4. Public Threads Accounts
            SectionHeader(
                icon = Icons.Outlined.SettingsEthernet,
                title = "4. Daftar Akun Threads (Tanpa Batas)"
            )
            OutlinedTextField(
                value = monitoredHandlesCsv,
                onValueChange = { monitoredHandlesCsv = it },
                label = { Text("Akun @Threads (pisahkan koma)") },
                placeholder = { Text("katalogpromosi, uniqloindonesia, kotakasablanka") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_monitored_handles")
            )

            HorizontalDivider(color = semantic.cardBorder)

            // 5. Local Transformers.js Browser Engine
            SectionHeader(
                icon = Icons.Outlined.Memory,
                title = "5. Model Klasifikasi Lokal (Transformers.js)"
            )
            LocalModelOption.entries.forEach { option ->
                val selected = localModelId == option.id
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else semantic.cardBorder
                    ),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { localModelId = option.id }
                        .testTag("radio_model_${option.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { localModelId = option.id }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            when (modelStatus) {
                is LocalModelStatus.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Mengunduh ${modelStatus.fileName} (${modelStatus.percent}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            progress = { (modelStatus.percent.coerceIn(0, 100)) / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                is LocalModelStatus.Processing -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is LocalModelStatus.Ready -> {
                    Text(
                        text = "Status: Model lokal siap (${modelStatus.modelId.substringAfterLast('/')})",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.freeText
                    )
                }
                is LocalModelStatus.Error -> {
                    Text(
                        text = "Model lokal akan diunduh ulang otomatis saat online.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LocalModelStatus.Idle -> Unit
            }

            OutlinedButton(
                onClick = { onPreloadModel(localModelId) },
                enabled = modelStatus !is LocalModelStatus.Downloading && modelStatus !is LocalModelStatus.Processing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_preload_model")
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Unduh / Siapkan Model Lokal")
            }

            HorizontalDivider(color = semantic.cardBorder)

            // 6. Export / Copy Full Project Source Code
            SectionHeader(
                icon = Icons.Outlined.Code,
                title = "6. Salin / Simpan PDF Semua Kode"
            )
            Text(
                text = "Salin semua kode proyek (Kotlin, Gradle, XML, HTML) ke clipboard, simpan sebagai file .txt, atau cetak ke PDF langsung dari preview aplikasi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onOpenCodeExport,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_settings_open_code_export")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Code,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Buka Salin / Ekspor Semua Kode")
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    onSaveSettings(
                        currentPrefs.copy(
                            localModelId = localModelId,
                            preferredAiProvider = preferredProvider,
                            monitoredHandlesCsv = monitoredHandlesCsv.trim(),
                            liveRefreshSeconds = liveRefreshSeconds,
                            periodicSyncEnabled = periodicSyncEnabled,
                            periodicIntervalHours = periodicIntervalHours,
                            mallSortMode = mallSortMode,
                            promoSortMode = promoSortMode,
                            gratisanSortMode = gratisanSortMode
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("btn_save_settings")
            ) {
                Text("Simpan Pengaturan")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorySortRow(
    categoryTitle: String,
    selected: SortMode,
    tagPrefix: String,
    onSelect: (SortMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = categoryTitle,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SortMode.entries.forEach { mode ->
                FilterChip(
                    selected = selected == mode,
                    onClick = { onSelect(mode) },
                    label = { Text(mode.shortLabel) },
                    modifier = Modifier.testTag("chip_sort_${tagPrefix}_${mode.name}")
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
