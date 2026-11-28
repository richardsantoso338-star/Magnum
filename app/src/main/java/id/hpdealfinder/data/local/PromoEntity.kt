package id.hpdealfinder.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import id.hpdealfinder.data.EffortLevel
import id.hpdealfinder.data.KategoriPromo
import id.hpdealfinder.data.PromoValidityStatus
import id.hpdealfinder.data.SourceLink
import id.hpdealfinder.data.StockStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(
    tableName = "promos",
    indices = [
        Index(value = ["isInFeed", "eventTimestampMillis"]),
        Index(value = ["dedupSignature"]),
        Index(value = ["isSaved"])
    ]
)
data class PromoEntity(
    @PrimaryKey val id: String,
    val namaEvent: String,
    val freeItem: String,
    val ringkasan: String,
    val syaratKlaimJson: String,
    val namaMall: String,
    val kotaLokasi: String,
    val kategori: String,
    val effortLevel: String,
    val tanggalMulai: String,
    val tanggalBerakhir: String,
    val periodeTeks: String,
    val kuotaInfo: String,
    val statusStok: String,
    val validityStatus: String = "PERLU_VERIFIKASI",
    val relevanceScore: Int = 0,
    val detectedCapabilitiesJson: String = "[]",
    val aiSourceLabel: String = "Dijawab oleh AI Offline v1.0",
    val sourceLinksJson: String,
    val tagsJson: String,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val repostCount: Int = 0,
    val imageUrlsJson: String = "[]",
    val videoUrl: String? = null,
    val authorHandle: String = "@threads",
    val authorAvatarUrl: String? = null,
    val isAuthorVerified: Boolean = false,
    val sourceChannel: String = "PUBLIC",
    val dedupSignature: String = "",
    val cachedSection: String = "GRATISAN",
    val authorReplyNote: String? = null,
    val eventTimestampMillis: Long,
    val isInFeed: Boolean = true,
    val isSaved: Boolean = false,
    val savedAtMillis: Long? = null,
    val expiresAtMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class PromoItem(
    val id: String,
    val namaEvent: String,
    val freeItem: String,
    val ringkasan: String,
    val syaratKlaim: List<String>,
    val namaMall: String,
    val kotaLokasi: String,
    val kategori: KategoriPromo,
    val effortLevel: EffortLevel,
    val tanggalMulai: String,
    val tanggalBerakhir: String,
    val periodeTeks: String,
    val kuotaInfo: String,
    val statusStok: StockStatus,
    val validityStatus: PromoValidityStatus = PromoValidityStatus.PERLU_VERIFIKASI,
    val relevanceScore: Int = 0,
    val detectedCapabilities: List<String> = emptyList(),
    val aiSourceLabel: String = "Dijawab oleh AI Offline v1.0",
    val sourceLinks: List<SourceLink>,
    val tags: List<String>,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val repostCount: Int = 0,
    val imageUrls: List<String> = emptyList(),
    val videoUrl: String? = null,
    val authorHandle: String = "@threads",
    val authorAvatarUrl: String? = null,
    val isAuthorVerified: Boolean = false,
    val sourceChannel: String = "PUBLIC",
    val dedupSignature: String = "",
    val cachedSection: String = "GRATISAN",
    val authorReplyNote: String? = null,
    val eventTimestampMillis: Long,
    val isInFeed: Boolean,
    val isSaved: Boolean,
    val savedAtMillis: Long?,
    val expiresAtMillis: Long?,
    val updatedAtMillis: Long
)

private val jsonCodec = Json { ignoreUnknownKeys = true }

fun PromoEntity.toDomain(): PromoItem {
    val requirements = runCatching { jsonCodec.decodeFromString<List<String>>(syaratKlaimJson) }
        .getOrDefault(emptyList())
    val capabilities = runCatching { jsonCodec.decodeFromString<List<String>>(detectedCapabilitiesJson) }
        .getOrDefault(emptyList())
    val sources = runCatching { jsonCodec.decodeFromString<List<SourceLink>>(sourceLinksJson) }
        .getOrDefault(emptyList())
    val tags = runCatching { jsonCodec.decodeFromString<List<String>>(tagsJson) }
        .getOrDefault(emptyList())
    val images = runCatching { jsonCodec.decodeFromString<List<String>>(imageUrlsJson) }
        .getOrDefault(emptyList())

    return PromoItem(
        id = id,
        namaEvent = namaEvent,
        freeItem = freeItem,
        ringkasan = ringkasan,
        syaratKlaim = requirements,
        namaMall = namaMall,
        kotaLokasi = kotaLokasi,
        kategori = KategoriPromo.fromCode(kategori),
        effortLevel = EffortLevel.fromCode(effortLevel),
        tanggalMulai = tanggalMulai,
        tanggalBerakhir = tanggalBerakhir,
        periodeTeks = periodeTeks,
        kuotaInfo = kuotaInfo,
        statusStok = StockStatus.fromCode(statusStok),
        validityStatus = PromoValidityStatus.fromCode(validityStatus),
        relevanceScore = relevanceScore,
        detectedCapabilities = capabilities,
        aiSourceLabel = aiSourceLabel,
        sourceLinks = sources,
        tags = tags,
        likeCount = likeCount,
        replyCount = replyCount,
        repostCount = repostCount,
        imageUrls = images,
        videoUrl = videoUrl,
        authorHandle = authorHandle,
        authorAvatarUrl = authorAvatarUrl,
        isAuthorVerified = isAuthorVerified,
        sourceChannel = sourceChannel,
        dedupSignature = dedupSignature,
        cachedSection = cachedSection,
        authorReplyNote = authorReplyNote,
        eventTimestampMillis = eventTimestampMillis,
        isInFeed = isInFeed,
        isSaved = isSaved,
        savedAtMillis = savedAtMillis,
        expiresAtMillis = expiresAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

fun PromoItem.toEntity(): PromoEntity = PromoEntity(
    id = id,
    namaEvent = namaEvent,
    freeItem = freeItem,
    ringkasan = ringkasan,
    syaratKlaimJson = jsonCodec.encodeToString(syaratKlaim),
    namaMall = namaMall,
    kotaLokasi = kotaLokasi,
    kategori = kategori.code,
    effortLevel = effortLevel.code,
    tanggalMulai = tanggalMulai,
    tanggalBerakhir = tanggalBerakhir,
    periodeTeks = periodeTeks,
    kuotaInfo = kuotaInfo,
    statusStok = statusStok.code,
    validityStatus = validityStatus.code,
    relevanceScore = relevanceScore,
    detectedCapabilitiesJson = jsonCodec.encodeToString(detectedCapabilities),
    aiSourceLabel = aiSourceLabel,
    sourceLinksJson = jsonCodec.encodeToString(sourceLinks),
    tagsJson = jsonCodec.encodeToString(tags),
    likeCount = likeCount,
    replyCount = replyCount,
    repostCount = repostCount,
    imageUrlsJson = jsonCodec.encodeToString(imageUrls),
    videoUrl = videoUrl,
    authorHandle = authorHandle,
    authorAvatarUrl = authorAvatarUrl,
    isAuthorVerified = isAuthorVerified,
    sourceChannel = sourceChannel,
    dedupSignature = dedupSignature,
    cachedSection = cachedSection,
    authorReplyNote = authorReplyNote,
    eventTimestampMillis = eventTimestampMillis,
    isInFeed = isInFeed,
    isSaved = isSaved,
    savedAtMillis = savedAtMillis,
    expiresAtMillis = expiresAtMillis,
    updatedAtMillis = updatedAtMillis
)
