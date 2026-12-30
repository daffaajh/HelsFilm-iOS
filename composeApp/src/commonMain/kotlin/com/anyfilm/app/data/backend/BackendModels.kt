package com.anyfilm.app.data.backend

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Signed-in account, as returned by the backend auth endpoints. */
@Serializable
data class BackendUser(
    val id: String,
    val email: String,
    val createdAt: Long = 0,
    val plan: String = "free",
    val isPlus: Boolean = false,
    val planExpiresAt: Long? = null,
)

/** Subscription & billing status returned by `/v1/billing/status` and `/v1/billing/redeem`. */
@Serializable
data class BillingStatusDto(
    val plan: String = "free",
    val isPlus: Boolean = false,
    val expiresAt: Long? = null,
    val daysLeft: Int = 0,
    val priceIdr: Int = 12000,
    val planName: String = "HelsFilm Plus",
    val benefits: List<String> = emptyList(),
)

/**
 * A device owned by the account; [online] comes from the backend presence hub
 * (10s heartbeat) and [supportsTv] marks it as eligible for session handoff.
 */
@Serializable
data class BackendDevice(
    val id: String,
    val name: String,
    val platform: String,
    val online: Boolean = false,
    val supportsTv: Boolean = false,
    val activeTitle: String? = null,
)

/** Watch Party room state returned by create/join endpoints. */
@Serializable
data class WatchPartyRoomDto(
    val code: String = "",
    val title: String = "",
    val subjectId: String = "",
    val se: Int = 1,
    val ep: Int = 1,
    val positionMs: Long = 0L,
    val memberCount: Int = 1,
)

/** Result of a successful login/register: the user plus the two tokens. */
data class BackendSession(val user: BackendUser, val accessToken: String, val refreshToken: String)

/** The account's single active stream (one per account, shared by every device). */
@Serializable
data class PlaybackSession(
    val id: String,
    val deviceId: String,
    val deviceName: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

/** One cross-device watch-history entry. */
@Serializable
data class BackendHistoryItem(
    val key: String,
    val title: String,
    val subjectId: String = "",
    val season: Int = 1,
    val episode: Int = 1,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val posterUrl: String = "",
    val updatedAt: Long = 0,
)

/**
 * One page of watch history. It is iterable over [items] so callers can walk
 * the page like the list it wraps.
 */
@Serializable
data class BackendHistoryPage(
    val items: List<BackendHistoryItem>,
    val total: Int,
    val limit: Int,
    val offset: Int,
) : Iterable<BackendHistoryItem> {
    override fun iterator(): Iterator<BackendHistoryItem> = items.iterator()
}

/** In-app notification (new film, ...) from the account feed. */
@Serializable
data class BackendNotification(
    val id: String,
    val title: String,
    val message: String,
    val posterUrl: String = "",
    val url: String = "",
    val createdAt: Long = 0,
)

/**
 * An entry of the synced watchlist or favourites.
 *
 * The backend stores whatever JSON payload a client uploaded, so only the
 * fields shared by every client are typed; [raw] still holds the full object.
 */
data class BackendLibraryItem(
    val id: String,
    val title: String = "",
    val posterUrl: String = "",
    val provider: String = "",
    val year: String = "",
    val addedAt: Long = 0,
    val raw: JsonObject = JsonObject(emptyMap()),
)
