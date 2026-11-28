package id.hpdealfinder.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.hpdealfinder.data.SortMode
import id.hpdealfinder.data.ai.AiProviderId
import id.hpdealfinder.data.ai.FreeAiConfig
import id.hpdealfinder.data.ai.LocalModelOption
import id.hpdealfinder.data.scraper.ScraperConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.mallHuntPrefs by preferencesDataStore(name = "mallhunt_prefs")

private const val LEGACY_HANDLES_V1 =
    "giladiskon, katalogpromosi, grandindonesia, centralparkmall, aeonmall_bsdcity, kotakasablanka, senayancity"
private const val LEGACY_HANDLES_V2 =
    "katalogpromosi, kotakasablanka, pondokindahmall.id, tunjungan_plaza, sociolla, chatimeindo, fore.coffee, kopikenangan.id, guardian_id, watsonsindo, minisoindo"

const val DEFAULT_THREADS_HANDLES_CSV =
    "katalogpromosi, uniqloindonesia, jktfoodbang, kotakasablanka, gandariacity, mallofindonesia, tunjungan_plaza, pondokindahmall.id, eventjakarta, chatimeindo, fore.coffee, kopikenangan.id, sociolla, guardian_id, watsonsindo, minisoindo, alfamart"

@Serializable
data class ThreadsAccountProfile(
    val id: String,
    val handle: String,
    val displayName: String = "",
    val cookieHeader: String = "",
    val addedAtMillis: Long = System.currentTimeMillis()
)

private val prefsJson = Json { ignoreUnknownKeys = true }

data class UserPrefs(
    val selectedCity: String = "Semua Kota",
    val lastSyncWibDate: String = "",
    val lastSyncMillis: Long = 0L,
    val hideSoldOut: Boolean = false,
    val localModelId: String = LocalModelOption.MULTILINGUAL_E5.id,
    val preferredAiProvider: AiProviderId = AiProviderId.AUTO,
    val monitoredHandlesCsv: String = DEFAULT_THREADS_HANDLES_CSV,
    val liveRefreshSeconds: Int = 30,
    val periodicSyncEnabled: Boolean = true,
    val periodicIntervalHours: Int = 1,
    val mallSortMode: SortMode = SortMode.NEWEST,
    val promoSortMode: SortMode = SortMode.NEWEST,
    val gratisanSortMode: SortMode = SortMode.NEWEST,
    val threadsAccounts: List<ThreadsAccountProfile> = emptyList(),
    val activeAccountId: String? = null
) {
    val activeAccount: ThreadsAccountProfile?
        get() = threadsAccounts.firstOrNull { it.id == activeAccountId }
            ?: threadsAccounts.firstOrNull()

    fun sortModeForSection(section: String): SortMode = when (section) {
        "MALL" -> mallSortMode
        "PROMO" -> promoSortMode
        "GRATISAN" -> gratisanSortMode
        else -> mallSortMode
    }

    fun toFreeAiConfig(): FreeAiConfig = FreeAiConfig(
        preferredProvider = preferredAiProvider
    )

    fun toScraperConfig(): ScraperConfig {
        val personalHandle = activeAccount?.handle?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
        val baseHandles = monitoredHandlesCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val mergedHandles = if (personalHandle != null) {
            (listOf(personalHandle) + baseHandles).distinct()
        } else {
            baseHandles
        }
        return ScraperConfig(
            monitoredHandles = mergedHandles,
            activeAccountHandle = personalHandle,
            activeCookieHeader = activeAccount?.cookieHeader?.takeIf { it.isNotBlank() }
        )
    }
}

