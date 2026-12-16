package saakshi.rider

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import saakshi.rider.onboarding.Onboarding
import saakshi.rider.settings.Language
import saakshi.rider.ui.Root
import saakshi.rider.ui.SaakshiTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Language.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SaakshiTheme {
                var onboarded by remember { mutableStateOf(graph.prefs.onboarded) }
                if (onboarded) {
                    Root(graph)
                } else {
                    Onboarding(graph) {
                        graph.prefs.onboarded = true
                        onboarded = true
                    }
                }
            }
        }
    }
}
