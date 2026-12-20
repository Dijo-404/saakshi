package saakshi.rider

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import saakshi.rider.earnings.saveBankSms
import saakshi.rider.lender.readShared
import saakshi.rider.onboarding.Onboarding
import saakshi.rider.role.Lock
import saakshi.rider.role.Locked
import saakshi.rider.role.Perm
import saakshi.rider.role.Role
import saakshi.rider.settings.Language
import saakshi.rider.shift.Transitions
import saakshi.rider.ui.Root
import saakshi.rider.ui.SaakshiTheme
import saakshi.rider.ui.Tab
import saakshi.shared.earnings.BankSms

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<Intent?>(null)
    private var shared by mutableStateOf<String?>(null)
    private var role by mutableStateOf<Role?>(null)
    private var ready by mutableStateOf(false)
    private var locked by mutableStateOf(false)

    // Kept here, not in Root, so unlocking returns to the tab the user left.
    private var tab by mutableStateOf<Tab?>(null)
    private var stoppedAt = 0L

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Language.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) incoming = intent
        addOnNewIntentListener {
            incoming = it
            shown(it)?.let { t -> tab = t }
        }
        // Installs set up before roles existed were riders.
        role = if (graph.prefs.onboarded) graph.prefs.role ?: Role.RIDER else null
        ready = graph.prefs.riderReady
        locked = savedInstanceState?.getBoolean(LOCKED) ?: graph.prefs.appLock
        // Kept across process death, so a restored activity still runs the background check in onStart.
        stoppedAt = savedInstanceState?.getLong(STOPPED) ?: 0L
        tab = savedInstanceState?.getString(TAB)?.let(::tabNamed) ?: shown(intent)
        // A force stop or a Play services data reset drops the transition updates; opening the app restores them.
        if (savedInstanceState == null && graph.prefs.suggestShift) Transitions.sync(this)
        setContent {
            SaakshiTheme {
                LaunchedEffect(incoming) {
                    val i = incoming ?: return@LaunchedEffect
                    readShared(applicationContext, i)?.let { text ->
                        // A bank credit SMS shared to a rider is recorded (parsed fields only); anything else, such as
                        // a passport QR text (SAAKSHI1.) or file, goes on to the lender flow as before.
                        if (role?.can(Perm.RIDE) == true && BankSms.parse(text, System.currentTimeMillis()) != null) {
                            val result = withContext(Dispatchers.IO) { saveBankSms(graph, text) }
                            Toast.makeText(applicationContext, result, Toast.LENGTH_SHORT).show()
                            tab = Tab.EARNINGS
                        } else {
                            shared = text
                        }
                    }
                    // Cleared after the read: changing the key earlier cancels this effect mid-read.
                    incoming = null
                }
                val r = role
                when {
                    locked -> Locked { locked = false }
                    r == null -> Onboarding(graph) {
                        choose(it)
                        graph.prefs.onboarded = true
                        if (it.can(Perm.RIDE)) {
                            graph.prefs.riderReady = true
                            ready = true
                        }
                    }
                    r.can(Perm.RIDE) && !ready -> Onboarding(graph, fixed = r) {
                        graph.prefs.riderReady = true
                        ready = true
                    }
                    else -> Root(graph, r, ::choose, shared, { shared = null }, tab) { tab = it }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // A short grace period, so the share sheet or a settings screen does not lock the app behind the user.
        if (graph.prefs.appLock && stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt > GRACE_MS) locked = true
        stoppedAt = 0L
        if (locked && !Lock.secure(this)) {
            graph.prefs.appLock = false
            locked = false
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(LOCKED, locked)
        outState.putLong(STOPPED, stoppedAt)
        tab?.let { outState.putString(TAB, it.name) }
    }

    private fun choose(next: Role) {
        graph.prefs.role = next
        role = next
        // A new role opens on its own first tab.
        tab = null
        ready = graph.prefs.riderReady
        Transitions.sync(this)
    }

    private fun tabNamed(name: String) = Tab.entries.firstOrNull { it.name == name }

    // The Quick Settings tile opens the Shift tab when it can't start the shift itself (D52).
    private fun shown(intent: Intent?) = intent?.getStringExtra(SHOW_TAB)?.let(::tabNamed)

    companion object {
        const val SHOW_TAB = "saakshi.tab"
        private const val LOCKED = "locked"
        private const val STOPPED = "stoppedAt"
        private const val TAB = "tab"
        private const val GRACE_MS = 30_000L
    }
}
