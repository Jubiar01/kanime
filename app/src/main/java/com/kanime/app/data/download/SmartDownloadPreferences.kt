package com.kanime.app.data.download

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persistence for Smart Download per-series subscriptions, pending auto-download retries,
 * deferred post-playback deletion IDs, and the last selected Next-N batch count.
 */
object SmartDownloadPreferences {
    private const val PREFS_NAME = "kanime_smart_download_prefs"
    private const val KEY_SUBSCRIPTIONS = "auto_download_subscriptions_v1"
    private const val KEY_PENDING_AUTO = "pending_auto_downloads_v1"
    private const val KEY_PENDING_DELETE_IDS = "pending_delete_download_ids_v1"
    private const val KEY_DEFAULT_NEXT_COUNT = "default_next_count_v1"

    private var prefs: SharedPreferences? = null

    private val _subscriptions = MutableStateFlow<Map<String, AutoDownloadSubscription>>(emptyMap())
    val subscriptionsFlow: StateFlow<Map<String, AutoDownloadSubscription>> = _subscriptions.asStateFlow()

    private val _pendingAuto = MutableStateFlow<List<PendingAutoDownload>>(emptyList())
    val pendingAutoFlow: StateFlow<List<PendingAutoDownload>> = _pendingAuto.asStateFlow()

    private val _pendingDeleteIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingDeleteIdsFlow: StateFlow<Set<String>> = _pendingDeleteIds.asStateFlow()

    private val _defaultNextCount = MutableStateFlow(SMART_DOWNLOAD_DEFAULT_NEXT_COUNT)
    val defaultNextCountFlow: StateFlow<Int> = _defaultNextCount.asStateFlow()

    val defaultNextCount: Int get() = _defaultNextCount.value

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _subscriptions.value = decodeSubscriptionsJson(sp.getString(KEY_SUBSCRIPTIONS, null))
        _pendingAuto.value = decodePendingAutoJson(sp.getString(KEY_PENDING_AUTO, null))
        _pendingDeleteIds.value = sp.getStringSet(KEY_PENDING_DELETE_IDS, emptySet())
            ?.filterTo(LinkedHashSet()) { it.isNotBlank() }
            .orEmpty()
        val count = sp.getInt(KEY_DEFAULT_NEXT_COUNT, SMART_DOWNLOAD_DEFAULT_NEXT_COUNT)
        _defaultNextCount.value = if (count > 0) count else SMART_DOWNLOAD_DEFAULT_NEXT_COUNT
    }

    internal fun resetForTests() {
        prefs = null
        _subscriptions.value = emptyMap()
        _pendingAuto.value = emptyList()
        _pendingDeleteIds.value = emptySet()
        _defaultNextCount.value = SMART_DOWNLOAD_DEFAULT_NEXT_COUNT
    }

    fun isSubscribed(animeId: String): Boolean = _subscriptions.value.containsKey(animeId)

    fun subscriptionFor(animeId: String): AutoDownloadSubscription? = _subscriptions.value[animeId]

    fun subscribedMalIds(): Set<Int> = _subscriptions.value.values.mapNotNullTo(HashSet()) { it.malId }

    @Synchronized
    fun setSubscription(subscription: AutoDownloadSubscription) {
        val updated = LinkedHashMap(_subscriptions.value).apply { put(subscription.animeId, subscription) }
        _subscriptions.value = updated
        prefs?.edit()?.putString(KEY_SUBSCRIPTIONS, encodeSubscriptionsJson(updated))?.apply()
    }

    @Synchronized
    fun removeSubscription(animeId: String) {
        if (animeId !in _subscriptions.value) return
        val updated = LinkedHashMap(_subscriptions.value).apply { remove(animeId) }
        _subscriptions.value = updated
        val filteredPending = _pendingAuto.value.filterNot { it.animeId == animeId }
        _pendingAuto.value = filteredPending
        prefs?.edit()
            ?.putString(KEY_SUBSCRIPTIONS, encodeSubscriptionsJson(updated))
            ?.putString(KEY_PENDING_AUTO, encodePendingAutoJson(filteredPending))
            ?.apply()
    }

    /** Swaps in a restored list and drops queued downloads for series no longer followed. */
    @Synchronized
    fun replaceSubscriptions(subscriptions: List<AutoDownloadSubscription>) {
        val updated = subscriptions.associateByTo(LinkedHashMap()) { it.animeId }
        val pending = _pendingAuto.value.filter { it.animeId in updated }
        _subscriptions.value = updated
        _pendingAuto.value = pending
        prefs?.edit()
            ?.putString(KEY_SUBSCRIPTIONS, encodeSubscriptionsJson(updated))
            ?.putString(KEY_PENDING_AUTO, encodePendingAutoJson(pending))
            ?.apply()
    }

    @Synchronized
    fun clearAllSubscriptions() {
        _subscriptions.value = emptyMap()
        _pendingAuto.value = emptyList()
        prefs?.edit()
            ?.remove(KEY_SUBSCRIPTIONS)
            ?.remove(KEY_PENDING_AUTO)
            ?.apply()
    }

    @Synchronized
    fun enqueuePendingAuto(item: PendingAutoDownload): Boolean {
        val current = _pendingAuto.value
        if (current.any { it.key == item.key }) return false
        val updated = (current + item).takeLast(SMART_DOWNLOAD_MAX_PENDING_AUTO)
        _pendingAuto.value = updated
        prefs?.edit()?.putString(KEY_PENDING_AUTO, encodePendingAutoJson(updated))?.apply()
        return true
    }

    @Synchronized
    fun replacePendingAuto(items: List<PendingAutoDownload>) {
        val bounded = items.takeLast(SMART_DOWNLOAD_MAX_PENDING_AUTO)
        _pendingAuto.value = bounded
        prefs?.edit()?.putString(KEY_PENDING_AUTO, encodePendingAutoJson(bounded))?.apply()
    }

    @Synchronized
    fun addPendingDeleteIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val updated = LinkedHashSet(_pendingDeleteIds.value).apply { addAll(ids) }
        if (updated.size == _pendingDeleteIds.value.size) return
        _pendingDeleteIds.value = updated
        prefs?.edit()?.putStringSet(KEY_PENDING_DELETE_IDS, updated)?.apply()
    }

    @Synchronized
    fun removePendingDeleteIds(ids: Collection<String>) {
        if (ids.isEmpty() || _pendingDeleteIds.value.isEmpty()) return
        val updated = LinkedHashSet(_pendingDeleteIds.value).apply { removeAll(ids.toSet()) }
        if (updated.size == _pendingDeleteIds.value.size) return
        _pendingDeleteIds.value = updated
        prefs?.edit()?.putStringSet(KEY_PENDING_DELETE_IDS, updated)?.apply()
    }

    @Synchronized
    fun setDefaultNextCount(count: Int) {
        val safe = count.coerceAtLeast(1)
        _defaultNextCount.value = safe
        prefs?.edit()?.putInt(KEY_DEFAULT_NEXT_COUNT, safe)?.apply()
    }
}
