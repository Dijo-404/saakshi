package saakshi.rider

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import saakshi.rider.backup.Vault
import saakshi.rider.data.Db
import saakshi.rider.data.DbKey
import saakshi.rider.data.Store
import saakshi.rider.earnings.Gemma
import saakshi.rider.earnings.Llm
import saakshi.rider.passport.Issuer
import saakshi.rider.passport.KeySigner
import saakshi.rider.replay.Replay
import saakshi.rider.shift.Classifiers
import saakshi.rider.telemetry.Telemetry
import saakshi.shared.shift.Classifier

class Graph(val app: Context) {
    val prefs = Prefs(app)
    val store: Store by lazy { Store(Db.open(app, DbKey.get(app))) }
    val llm: Llm by lazy { Gemma(app) }
    val signer: KeySigner by lazy { KeySigner(app, prefs) }
    val issuer: Issuer by lazy { Issuer(this) }
    init { Telemetry.attach(app) }
    private val loaded = HashMap<Boolean, Classifier>()
    val classifier: Classifier
        @Synchronized get() = Telemetry.forceCpu.value.let { cpu -> loaded.getOrPut(cpu) { Classifiers.load(app, cpu) } }
    val replay: Replay by lazy { Replay(this) }
    val vault: Vault by lazy { Vault(this) }

    /** Held by Delete my data and by backup save and restore, so a wipe never lands inside either. */
    val records = Mutex()
}
