package com.example.smsforwarder

import android.content.Context

/** 설정 저장소 */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** 전달받을 번호 목록 (쉼표로 구분해 저장) */
    var targets: List<String>
        get() = (sp.getString("target", "") ?: "")
            .split(",").map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = sp.edit().putString("target", v.joinToString(",")).apply()

    /** 알림을 읽어 전달 (RCS/카카오톡 등) */
    var notifEnabled: Boolean
        get() = sp.getBoolean("notifEnabled", false)
        set(v) = sp.edit().putBoolean("notifEnabled", v).apply()

    /** 문자앱 외 모든 앱 알림도 전달 */
    var notifAllApps: Boolean
        get() = sp.getBoolean("notifAllApps", false)
        set(v) = sp.edit().putBoolean("notifAllApps", v).apply()

    /** 비어 있으면 모든 문자 전달, 값이 있으면 발신번호나 내용에 포함된 문자만 전달 (쉼표로 여러 개) */
    var filter: String
        get() = sp.getString("filter", "") ?: ""
        set(v) = sp.edit().putString("filter", v).apply()

    /** 최근 전달 기록 (간단 로그) */
    var log: String
        get() = sp.getString("log", "") ?: ""
        set(v) = sp.edit().putString("log", v).apply()

    fun addLog(line: String) {
        log = (line + "\n" + log).lineSequence().take(30).joinToString("\n")
    }

    /** 같은 내용이 짧은 시간 안에 또 오면 true (SMS와 알림 중복 전달 방지) */
    fun isDuplicate(body: String): Boolean {
        val now = System.currentTimeMillis()
        val sig = body.take(60).hashCode()
        val kept = (sp.getString("dedup", "") ?: "").split(";").mapNotNull {
            val a = it.split(","); if (a.size == 2) {
                val t = a[1].toLongOrNull(); if (t != null) a[0] to t else null
            } else null
        }.filter { now - it.second < 20_000 }
        val dup = kept.any { it.first == sig.toString() }
        val next = (kept + (sig.toString() to now)).takeLast(30)
        sp.edit().putString("dedup", next.joinToString(";") { "${it.first},${it.second}" }).apply()
        return dup
    }
}
