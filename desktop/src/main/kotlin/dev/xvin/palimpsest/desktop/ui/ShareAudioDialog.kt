package dev.xvin.palimpsest.desktop.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.xvin.palimpsest.desktop.data.AudioFilesTransfer
import dev.xvin.palimpsest.desktop.data.FileOps
import dev.xvin.palimpsest.desktop.data.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.io.File
import javax.swing.JFileChooser

@Composable
internal fun ShareAudioDialog(tracks: List<Track>, onDismiss: () -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var job by remember(tracks) { mutableStateOf<Job?>(null) }
    var error by remember(tracks) { mutableStateOf<String?>(null) }
    val one = tracks.size == 1
    fun share(folder: File?) {
        error = null
        job = scope.launch(Dispatchers.Main) {
            try {
                var shownFile = folder
                graph.audioShare.withFiles(tracks) { files ->
                    if (folder == null) {
                        Toolkit.getDefaultToolkit().systemClipboard.setContents(AudioFilesTransfer(files), null)
                        true
                    } else {
                        val exported = graph.audioShare.exportCopies(files, folder)
                        shownFile = exported.singleOrNull() ?: folder
                        false
                    }
                }
                if (folder == null) {
                    nav.toast(t("Аудио в буфере обмена — вставь его в нужное приложение", "Audio copied — paste it into the app you want"))
                } else {
                    nav.toast(t("Аудио сохранено", "Audio saved"), t("Показать", "Show")) { FileOps.showInFolder(shownFile) }
                }
                onDismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = if (folder == null) t("Не удалось скопировать аудио. Можно сохранить его в папку.", "Couldn't copy the audio. You can save it to a folder instead.")
                    else t("Не удалось сохранить аудио. Проверь доступ к треку и папке.", "Couldn't save the audio. Check access to the track and folder.")
            } finally {
                job = null
            }
        }
    }
    fun chooseFolder() {
        val chooser = JFileChooser().apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = t("Куда сохранить аудио", "Where to save audio")
        }
        val parent = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
        if (chooser.showDialog(parent, t("Сохранить", "Save")) == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.let(::share)
        }
    }

    PDialog(
        if (one) t("Поделиться аудиофайлом", "Share audio file") else t("Поделиться аудиофайлами", "Share audio files"),
        onDismiss,
        width = 560.dp,
        subtitle = if (one) tracks.single().title else tracksCount(tracks.size),
        dismissible = job == null,
        buttons = {
            PButton(t("Отмена", "Cancel"), { job?.cancel() ?: onDismiss() }, kind = Kind.GHOST)
            PButton(t("Сохранить в папку…", "Save to folder…"), ::chooseFolder, icon = Icons.Rounded.FolderOpen, enabled = job == null)
            PButton(t("Копировать аудио", "Copy audio"), { share(null) }, icon = Icons.Rounded.ContentCopy, kind = Kind.PRIMARY, enabled = job == null)
        },
    ) {
        Text(
            if (job != null) t("Готовлю аудиофайлы…", "Preparing audio files…")
            else t("Вставь скопированное аудио в другое приложение или сохрани копию для отправки. Облачные треки не добавляются в загрузки медиатеки.",
                "Paste the copied audio into another app or save a copy to send. Sharing does not add cloud tracks to your library downloads."),
            color = LocalPal.current.muted,
            style = MaterialTheme.typography.bodyMedium,
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    }
}