class UserPrefsRepository(private val context: Context) {
    private object Keys {
        val SELECTED_CITY = stringPreferencesKey("selected_city")
        val LAST_SYNC_WIB_DATE = stringPreferencesKey("last_sync_wib_date")
        val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
        val HIDE_SOLD_OUT = booleanPreferencesKey("hide_sold_out")
        val LOCAL_MODEL_ID = stringPreferencesKey("local_model_id")
        val PREFERRED_AI_PROVIDER = stringPreferencesKey("preferred_ai_provider")
        val MONITORED_HANDLES = stringPreferencesKey("monitored_handles")
        val LIVE_REFRESH_MINUTES = intPreferencesKey("live_refresh_minutes")
        val LIVE_REFRESH_SECONDS = intPreferencesKey("live_refresh_seconds")
        val PERIODIC_SYNC_ENABLED = booleanPreferencesKey("periodic_sync_enabled")
        val PERIODIC_INTERVAL_HOURS = intPreferencesKey("periodic_interval_hours")
        val MALL_SORT_MODE = stringPreferencesKey("mall_sort_mode")
        val PROMO_SORT_MODE = stringPreferencesKey("promo_sort_mode")
        val GRATISAN_SORT_MODE = stringPreferencesKey("gratisan_sort_mode")
        val THREADS_ACCOUNTS_JSON = stringPreferencesKey("threads_accounts_json")
        val ACTIVE_ACCOUNT_ID = stringPreferencesKey("active_threads_account_id")
    }

