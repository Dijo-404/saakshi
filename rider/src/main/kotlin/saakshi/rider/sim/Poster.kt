package saakshi.rider.sim

import saakshi.rider.R
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

// Marks a notification as posted by the in-app Payout Sim; the listener counts only these from its own package.
const val SIM_EXTRA = "saakshi.sim"

data class Sample(val id: String, val pkg: String, val title: String, val text: String)

private val platforms = mapOf(
    "com.quickbite.partner" to "QuickBite Partner",
    "com.zipkart.rider" to "ZipKart Rider",
    "com.ridenow.driver" to "RideNow Driver",
)

fun platform(pkg: String) = platforms[pkg] ?: pkg

fun parseSamples(json: String): List<Sample> =
    Json.parseToJsonElement(json).jsonObject.getValue("samples").jsonArray.map { element ->
        val o = element.jsonObject
        fun field(key: String) = o.getValue(key).jsonPrimitive.content
        Sample(field("id"), field("pkg"), field("title"), field("text"))
    }

class Poster(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    val samples: List<Sample> = parseSamples(context.assets.open("notifications.json").bufferedReader().use { it.readText() })

    init {
        manager.createNotificationChannels(
            samples.map { it.pkg }.distinct().map {
                NotificationChannel(it, platform(it), NotificationManager.IMPORTANCE_DEFAULT)
            },
        )
    }

    fun allowed() = manager.areNotificationsEnabled()

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun send(sample: Sample) {
        val notification = NotificationCompat.Builder(context, sample.pkg)
            .setSmallIcon(R.drawable.ic_payout)
            .setSubText(platform(sample.pkg))
            .setContentTitle(sample.title)
            .setContentText(sample.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(sample.text))
            .setAutoCancel(true)
            .addExtras(Bundle().apply { putBoolean(SIM_EXTRA, true) })
            .build()
        manager.notify(sample.id.hashCode(), notification)
    }
}
