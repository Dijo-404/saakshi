package saakshi.rider.earnings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.R
import saakshi.rider.telemetry.Telemetry
import saakshi.shared.earnings.RegexParser
import java.io.File

private suspend fun evaluate(context: Context, llm: Llm): Pair<Score, File> = withContext(Dispatchers.IO) {
    var llmReady = true
    val outcomes = samples(context.assets.open("notifications.json").bufferedReader().use { it.readText() }).map { s ->
        val regex = RegexParser.parse(s.title, s.text)
        if (!llmReady) return@map Outcome(s, regex)
        val start = System.nanoTime()
        val wall = System.currentTimeMillis()
        val parsed = llm.parse(s.title, s.text)
        if (parsed == null) {
            llmReady = false
            return@map Outcome(s, regex)
        }
        Outcome(s, regex, parsed, (System.nanoTime() - start) / 1_000_000, Telemetry.latest.value["llm"]?.takeIf { it.time >= wall }?.tokensPerSec)
    }
    val file = File(context.filesDir, "eval/parser.csv").apply { parentFile?.mkdirs() }
    file.writeText(csv(outcomes))
    score(outcomes) to file
}

@Composable
fun EvalCard(llm: Llm) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Score, File>?>(null) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.earnings_eval_title), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
                {
                    running = true
                    scope.launch {
                        result = evaluate(context, llm)
                        running = false
                    }
                },
                enabled = !running,
            ) { Text(stringResource(if (running) R.string.earnings_eval_running else R.string.earnings_eval_run)) }
            result?.let { (score, file) ->
                val total = score.total
                Text(stringResource(R.string.earnings_eval_regex, score.regexCorrect, total, score.regexHandled * 100 / total.coerceAtLeast(1)))
                if (score.llmCorrect == null) {
                    Text(stringResource(R.string.earnings_eval_no_llm))
                } else {
                    Text(stringResource(R.string.earnings_eval_llm, score.llmCorrect, total, score.medianMs ?: 0L, score.medianTps ?: 0L))
                    Text(stringResource(R.string.earnings_eval_combined, score.combinedCorrect ?: 0, total))
                }
                Text(stringResource(R.string.earnings_eval_saved, file.path), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
