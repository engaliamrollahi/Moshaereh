package com.example.update

import android.content.Context
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "PlayInAppUpdateManager"

enum class PlayUpdateUiState {
    IDLE,
    DOWNLOADING,
    DOWNLOADED
}

class PlayInAppUpdateManager(context: Context) {

    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(context.applicationContext)

    private val _updateState = MutableStateFlow(PlayUpdateUiState.IDLE)
    val updateState: StateFlow<PlayUpdateUiState> = _updateState.asStateFlow()

    private val installStateListener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> _updateState.value = PlayUpdateUiState.DOWNLOADING
            InstallStatus.DOWNLOADED -> _updateState.value = PlayUpdateUiState.DOWNLOADED
            InstallStatus.INSTALLED, InstallStatus.CANCELED, InstallStatus.FAILED -> {
                _updateState.value = PlayUpdateUiState.IDLE
            }
            else -> Unit
        }
    }

    fun register() {
        try {
            appUpdateManager.registerListener(installStateListener)
        } catch (e: Exception) {
            Log.d(TAG, "Unable to register Play update listener: ${e.message}")
        }
    }

    fun unregister() {
        try {
            appUpdateManager.unregisterListener(installStateListener)
        } catch (_: Exception) {
        }
    }

    /**
     * Checks Google Play for lightweight delta updates (AppUpdateType.FLEXIBLE).
     * Safely no-ops on sideloaded builds or devices without Play Store.
     */
    fun checkForFlexibleUpdate(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        try {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { appUpdateInfo ->
                    if (appUpdateInfo.installStatus() == InstallStatus.DOWNLOADED) {
                        _updateState.value = PlayUpdateUiState.DOWNLOADED
                        return@addOnSuccessListener
                    }
                    val updateAvailable =
                        appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                            appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                    if (updateAvailable) {
                        appUpdateManager.startUpdateFlowForResult(
                            appUpdateInfo,
                            launcher,
                            AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
                        )
                    }
                }
                .addOnFailureListener { e ->
                    Log.d(TAG, "Play In-App Update check unavailable: ${e.message}")
                }
        } catch (e: Exception) {
            Log.d(TAG, "Play In-App Update check skipped: ${e.message}")
        }
    }

    fun resumeIfDownloaded() {
        try {
            appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    _updateState.value = PlayUpdateUiState.DOWNLOADED
                }
            }
        } catch (_: Exception) {
        }
    }

    fun completeUpdate() {
        try {
            appUpdateManager.completeUpdate()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to complete Play update", e)
        }
    }
}
