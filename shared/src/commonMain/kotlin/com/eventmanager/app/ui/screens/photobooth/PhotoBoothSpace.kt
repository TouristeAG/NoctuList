package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.photobooth.PhotoBoothLockIn
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.screens.AdminAuthRoute
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel

/**
 * The PhotoBooth as the welcome screen opens it: the booth, its settings, or the admin check the exit lock asks for
 * before either. The session is kept while the settings or the admin check are open; the booth and its camera
 * leave the composition meanwhile, so the badge scanner of the admin check has the camera to itself. It ends when the group leaves ([PhotoBoothFlow]) or when an administrator turns the space off,
 * here or on another device, which also sends the device back through [onExit].
 */
@Composable
fun PhotoBoothSpace(
    viewModel: EventManagerViewModel,
    platformContext: PlatformContext,
    onExit: () -> Unit,
    /** After a factory reset from the booth's settings: the host shows the setup wizard. */
    onFactoryResetComplete: () -> Unit = onExit,
) {
    // Kept through a change of theme, font size or language (the screen is rebuilt, the app goes on), not through
    // a restart of the app: a booth brought back by the system opens on the booth, never on its settings without the check.
    var inSettings by rememberSaveable(saver = SettingsOpenSaver) { mutableStateOf(false) }
    var pendingAuth by rememberSaveable { mutableStateOf<PhotoBoothAuthTarget?>(null) }

    val lockIn = remember(platformContext) {
        val settings = settingsManagerFor(platformContext)
        PhotoBoothLockIn(
            isExitLockOn = settings::isPhotoBoothExitLockEnabled,
            read = settings::isPhotoBoothLockedIn,
            write = settings::setPhotoBoothLockedIn,
        )
    }

    val spaces by viewModel.enabledSpaces.collectAsState()
    LaunchedEffect(spaces.photobooth) {
        if (!spaces.photobooth) {
            lockIn.onSpaceOff()
            viewModel.photoBoothSessionHolder.endSessionNow()
            onExit()
        }
    }

    val authTarget = pendingAuth
    when {
        authTarget != null -> AdminAuthRoute(
            platformContext = platformContext,
            viewModel = viewModel,
            onAuthSuccess = {
                pendingAuth = null
                when (authTarget) {
                    PhotoBoothAuthTarget.Exit -> {
                        lockIn.onAdminExit()
                        viewModel.photoBoothSessionHolder.endSessionNow()
                        onExit()
                    }
                    PhotoBoothAuthTarget.Settings -> inSettings = true
                }
            },
            onBack = { pendingAuth = null },
        )
        inSettings -> PhotoBoothSettingsScreen(
            viewModel,
            platformContext,
            onBack = { inSettings = false },
            onFactoryResetComplete = {
                viewModel.photoBoothSessionHolder.endSessionNow()
                onFactoryResetComplete()
            },
        )
        else -> {
            // The booth is on screen, also when coming back from its settings or the admin check.
            LaunchedEffect(Unit) { lockIn.onBoothShown() }
            PhotoBoothFlow(
            viewModel,
            platformContext,
            onExit = {
                lockIn.onFreeExit()
                onExit()
            },
            onOpenSettings = { inSettings = true },
            onAdminCheck = { pendingAuth = it },
            )
        }
    }
}

/** Differs at each start of the app: what was saved by an earlier run is told apart from what this one saved. */
private val appRun: Long = kotlin.random.Random.nextLong()

/** What is saved for "the settings are open": the flag and the run of the app that saved it. */
internal fun saveSettingsOpen(open: Boolean, run: Long): List<Any> = listOf(open, run)

/** The settings are open again only when the same run of the app saved them open. */
internal fun restoreSettingsOpen(saved: List<Any>, run: Long): Boolean =
    saved.getOrNull(0) == true && saved.getOrNull(1) == run

private val SettingsOpenSaver = Saver<MutableState<Boolean>, List<Any>>(
    save = { saveSettingsOpen(it.value, appRun) },
    restore = { mutableStateOf(restoreSettingsOpen(it, appRun)) },
)
