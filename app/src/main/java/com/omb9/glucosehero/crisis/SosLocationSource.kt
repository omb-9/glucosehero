package com.omb9.glucosehero.crisis

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.omb9.glucosehero.util.CrisisDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Platform location reads for caregiver SOS. [HypoSosManager] keeps the
 * permission check; this source must still no-op without it.
 *
 * API 30+: [LocationManager.getCurrentLocation]. API 26-29:
 * one-shot [LocationManager.requestLocationUpdates]. Last-known is collected
 * from FUSED (API 31+), GPS, and NETWORK; selection is accuracy then
 * freshness, not first provider that returns a row.
 */
interface SosLocationSource {
    /**
     * One-shot current fix. Must cancel the platform request if the
     * coroutine is cancelled. The caller enforces
     * [CrisisDetector.SOS_LOCATION_FIX_TIMEOUT_MILLIS] with
     * [withTimeoutOrNull]; this method must not hang after cancellation.
     */
    suspend fun requestCurrentFix(): SosLocationCandidate?

    fun lastKnownFixes(): List<SosLocationCandidate>
}

@Singleton
class AndroidSosLocationSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : SosLocationSource {

    private val manager: LocationManager?
        get() = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    override suspend fun requestCurrentFix(): SosLocationCandidate? {
        if (!hasLocationPermission()) return null
        val manager = manager ?: return null
        val provider = preferredCurrentProvider(manager) ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            requestCurrentApi30(manager, provider)
        } else {
            requestCurrentPreR(manager, provider)
        }
    }

    override fun lastKnownFixes(): List<SosLocationCandidate> {
        if (!hasLocationPermission()) return emptyList()
        val manager = manager ?: return emptyList()
        return lastKnownProviders().mapNotNull { provider ->
            @SuppressLint("MissingPermission")
            val location = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            location?.toSosLocationCandidate()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    @SuppressLint("MissingPermission")
    private suspend fun requestCurrentApi30(
        manager: LocationManager,
        provider: String,
    ): SosLocationCandidate? = suspendCancellableCoroutine { cont ->
        val cancellation = CancellationSignal()
        cont.invokeOnCancellation { cancellation.cancel() }
        val executor = ContextCompat.getMainExecutor(context)
        runCatching {
            manager.getCurrentLocation(provider, cancellation, executor) { location ->
                if (cont.isActive) cont.resume(location?.toSosLocationCandidate())
            }
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }

    /**
     * API 26-29 have no [LocationManager.getCurrentLocation]. One-shot
     * [LocationManager.requestLocationUpdates] with the same caller timeout.
     */
    @SuppressLint("MissingPermission")
    private suspend fun requestCurrentPreR(
        manager: LocationManager,
        provider: String,
    ): SosLocationCandidate? = suspendCancellableCoroutine { cont ->
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                runCatching { manager.removeUpdates(this) }
                if (cont.isActive) cont.resume(location.toSosLocationCandidate())
            }
        }
        cont.invokeOnCancellation {
            runCatching { manager.removeUpdates(listener) }
        }
        runCatching {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }

    /**
     * Best enabled provider for a single current-fix attempt: FUSED on API
     * 31+, then GPS, then NETWORK. Last-known collection is separate and
     * gathers every provider in [lastKnownProviders].
     */
    private fun preferredCurrentProvider(manager: LocationManager): String? {
        val ranked = lastKnownProviders()
        return ranked.firstOrNull { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        } ?: ranked.firstOrNull { provider ->
            runCatching { provider in manager.allProviders }.getOrDefault(false)
        }
    }

    private fun lastKnownProviders(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(LocationManager.FUSED_PROVIDER)
        }
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }
}

internal fun Location.toSosLocationCandidate(): SosLocationCandidate = SosLocationCandidate(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = if (hasAccuracy()) accuracy else null,
    timeMillis = time,
    hasAccuracy = hasAccuracy(),
)

internal fun SosLocationCandidate.isUsable(nowMillis: Long): Boolean {
    if (!latitude.isFinite() || !longitude.isFinite()) return false
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return false
    if (!CrisisDetector.isSosLocationFresh(timeMillis, nowMillis)) return false
    if (!hasAccuracy) return false
    val accuracy = accuracyMeters ?: return false
    return CrisisDetector.isSosLocationAccurateEnough(accuracy)
}

/**
 * Among candidates that pass age and accuracy filters, prefer the most
 * accurate (smallest metres), then the freshest [SosLocationCandidate.timeMillis].
 */
internal fun selectSosLocation(
    candidates: List<SosLocationCandidate>,
    nowMillis: Long,
): SosLocationFix? {
    val usable = candidates.filter { it.isUsable(nowMillis) }
    val best = usable.minWithOrNull(
        compareBy<SosLocationCandidate> { it.accuracyMeters ?: Float.MAX_VALUE }
            .thenByDescending { it.timeMillis },
    ) ?: return null
    val accuracy = best.accuracyMeters ?: return null
    return SosLocationFix(
        latitude = best.latitude,
        longitude = best.longitude,
        accuracyMeters = accuracy,
        timeMillis = best.timeMillis,
    )
}

/**
 * Tries a fresh platform fix for up to [timeoutMillis], then selects among
 * that result plus last-known. Timeout returns rather than hanging; dispatch
 * may then use a filtered last-known or none.
 *
 * This wait is for [HypoSosManager] dispatch after the countdown has already
 * expired. 20 seconds is shorter than [CrisisDetector.MIN_SOS_TIMEOUT_MINUTES]
 * so it cannot push an in-progress countdown past the user's dismiss window.
 */
internal suspend fun resolveSosLocation(
    source: SosLocationSource,
    nowMillis: Long,
    timeoutMillis: Long = CrisisDetector.SOS_LOCATION_FIX_TIMEOUT_MILLIS,
): SosLocationFix? {
    val current = withTimeoutOrNull(timeoutMillis) { source.requestCurrentFix() }
    return selectSosLocation(
        candidates = listOfNotNull(current) + source.lastKnownFixes(),
        nowMillis = nowMillis,
    )
}

/**
 * Map-link clause for the caregiver SMS. Null means no usable fix; never
 * embed a rejected last-known. Age text and localization are Task 3.
 */
internal fun sosLocationClause(location: SosLocationFix?): String =
    if (location != null) {
        "https://maps.google.com/?q=${location.latitude},${location.longitude}"
    } else {
        "location unavailable"
    }

internal fun formatSosMessage(pending: HypoSosPending, location: SosLocationFix?): String =
    "GlucoseHero SOS: severe low glucose ${pending.glucoseMgdl.toInt()} mg/dL, " +
        "trend ${pending.trendLabel}. ${sosLocationClause(location)}"
