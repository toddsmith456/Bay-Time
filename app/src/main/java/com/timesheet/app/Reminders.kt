package com.timesheet.app

import android.app.*
import android.content.*
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Auction(val id: String, val url: String, val title: String, val end: Long, val lead: Int) {
    val alarmTime: Long get() = end - lead * 60_000L
    fun json() = JSONObject().put("id", id).put("url", url).put("title", title).put("end", end).put("lead", lead)
    companion object {
        fun from(j: JSONObject) = Auction(j.getString("id"), j.getString("url"), j.getString("title"), j.getLong("end"), j.getInt("lead"))
        fun new(url: String, title: String, end: Long, lead: Int) = Auction(UUID.randomUUID().toString(), url, title, end, lead)
    }
}
object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("auctions", Context.MODE_PRIVATE)
    fun all(c: Context): List<Auction> = try {
        val a = JSONArray(prefs(c).getString("items", "[]")); (0 until a.length()).map { Auction.from(a.getJSONObject(it)) }
    } catch (_: Exception) { emptyList() }
    fun save(c: Context, items: List<Auction>) { prefs(c).edit().putString("items", JSONArray().apply { items.forEach { put(it.json()) } }.toString()).commit() }
}
object Reminders {
    private fun pending(c: Context, id: String): PendingIntent {
        val intent = Intent(c, ReminderReceiver::class.java).setData(Uri.parse("baytime://reminder/$id")).putExtra("id", id)
        return PendingIntent.getBroadcast(c, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    fun canExact(c: Context): Boolean = Build.VERSION.SDK_INT < 31 || (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    fun schedule(c: Context, item: Auction): Boolean {
        if (item.alarmTime <= System.currentTimeMillis() || !canExact(c)) return false
        return try {
            val manager = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.alarmTime, pending(c, item.id)); true
        } catch (_: SecurityException) { false }
    }
    fun cancel(c: Context, item: Auction) { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(c, item.id)); (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(item.id.hashCode()) }
    fun channel(c: Context) {
        val channel = NotificationChannel("auction_reminders_v1", "Auction alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Alerts before your watched auctions end"
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            enableVibration(true)
        }
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }
}
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val item = Store.all(c).find { it.id == intent.getStringExtra("id") } ?: return
        if (item.end <= System.currentTimeMillis()) return
        Reminders.channel(c)
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setData(Uri.parse("baytime://auction/${item.id}")).putExtra("open_id", item.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(c, "auction_reminders_v1")
            .setSmallIcon(R.drawable.ic_stat_alarm).setContentTitle("Auction ending soon")
            .setContentText(item.title).setStyle(NotificationCompat.BigTextStyle().bigText("${item.title} · Ends ${formatTime(item.end)}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(open).setAutoCancel(true).build()
        try { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(item.id.hashCode(), notification) } catch (_: SecurityException) { }
    }
}
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")) Store.all(c).forEach { Reminders.schedule(c, it) }
    }
}
fun formatTime(time: Long): String = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(time))
