package com.example.smsforwarder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val prefs = Prefs(context)

        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return

        // 긴 문자는 여러 조각으로 오므로 발신번호별로 합친다
        val grouped = parts.groupBy { it.displayOriginatingAddress ?: "알수없음" }

        // 진단용: 문자가 들어온 사실을 먼저 기록 (앱이 깨어났는지 확인용)
        val now = SimpleDateFormat("MM/dd HH:mm:ss", Locale.KOREA).format(Date())
        prefs.addLog("📩 $now 수신: ${grouped.keys.joinToString()} (전달 ${if (prefs.enabled) "켜짐" else "꺼짐"}, 번호 ${prefs.targets.size}개)")

        val targets = prefs.targets
        if (!prefs.enabled || targets.isEmpty()) {
            prefs.addLog("⏸ 전달 안 함 (스위치 꺼짐 또는 번호 없음)")
            return
        }
        val targetSet = targets.map { normalizeNumber(it) }.toSet()

        for ((sender, msgs) in grouped) {
            val body = msgs.joinToString("") { it.displayMessageBody ?: "" }

            // 전달 대상 번호 중 하나에서 온 문자는 다시 전달하지 않음 (무한루프 방지)
            if (normalizeNumber(sender) in targetSet) {
                prefs.addLog("↩ $sender 는 전달대상 번호 → 건너뜀")
                continue
            }
            if (!matchesFilter(prefs.filter, sender, body)) {
                prefs.addLog("🔍 $sender 필터에 안 맞음 → 건너뜀")
                continue
            }
            if (prefs.isDuplicate(body)) continue   // 알림 전달과 중복 방지

            val time = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA)
                .format(Date(msgs.first().timestampMillis))
            val text = "[전달] $sender ($time)\n$body"

            for (target in targets) {
                try {
                    sendSms(context, target, text)
                    prefs.addLog("✅ $time $sender → $target")
                } catch (e: Exception) {
                    Log.e("SmsForwarder", "전송 실패: $target", e)
                    prefs.addLog("❌ $time $sender → $target 실패: ${e.message}")
                }
            }
        }
    }

    private fun matchesFilter(filter: String, sender: String, body: String): Boolean {
        val keys = filter.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (keys.isEmpty()) return true
        val s = normalizeNumber(sender)
        return keys.any { k -> s.contains(normalizeNumber(k)) || body.contains(k) }
    }
}

/** +82 10-1234-5678 → 01012345678 */
fun normalizeNumber(n: String): String {
    var d = n.filter { it.isDigit() }
    if (d.startsWith("82")) d = "0" + d.removePrefix("82")
    return d.ifEmpty { n }
}

/** 문자 발송 (긴 문자는 자동 분할) */
fun sendSms(context: Context, to: String, text: String) {
    val sms: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(SmsManager::class.java)
    } else {
        @Suppress("DEPRECATION")
        SmsManager.getDefault()
    }
    val chunks = sms.divideMessage(text)
    if (chunks.size > 1) {
        sms.sendMultipartTextMessage(to, null, chunks, null, null)
    } else {
        sms.sendTextMessage(to, null, text, null, null)
    }
}
