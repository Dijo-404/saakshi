package saakshi.rider.models

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import saakshi.rider.BuildConfig
import saakshi.rider.R
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Dots
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Link

private sealed interface Status {
    data class Copying(val done: Long, val total: Long) : Status
    data object Done : Status
    data object Missing : Status
    data class NoSpace(val needed: Long, val free: Long) : Status
    data object Cancelled : Status
    data object Failed : Status
}

@Composable
fun ModelsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf(Target.LLM) }
    var status by remember { mutableStateOf<Status?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var version by remember { mutableIntStateOf(0) }
    val size = { bytes: Long -> Formatter.formatShortFileSize(context, bytes) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        val into = target
        job = scope.launch {
            status = try {
                val files = Import.list(context, tree, into)
                val needed = files.sumOf { it.size.coerceAtLeast(0) }
                val free = Models.dir(context, into.kind).usableSpace
                when {
                    !into.complete(files.map { it.name }) -> Status.Missing
                    !Import.fits(needed, free) -> Status.NoSpace(needed, free)
                    else -> {
                        status = Status.Copying(0, needed)
                        Import.copy(context, files, into) { status = Status.Copying(it, needed) }
                        Status.Done
                    }
                }
            } catch (e: CancellationException) {
                Status.Cancelled
            } catch (e: Exception) {
                Status.Failed
            }
            job = null
            version++
        }
    }

    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Link(onBack) { Text(stringResource(R.string.models_back)) }
        Text(stringResource(R.string.models_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.models_intro))

        Target.entries.forEach { t ->
            Row(
                Modifier.fillMaxWidth().selectable(t == target, enabled = job == null, role = Role.RadioButton) { target = t },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(t == target, onClick = null, enabled = job == null)
                Text(stringResource(t.label), Modifier.padding(start = 8.dp))
            }
        }
        Cta({ pick.launch(null) }, Modifier.fillMaxWidth(), enabled = job == null) { Text(stringResource(R.string.models_load)) }

        when (val s = status) {
            is Status.Copying -> {
                LinearProgressIndicator({ if (s.total > 0) s.done.toFloat() / s.total else 0f }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.models_copying, size(s.done), size(s.total)))
                Ghost({ job?.cancel() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.models_cancel)) }
            }
            Status.Done -> Text(stringResource(R.string.models_done))
            Status.Missing -> Text(stringResource(R.string.models_missing), color = MaterialTheme.colorScheme.error)
            is Status.NoSpace -> Text(stringResource(R.string.models_no_space, size(s.needed), size(s.free)), color = MaterialTheme.colorScheme.error)
            Status.Cancelled -> Text(stringResource(R.string.models_cancelled))
            Status.Failed -> Text(stringResource(R.string.models_failed), color = MaterialTheme.colorScheme.error)
            null -> {}
        }

        Dots()
        Text(stringResource(R.string.models_installed), style = MaterialTheme.typography.titleMedium)
        Target.entries.forEach { t ->
            val files = remember(version, job) { Models.dir(context, t.kind).listFiles()?.filter { it.isFile }.orEmpty() }
            Text(stringResource(t.label), style = MaterialTheme.typography.titleSmall)
            if (files.isEmpty()) Text(stringResource(R.string.models_none), style = MaterialTheme.typography.bodySmall)
            files.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${f.name} · ${size(f.length())}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Link({ f.delete(); version++ }, enabled = job == null) { Text(stringResource(R.string.models_delete)) }
                }
            }
        }

        // Developer route: only in test builds.
        if (BuildConfig.TOOLS) {
            Dots()
            Text(stringResource(R.string.models_adb), style = MaterialTheme.typography.titleMedium)
            SelectionContainer {
                Text(
                    Target.entries.joinToString("\n") { "adb push <file> ${Models.dir(context, it.kind).absolutePath}/" },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
