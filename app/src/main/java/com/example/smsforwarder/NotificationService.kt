package com.example.smsforwarder

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 메시지 앱(및 선택 시 모든 앱)의 알림을 읽어 전달 → RCS·카카오톡 등도 전달 가능 */
class NotificationService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val prefs = Prefs(applicationContext)
        if (!prefs.notifEnabled) return
        if (prefs.targets.isEmpty()) return

        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return                       // 자기 알림 무시
        if (!prefs.notifAllApps && pkg !in MESSAGING_PACKAGES) return

        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return   // 진행중 알림 무시
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return   // 그룹 요약 무시

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (body.isEmpty() && title.isEmpty()) return
        if (body.startsWith("[전달] ")) return               // 우리가 보낸 전달 문자 무시

        if (!matchesFilterText(prefs.filter, title, body)) return
        if (prefs.isDuplicate(body.ifEmpty { title })) return // SMS와 중복 전달 방지

        val time = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA).format(Date())
        val app = appLabel(pkg)
        val sender = if (title.isNotEmpty()) title else app
        val text = "[전달] $sender · $app ($time)\n$body"

        prefs.addLog("📨 $time $app/$sender")
        for (t in prefs.targets) {
            try {
                sendSms(applicationContext, t, text)
                prefs.addLog("✅ → $t")
            } catch (e: Exception) {
                prefs.addLog("❌ → $t 실패: ${e.message}")
            }
        }
    }

    private fun matchesFilterText(filter: String, title: String, body: String): Boolean {
        val keys = filter.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (keys.isEmpty()) return true
        return keys.any { k -> title.contains(k) || body.contains(k) }
    }

    private fun appLabel(pkg: String): String {
        FRIENDLY[pkg]?.let { return it }
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { pkg }
    }

    companion object {
        val MESSAGING_PACKAGES = setOf(
            "com.google.android.apps.messaging",   // 구글 메시지
            "com.samsung.android.messaging",       // 삼성 메시지
            "com.android.mms",                     // 기본 메시지(구형)
            "com.android.messaging"
        )
        val FRIENDLY = mapOf(
            "com.google.android.apps.messaging" to "메시지",
            "com.samsung.android.messaging" to "메시지",
            "com.kakao.talk" to "카카오톡"
        )
    }
}
