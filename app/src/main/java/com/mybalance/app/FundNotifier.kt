package com.mybalance.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Avvisa quando un pagamento periodico porta un fondo limitato sotto zero. */
object FundNotifier {
    private const val CHANNEL = "fund_empty"

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<FundWatchWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("fund_watch", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun check(ctx: Context) {
        val store = Store(ctx)
        val funds = store.loadFunds().filter { it.limited }
        if (funds.isEmpty()) return
        val txs = store.loadTxs()
        val prefs = ctx.getSharedPreferences("mybalance_notif", Context.MODE_PRIVATE)
        val today = LocalDate.now()
        val since = prefs.getLong("since", -1L).let {
            if (it < 0L) { prefs.edit().putLong("since", today.toEpochDay()).apply(); today.toEpochDay() } else it
        }
        val done = prefs.getStringSet("done", emptySet())!!.toMutableSet()
        var changed = false
        val isIt = Locale.getDefault().language == "it"
        for (back in 2L downTo 0L) {
            val d = today.minusDays(back)
            if (d.toEpochDay() < since) continue
            for (t in txs) {
                if (t.type != TxType.EXPENSE || t.period == Period.ONCE) continue
                if (t.skipped.contains(d.toEpochDay()) || inPause(t, d.toEpochDay())) continue
                if (pendingToday(t, d)) continue
                if (rawOccurrences(t, d) - rawOccurrences(t, d.minusDays(1)) != 1L) continue
                for (f in funds) {
                    if (txShareCents(t, f.id) <= 0L) continue
                    val key = t.id.toString() + "_" + f.id + "_" + d.toEpochDay()
                    if (key in done) continue
                    if (fundBalanceCents(f, txs, d) < 0L) {
                        done.add(key)
                        changed = true
                        val title = if (isIt) "Fondo esaurito" else "Fund empty"
                        val body = if (isIt) "Il fondo \"${f.name}\" ha finito i soldi per la transazione \"${t.name}\"."
                        else "The fund \"${f.name}\" ran out of money for the transaction \"${t.name}\"."
                        show(ctx, key.hashCode(), title, body)
                    }
                }
            }
        }
        if (changed) prefs.edit().putStringSet("done", done.toList().takeLast(200).toSet()).apply()
    }

    private fun show(ctx: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, if (Locale.getDefault().language == "it") "Fondi esauriti" else "Empty funds", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }
}

class FundWatchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        try { FundNotifier.check(applicationContext) } catch (_: Exception) {}
        return Result.success()
    }
}
