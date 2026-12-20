package saakshi.rider.earnings

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import saakshi.rider.BuildConfig
import saakshi.rider.data.PayoutRow
import saakshi.rider.graph
import saakshi.rider.sim.SIM_EXTRA
import saakshi.shared.earnings.RegexParser
import saakshi.shared.earnings.merge
import saakshi.shared.earnings.needsLlm
import saakshi.shared.model.SIM_PACKAGE

class PayoutListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        val pkg = when {
            sbn.packageName != packageName -> sbn.packageName
            BuildConfig.TOOLS && extras.getBoolean(SIM_EXTRA) -> SIM_PACKAGE
            else -> return
        }
        if (pkg !in graph.prefs.sources) return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        val time = sbn.postTime
        val key = sbn.key
        val shown = sbn.notification.`when`
        scope.launch {
            val regex = RegexParser.parse(title, text)
            val llm = if (needsLlm(regex)) graph.llm.parse(title, text) else null
            val parsed = merge(title, text, regex, llm)
            val kind = parsed.kind
            if (!parsed.confident || kind == null) return@launch
            graph.store.addPayout(
                PayoutRow(
                    time = time,
                    amountPaise = parsed.amountPaise,
                    kind = kind.name,
                    sourcePkg = pkg,
                    demo = pkg == SIM_PACKAGE,
                    dedupe = dedupe(pkg, key, shown, title, text),
                ),
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
