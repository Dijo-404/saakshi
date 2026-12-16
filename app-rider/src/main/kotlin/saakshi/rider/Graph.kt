package saakshi.rider

import android.content.Context
import saakshi.rider.data.Db
import saakshi.rider.data.DbKey
import saakshi.rider.data.Store
import saakshi.rider.earnings.Llm
import saakshi.rider.earnings.Gemma
import saakshi.rider.passport.Issuer
import saakshi.rider.passport.KeySigner
import saakshi.rider.replay.Replay
import saakshi.rider.shift.Classifiers
import saakshi.shared.shift.Classifier

class Graph(val app: Context) {
    val prefs = Prefs(app)
    val store: Store by lazy { Store(Db.open(app, DbKey.get(app))) }
    val llm: Llm by lazy { Gemma(app) }
    val signer: KeySigner by lazy { KeySigner(app, prefs) }
    val issuer: Issuer by lazy { Issuer(this) }
    val classifier: Classifier by lazy { Classifiers.load(app) }
    val replay: Replay by lazy { Replay(this) }
}
