package com.tomforge.tomlink

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor

internal object TomLifeSync {
    private const val PACKAGE = "com.tomforge.lift"
    private const val AUTHORITY = "com.tomforge.lift.tomlink"
    private const val SIGNER = "a7cea6983632c2bacde877c728c6cc3ee0d1bfc7afc78b131dfb5a6c2f99b2a0"

    fun send(activity: Activity, worker: Executor, button: Button, day: LocalDate) {
        val label = button.text
        button.isEnabled = false
        button.text = "同步中…"
        StepService.flushPending?.invoke()
        val context = activity.applicationContext
        val zone = ZoneId.systemDefault()
        worker.execute {
            val result = runCatching {
                verifyTomLife(context)
                val count = StepStore(context).use { store ->
                    store.stepsByDay(day, day.plusDays(1), zone).getValue(day)
                }
                check(count in 0..999_999) { "此日步數超過 TomLife 的可同步範圍。" }
                val payload = Bundle().apply { putInt("steps", count.toInt()) }
                val reply = context.contentResolver.call(Uri.parse("content://$AUTHORITY"), "updateDayV1", day.toString(), payload)
                check(reply?.getBoolean("saved") == true) { "TomLife 未完成同步，請再試一次。" }
                count
            }
            activity.runOnUiThread {
                if (activity.isDestroyed) return@runOnUiThread
                button.text = label
                button.isEnabled = true
                val message = result.fold(
                    onSuccess = { "已同步 $day 的 $it 步到 TomLife" },
                    onFailure = { if (it is IllegalStateException) it.message else "無法同步到 TomLife，請確認兩個 App 都已更新。" },
                )
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyTomLife(context: Context) {
        val packages = context.packageManager
        val provider = packages.resolveContentProvider(AUTHORITY, 0)
        check(provider?.packageName == PACKAGE) { "請先安裝或更新 TomLife。" }
        val signatures = packages.getPackageInfo(PACKAGE, PackageManager.GET_SIGNATURES).signatures
        val signature = signatures?.singleOrNull()
        val fingerprint = signature?.let {
            MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { byte -> "%02x".format(byte) }
        }
        check(fingerprint == SIGNER) { "無法驗證 TomLife 的發行簽章。" }
    }
}
