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
}
