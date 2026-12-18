package saakshi.rider

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import saakshi.rider.lender.readShared
import saakshi.rider.onboarding.Onboarding
import saakshi.rider.role.Perm
import saakshi.rider.role.Role
import saakshi.rider.settings.Language
import saakshi.rider.ui.Root
import saakshi.rider.ui.SaakshiTheme

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<Intent?>(null)
    private var shared by mutableStateOf<String?>(null)
    private var role by mutableStateOf<Role?>(null)
    private var ready by mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Language.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) incoming = intent
        addOnNewIntentListener { incoming = it }
        // Installs set up before roles existed were riders.
        role = if (graph.prefs.onboarded) graph.prefs.role ?: Role.RIDER else null
        ready = graph.prefs.riderReady
        setContent {
            SaakshiTheme {
                LaunchedEffect(incoming) {
                    val i = incoming ?: return@LaunchedEffect
                    readShared(applicationContext, i)?.let { shared = it }
                    // Cleared after the read: changing the key earlier cancels this effect mid-read.
                    incoming = null
                }
                val r = role
                when {
                    r == null -> Onboarding(graph) {
                        choose(it)
                        graph.prefs.onboarded = true
                        if (it.can(Perm.RIDE)) graph.prefs.riderReady = true
                    }
                    r.can(Perm.RIDE) && !ready -> Onboarding(graph, fixed = r) {
                        graph.prefs.riderReady = true
                        ready = true
                    }
                    else -> Root(graph, r, ::choose, shared) { shared = null }
                }
            }
        }
    }

    private fun choose(next: Role) {
        graph.prefs.role = next
        role = next
        ready = graph.prefs.riderReady
    }
}
