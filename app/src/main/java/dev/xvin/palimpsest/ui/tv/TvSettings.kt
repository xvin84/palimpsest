package dev.xvin.palimpsest.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xvin.palimpsest.AppGraph
import dev.xvin.palimpsest.MainActivity
import dev.xvin.palimpsest.R
import dev.xvin.palimpsest.core.yandex.YDeviceCode
import dev.xvin.palimpsest.data.settings.ThemeMode
import dev.xvin.palimpsest.data.settings.UiStyle
import dev.xvin.palimpsest.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun TvSettings(graph: AppGraph, activity: MainActivity, hasAccess: Boolean, focus: TvFocus, yandexReady: Boolean) {
    val scan by graph.scanner.progress.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf<YDeviceCode?>(null) }
    var signingIn by remember { mutableStateOf(false) }
    var loginStatus by remember { mutableStateOf<Int?>(null) }
    var scanning by remember { mutableStateOf(false) }
    val setting = focus.item().widthIn(max = 360.dp).fillMaxWidth()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TvAction(tr(if (hasAccess) R.string.rescan else R.string.tv_allow_audio), focus.item(first = true).widthIn(max = 360.dp).fillMaxWidth()) {
            if (!hasAccess) activity.requestReadOnlyAccess()
            else if (!scan.running) scope.launch { scanning = true; graph.scanner.scan() }
        }
        when {
            scan.running -> TvMessage(tr(R.string.scan_looking))
            scan.error != null -> TvMessage(tr(R.string.scan_error, scan.error.orEmpty()))
            scanning -> TvMessage(tr(R.string.scan_no_changes, scan.files.toString()).takeIf { scan.changed == 0 }
                ?: tr(R.string.scan_done, scan.files.toString(), scan.done.toString(), scan.removed.toString()))
        }
        TvHeading(tr(R.string.settings_style))
        UiStyle.entries.forEach { style ->
            TvAction(tr(style.labelRes), setting, selected = style == settings?.uiStyle) {
                graph.appScope.launch { graph.settings.setUiStyle(style) }
            }
        }
        TvHeading(tr(R.string.settings_theme))
        ThemeMode.entries.forEach { theme ->
            TvAction(tr(theme.labelRes), setting, selected = theme == settings?.theme) {
                graph.appScope.launch { graph.settings.setTheme(theme) }
            }
        }
        TvHeading(tr(R.string.layout_mode))
        LayoutMode.entries.forEach { mode ->
            TvAction(tr(mode.labelRes), setting, selected = mode == settings?.layoutMode) {
                graph.appScope.launch { graph.settings.setLayoutMode(mode) }
            }
        }
        TvAction(tr(if (yandexReady) R.string.tv_sync_yandex else R.string.login_yandex_title), setting) {
            if (signingIn) return@TvAction
            scope.launch {
                signingIn = true
                loginStatus = R.string.loading
                try {
                    if (!yandexReady) {
                        val device = graph.remote.startYandexLogin()
                        code = device
                        if (graph.remote.finishYandexLogin(device) == null) {
                            loginStatus = R.string.login_code_expired
                            return@launch
                        }
                    }
                    code = null
                    graph.syncYandex()
                    loginStatus = if (graph.remote.status.value.error == null) R.string.tv_yandex_ready else R.string.tv_yandex_failed
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    loginStatus = R.string.tv_yandex_failed
                } finally {
                    code = null
                    signingIn = false
                }
            }
        }
        val device = code
        if (device != null) {
            TvMessage(tr(R.string.tv_yandex_code, device.verification_url))
            TvHeading(device.user_code)
        } else loginStatus?.let { TvMessage(tr(it)) }
    }
}
