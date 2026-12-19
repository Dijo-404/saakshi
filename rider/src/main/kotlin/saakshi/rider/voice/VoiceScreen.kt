package saakshi.rider.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.earnings.rupees
import saakshi.rider.ui.Cta
import saakshi.shared.scoring.Refusal
import saakshi.shared.voice.Intent
import saakshi.shared.voice.Intents

private val LANGS = listOf("en" to R.string.settings_lang_en, "ta" to R.string.settings_lang_ta, "hi" to R.string.settings_lang_hi)

private enum class Mic { IDLE, LISTENING, THINKING }

private data class Reply(val question: String, val intent: Intent?, val text: String, val spoken: Boolean)

@Composable
fun VoiceScreen(graph: Graph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val system = LocalConfiguration.current.locales[0].language
    var lang by rememberSaveable { mutableStateOf(graph.prefs.language.ifEmpty { system }.takeIf { l -> LANGS.any { it.first == l } } ?: "en") }
    val stt = remember { Stt(context.applicationContext) }
    val speaker = remember { Speaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    // Off the main thread: release waits for any decode still running.
    DisposableEffect(lang) { onDispose { thread { stt.release() } } }
    val sttReady = remember(lang) { stt.available(lang) }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val askMic = rememberLauncherForActivityResult(RequestPermission()) { granted = it }
    val held = remember { AtomicBoolean(false) }
    var mic by remember { mutableStateOf(Mic.IDLE) }
    var reply by remember { mutableStateOf<Reply?>(null) }
    var failed by remember { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }

    fun ask(question: String) = scope.launch {
        mic = Mic.THINKING
        failed = false
        val intent = Intents.match(question, lang)
        runCatching { respond(graph, context, intent, lang) }
            .onSuccess { reply = Reply(question, intent, it, speaker.speak(it, lang)) }
            .onFailure { failed = true }
        mic = Mic.IDLE
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LANGS.forEach { (tag, label) ->
                FilterChip(selected = tag == lang, onClick = { lang = tag }, label = { Text(stringResource(label)) })
            }
        }
        if (!sttReady) Notice(if (BuildConfig.TOOLS) stringResource(R.string.voice_model_missing, lang) else stringResource(R.string.voice_model_missing_plain))
        if (sttReady && !granted) Notice(stringResource(R.string.voice_mic_why))

        val enabled = sttReady && mic == Mic.IDLE
        val (fill, ink) = when {
            mic == Mic.LISTENING -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.onError
            enabled -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        }
        val micLabel = stringResource(
            when (mic) {
                Mic.LISTENING -> R.string.voice_listening
                Mic.THINKING -> R.string.voice_thinking
                Mic.IDLE -> R.string.voice_hold
            },
        )
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(168.dp)
                .clip(CircleShape)
                .background(fill)
                .semantics { contentDescription = micLabel }
                .pointerInput(sttReady, granted) {
                    detectTapGestures(
                        onPress = {
                            if (sttReady && !granted) askMic.launch(Manifest.permission.RECORD_AUDIO)
                            if (sttReady && granted && mic == Mic.IDLE) {
                                held.set(true)
                                mic = Mic.LISTENING
                                scope.launch {
                                    val text = hear(stt, held, lang) { mic = Mic.THINKING }
                                    if (text == null) {
                                        failed = true
                                        mic = Mic.IDLE
                                    } else {
                                        ask(text)
                                    }
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    held.set(false)
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                micLabel,
                Modifier.padding(16.dp),
                color = ink,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
        }

        OutlinedTextField(
            typed,
            { typed = it },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.voice_type_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (typed.isNotBlank() && mic == Mic.IDLE) ask(typed.trim()) }),
        )
        Cta({ ask(typed.trim()) }, Modifier.fillMaxWidth(), enabled = typed.isNotBlank() && mic == Mic.IDLE) {
            Text(stringResource(R.string.voice_ask))
        }

        if (failed) Text(stringResource(R.string.voice_failed), color = MaterialTheme.colorScheme.error)
        reply?.let { Answer(it) }
    }
}

@Composable
private fun Notice(text: String) {
    OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Text(text, Modifier.padding(16.dp))
    }
}

@Composable
private fun Answer(reply: Reply) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.voice_you_asked, reply.question), style = MaterialTheme.typography.bodyMedium)
            reply.intent?.let { Text(stringResource(R.string.voice_understood, stringResource(intentLabel(it))), style = MaterialTheme.typography.bodyMedium) }
            Text(reply.text, style = MaterialTheme.typography.headlineSmall)
            if (!reply.spoken) Text(stringResource(R.string.voice_no_tts), style = MaterialTheme.typography.bodySmall)
        }
    }
}

// RECORD_AUDIO is checked by the caller before the press starts recording.
@SuppressLint("MissingPermission")
private suspend fun hear(stt: Stt, held: AtomicBoolean, lang: String, onRecorded: () -> Unit): String? = runCatching {
    val audio = Recorder.record(held)
    onRecorded()
    withContext(Dispatchers.Default) { stt.transcribe(audio, lang) }
}.getOrNull()

private suspend fun respond(graph: Graph, context: Context, intent: Intent?, lang: String): String {
    val res = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) },
    ).resources
    if (intent == null) return res.getString(R.string.voice_help)
    val answer = withContext(Dispatchers.IO) { Answers.answer(intent, graph.store.inputs(), System.currentTimeMillis()) }
    return sentence(res, answer)
}

private fun sentence(res: Resources, answer: Answer): String {
    val demo = (answer as? Answer.Earned)?.demo == true || (answer as? Answer.Worked)?.demo == true
    val text = when (answer) {
        is Answer.Earned -> res.getString(
            when (answer.intent) {
                Intent.EARNINGS_TODAY -> R.string.voice_earned_today
                Intent.EARNINGS_MONTH -> R.string.voice_earned_month
                else -> R.string.voice_earned_week
            },
            rupees(answer.paise),
        )
        is Answer.Worked -> res.getString(R.string.voice_worked_week, answer.minutes / 60, answer.minutes % 60)
        is Answer.Passport -> answer.refusal?.let { res.getString(R.string.voice_passport_not_ready, res.getString(refusalText(it))) }
            ?: res.getString(R.string.voice_passport_ready)
    }
    return if (demo) text + " " + res.getString(R.string.voice_demo_suffix) else text
}

private fun refusalText(reason: Refusal) = when (reason) {
    Refusal.MOCK_LOCATION_RECENT -> R.string.passport_refused_mock
    Refusal.NO_HISTORY -> R.string.passport_refused_history
    Refusal.PENDING_ENTRIES -> R.string.passport_refused_pending
}

private fun intentLabel(intent: Intent) = when (intent) {
    Intent.EARNINGS_TODAY -> R.string.voice_intent_today
    Intent.EARNINGS_WEEK -> R.string.voice_intent_week
    Intent.EARNINGS_MONTH -> R.string.voice_intent_month
    Intent.HOURS_WEEK -> R.string.voice_intent_hours
    Intent.PASSPORT_STATUS -> R.string.voice_intent_passport
}