    val prefsFlow: Flow<UserPrefs> = context.mallHuntPrefs.data.map { prefs ->
        val rawHandles = prefs[Keys.MONITORED_HANDLES]?.trim().orEmpty()
        val effectiveHandles = when {
            rawHandles.isEmpty() || rawHandles == LEGACY_HANDLES_V1 || rawHandles == LEGACY_HANDLES_V2 ->
                DEFAULT_THREADS_HANDLES_CSV
            else -> rawHandles
        }
        val accounts = runCatching {
            val raw = prefs[Keys.THREADS_ACCOUNTS_JSON].orEmpty()
            if (raw.isBlank()) emptyList() else prefsJson.decodeFromString<List<ThreadsAccountProfile>>(raw)
        }.getOrDefault(emptyList())

        val refreshSeconds = prefs[Keys.LIVE_REFRESH_SECONDS]
            ?: prefs[Keys.LIVE_REFRESH_MINUTES]?.let { it.coerceAtLeast(1) * 60 }
            ?: 30

        UserPrefs(
            selectedCity = prefs[Keys.SELECTED_CITY] ?: "Semua Kota",
            lastSyncWibDate = prefs[Keys.LAST_SYNC_WIB_DATE] ?: "",
            lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS] ?: 0L,
            hideSoldOut = prefs[Keys.HIDE_SOLD_OUT] ?: false,
            localModelId = prefs[Keys.LOCAL_MODEL_ID] ?: LocalModelOption.MULTILINGUAL_E5.id,
            preferredAiProvider = AiProviderId.fromName(prefs[Keys.PREFERRED_AI_PROVIDER]),
            monitoredHandlesCsv = effectiveHandles,
            liveRefreshSeconds = refreshSeconds.coerceAtLeast(15),
            periodicSyncEnabled = prefs[Keys.PERIODIC_SYNC_ENABLED] ?: true,
            periodicIntervalHours = prefs[Keys.PERIODIC_INTERVAL_HOURS] ?: 1,
            mallSortMode = SortMode.fromName(prefs[Keys.MALL_SORT_MODE]),
            promoSortMode = SortMode.fromName(prefs[Keys.PROMO_SORT_MODE]),
            gratisanSortMode = SortMode.fromName(prefs[Keys.GRATISAN_SORT_MODE]),
            threadsAccounts = accounts,
            activeAccountId = prefs[Keys.ACTIVE_ACCOUNT_ID]
        )
    }

    suspend fun getSnapshot(): UserPrefs = prefsFlow.first()

    suspend fun setSelectedCity(city: String) {
        context.mallHuntPrefs.edit { it[Keys.SELECTED_CITY] = city }
    }

    suspend fun setHideSoldOut(hide: Boolean) {
        context.mallHuntPrefs.edit { it[Keys.HIDE_SOLD_OUT] = hide }
    }

    suspend fun setLocalModelId(modelId: String) {
        context.mallHuntPrefs.edit { it[Keys.LOCAL_MODEL_ID] = modelId }
    }

    suspend fun setPreferredAiProvider(provider: AiProviderId) {
        context.mallHuntPrefs.edit { it[Keys.PREFERRED_AI_PROVIDER] = provider.name }
    }

    suspend fun setCategorySortMode(section: String, mode: SortMode) {
        context.mallHuntPrefs.edit {
            when (section) {
                "MALL" -> it[Keys.MALL_SORT_MODE] = mode.name
                "PROMO" -> it[Keys.PROMO_SORT_MODE] = mode.name
                "GRATISAN" -> it[Keys.GRATISAN_SORT_MODE] = mode.name
            }
        }
    }

    suspend fun recordSync(wibDateIso: String, nowMillis: Long) {
        context.mallHuntPrefs.edit {
            it[Keys.LAST_SYNC_WIB_DATE] = wibDateIso
            it[Keys.LAST_SYNC_MILLIS] = nowMillis
        }
    }

    suspend fun saveOrUpdateAccount(account: ThreadsAccountProfile, makeActive: Boolean = true) {
        context.mallHuntPrefs.edit { prefs ->
            val current = runCatching {
                val raw = prefs[Keys.THREADS_ACCOUNTS_JSON].orEmpty()
                if (raw.isBlank()) emptyList() else prefsJson.decodeFromString<List<ThreadsAccountProfile>>(raw)
            }.getOrDefault(emptyList()).toMutableList()

            val existingIdx = current.indexOfFirst {
                it.id == account.id ||
                    (it.handle.equals(account.handle, ignoreCase = true) && account.handle.isNotBlank())
            }
            if (existingIdx >= 0) {
                current[existingIdx] = account
            } else {
                current.add(account)
            }
            prefs[Keys.THREADS_ACCOUNTS_JSON] = prefsJson.encodeToString(current)
            if (makeActive) {
                prefs[Keys.ACTIVE_ACCOUNT_ID] = account.id
            }
        }
    }

    suspend fun setActiveAccount(accountId: String?) {
        context.mallHuntPrefs.edit { prefs ->
            if (accountId == null) {
                prefs.remove(Keys.ACTIVE_ACCOUNT_ID)
            } else {
                prefs[Keys.ACTIVE_ACCOUNT_ID] = accountId
            }
        }
    }

    suspend fun removeAccount(accountId: String) {
        context.mallHuntPrefs.edit { prefs ->
            val current = runCatching {
                val raw = prefs[Keys.THREADS_ACCOUNTS_JSON].orEmpty()
                if (raw.isBlank()) emptyList() else prefsJson.decodeFromString<List<ThreadsAccountProfile>>(raw)
            }.getOrDefault(emptyList()).filterNot { it.id == accountId }

            prefs[Keys.THREADS_ACCOUNTS_JSON] = prefsJson.encodeToString(current)
            if (prefs[Keys.ACTIVE_ACCOUNT_ID] == accountId) {
                val nextId = current.firstOrNull()?.id
                if (nextId != null) {
                    prefs[Keys.ACTIVE_ACCOUNT_ID] = nextId
                } else {
                    prefs.remove(Keys.ACTIVE_ACCOUNT_ID)
                }
            }
        }
    }

    suspend fun saveAiAndScraperSettings(updated: UserPrefs) {
        context.mallHuntPrefs.edit {
            it[Keys.LOCAL_MODEL_ID] = updated.localModelId
            it[Keys.PREFERRED_AI_PROVIDER] = updated.preferredAiProvider.name
            it[Keys.MONITORED_HANDLES] = updated.monitoredHandlesCsv
            it[Keys.LIVE_REFRESH_SECONDS] = updated.liveRefreshSeconds.coerceAtLeast(15)
            it[Keys.PERIODIC_SYNC_ENABLED] = updated.periodicSyncEnabled
            it[Keys.PERIODIC_INTERVAL_HOURS] = updated.periodicIntervalHours
            it[Keys.MALL_SORT_MODE] = updated.mallSortMode.name
            it[Keys.PROMO_SORT_MODE] = updated.promoSortMode.name
            it[Keys.GRATISAN_SORT_MODE] = updated.gratisanSortMode.name
        }
    }
}
