package id.hpdealfinder.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.hpdealfinder.data.EffortLevel
import id.hpdealfinder.data.MallHuntConstants
import id.hpdealfinder.data.PromoValidityStatus
import id.hpdealfinder.data.StockStatus
import id.hpdealfinder.data.local.PromoItem
import id.hpdealfinder.ui.theme.LocalMallHuntColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PromoCard(
    item: PromoItem,
    isSavedTab: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
    onCardClick: () -> Unit,
    onToggleSave: () -> Unit,
    onDeleteSaved: (() -> Unit)? = null,
    onUpdateStock: (StockStatus) -> Unit,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalMallHuntColors.current
    val isSoldOut = item.statusStok == StockStatus.HABIS ||
        item.validityStatus == PromoValidityStatus.KEDALUWARSA
    val shortRelTime = remember(item.eventTimestampMillis, nowMillis) {
        formatThreadsCompactAge(item.eventTimestampMillis, nowMillis)
    }
    val wibDetailTime = remember(item.eventTimestampMillis, nowMillis) {
        MallHuntConstants.formatRelativeTimeWib(item.eventTimestampMillis, nowMillis)
    }
    val isFresh = remember(item.eventTimestampMillis, nowMillis) {
        (nowMillis - item.eventTimestampMillis) in 0L..(30L * 60_000L)
    }
    val isPersonalChannel = item.sourceChannel in setOf("PERSONAL_FEED", "MY_PROFILE", "FOLLOWING")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onCardClick)
            .alpha(if (isSoldOut) 0.72f else 1f)
            .testTag("promo_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val spineX = 16.dp.toPx() + 19.dp.toPx()
                    val startY = 14.dp.toPx() + 38.dp.toPx() + 8.dp.toPx()
                    val endY = size.height - 14.dp.toPx()
                    if (endY > startY + 8.dp.toPx()) {
                        drawLine(
                            color = semantic.spineLine,
                            start = Offset(spineX, startY),
                            end = Offset(spineX, endY),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left Threads Avatar Column (spine drawn via drawBehind to avoid IntrinsicSize + LazyRow crash)
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.width(38.dp)
            ) {
                ThreadsAuthorAvatar(
                    avatarUrl = item.authorAvatarUrl,
                    handle = item.authorHandle,
                    size = 38.dp
                )
            }

            // Right Content Column (Threads Post Anatomy)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Threads Author Header: username + verified + relative time + bookmark
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = item.authorHandle.removePrefix("@").ifBlank { "threads" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.isAuthorVerified) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = "Terverifikasi",
                                tint = semantic.verifiedBlue,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (isPersonalChannel) {
                            PillBadge(
                                text = "Threads-ku",
                                bgColor = semantic.reviewBg,
                                textColor = semantic.reviewText
                            )
                        }
                        if (isFresh) {
                            PillBadge(
                                text = "Baru",
                                bgColor = semantic.soldOutBg,
                                textColor = semantic.soldOutText
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = shortRelTime,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isSavedTab && onDeleteSaved != null) {
                            IconButton(
                                onClick = onDeleteSaved,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_delete_saved_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Hapus Ringkasan",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onToggleSave,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_save_${item.id}")
                            ) {
                                Icon(
                                    imageVector = if (item.isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = if (item.isSaved) "Tersimpan" else "Simpan",
                                    tint = if (item.isSaved) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                // 2. Post Title & Caption
                Text(
                    text = item.namaEvent,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (item.ringkasan.isNotBlank() && !item.ringkasan.equals(item.namaEvent, ignoreCase = true)) {
                    Text(
                        text = item.ringkasan,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 3. Free / Promo Benefit Callout Pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = semantic.freeBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CardGiftcard,
                            contentDescription = "Benefit Promo",
                            tint = semantic.freeText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = item.freeItem,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = semantic.freeText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // 4. Threads Media (Photo / Carousel / Video Player)
                if (item.imageUrls.isNotEmpty() || !item.videoUrl.isNullOrBlank()) {
                    PromoMediaPreview(
                        imageUrls = item.imageUrls,
                        videoUrl = item.videoUrl,
                        promoId = item.id,
                        mediaHeight = 205.dp,
                        allowInlineVideoToggle = true
                    )
                }

                // 5. Attached First Thread Reply (e.g. voucher code / habis info)
                if (!item.authorReplyNote.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "↳ Balasan: ${item.authorReplyNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // 6. Location, Effort & Validity Pills
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PillBadge(
                        text = "${item.namaMall} • ${item.kotaLokasi}",
                        bgColor = MaterialTheme.colorScheme.surfaceVariant,
                        textColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    EffortBadge(item.effortLevel)
                    StockBadge(item.statusStok)
                }

                // 7. Authentic Threads Engagement Bar (Likes, Replies, Reposts) + Quick Actions
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        EngagementMetric(
                            icon = Icons.Filled.Favorite,
                            count = item.likeCount,
                            tint = if (item.likeCount > 0) semantic.likeRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            contentDescription = "Like"
                        )
                        EngagementMetric(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            count = item.replyCount,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            contentDescription = "Balasan"
                        )
                        EngagementMetric(
                            icon = Icons.Outlined.Repeat,
                            count = item.repostCount,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            contentDescription = "Repost"
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MiniTogglePill(
                            label = "Ada",
                            active = item.statusStok == StockStatus.TERSEDIA,
                            activeBg = semantic.freeBg,
                            activeText = semantic.freeText,
                            onClick = { onUpdateStock(StockStatus.TERSEDIA) },
                            testTag = "btn_stock_ada_${item.id}"
                        )
                        MiniTogglePill(
                            label = "Habis",
                            active = item.statusStok == StockStatus.HABIS,
                            activeBg = semantic.soldOutBg,
                            activeText = semantic.soldOutText,
                            onClick = { onUpdateStock(StockStatus.HABIS) },
                            testTag = "btn_stock_habis_${item.id}"
                        )
                        if (item.namaMall != "Cek Sumber" && item.namaMall != "Lokasi tidak disebutkan") {
                            Surface(
                                onClick = {
                                    val mapsUrl = "https://www.google.com/maps/search/?api=1&query=${Uri.encode("${item.namaMall} ${item.kotaLokasi}")}"
                                    onOpenSource(mapsUrl)
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("btn_maps_${item.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocationOn,
                                        contentDescription = "Rute Maps",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Maps",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        val primaryUrl = item.sourceLinks.firstOrNull()?.url
                        if (!primaryUrl.isNullOrBlank()) {
                            Surface(
                                onClick = { onOpenSource(primaryUrl) },
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(0.8.dp, semantic.hairline),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("btn_open_source_${item.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Threads",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // 8. Clean Per-Minute / Per-Hour Timestamp + AI Model Version Badge
                Text(
                    text = "$wibDetailTime • ${item.aiSourceLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = semantic.hairline, thickness = 0.6.dp)
    }
}

@Composable
private fun EngagementMetric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    tint: Color,
    contentDescription: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = formatCompactMetric(count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatCompactMetric(value: Int): String {
    val n = value.coerceAtLeast(0)
    return when {
        n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0).replace(".0M", "M")
        n >= 1_000 -> String.format("%.1fK", n / 1_000.0).replace(".0K", "K")
        else -> n.toString()
    }
}

private fun formatThreadsCompactAge(timestampMillis: Long, nowMillis: Long): String {
    val diff = (nowMillis - timestampMillis).coerceAtLeast(0L)
    return when {
        diff < 5_000L -> "baru"
        diff < 60_000L -> "${(diff / 1_000L).coerceAtLeast(1L)}d"
        diff < 3_600_000L -> "${(diff / 60_000L).coerceAtLeast(1L)}m"
        diff < 86_400_000L -> "${(diff / 3_600_000L).coerceAtLeast(1L)}j"
        else -> "${(diff / 86_400_000L).coerceAtLeast(1L)}h"
    }
}

@Composable
fun LikesBadge(likeCount: Int) {
    val semantic = LocalMallHuntColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (likeCount > 0) semantic.soldOutBg else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Jumlah Like",
                tint = if (likeCount > 0) semantic.likeRed else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = formatCompactMetric(likeCount),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (likeCount > 0) semantic.soldOutText else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ValidityBadge(validity: PromoValidityStatus) {
    val semantic = LocalMallHuntColors.current
    val (bg, text) = when (validity) {
        PromoValidityStatus.AKTIF -> semantic.freeBg to semantic.freeText
        PromoValidityStatus.KEDALUWARSA -> semantic.soldOutBg to semantic.soldOutText
        PromoValidityStatus.PERLU_VERIFIKASI -> semantic.warningBg to semantic.warningText
    }
    PillBadge(text = validity.label, bgColor = bg, textColor = text)
}

@Composable
fun EffortBadge(effort: EffortLevel) {
    val semantic = LocalMallHuntColors.current
    val (bg, text) = when (effort) {
        EffortLevel.GRATIS_MURNI -> semantic.freeBg to semantic.freeText
        EffortLevel.MODAL_REVIEW -> semantic.reviewBg to semantic.reviewText
        EffortLevel.SYARAT_BELANJA -> semantic.warningBg to semantic.warningText
    }
    PillBadge(text = effort.shortLabel, bgColor = bg, textColor = text)
}

@Composable
fun StockBadge(status: StockStatus) {
    val semantic = LocalMallHuntColors.current
    val (bg, text) = when (status) {
        StockStatus.TERSEDIA -> semantic.freeBg to semantic.freeText
        StockStatus.HABIS -> semantic.soldOutBg to semantic.soldOutText
        StockStatus.BELUM_TERVERIFIKASI -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    PillBadge(text = status.label, bgColor = bg, textColor = text)
}

@Composable
fun PillBadge(
    text: String,
    bgColor: Color,
    textColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MiniTogglePill(
    label: String,
    active: Boolean,
    activeBg: Color,
    activeText: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (active) activeBg else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(30.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (active) activeText else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
