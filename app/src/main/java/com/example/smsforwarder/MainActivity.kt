package com.example.smsforwarder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.smsforwarder.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs
    private val perms = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)

        b.target.setText(prefs.target)
        b.filter.setText(prefs.filter)
        b.enabled.isChecked = prefs.enabled

        b.save.setOnClickListener { save() }

        b.enabled.setOnCheckedChangeListener { _, checked ->
            if (checked && !hasPerms()) {
                b.enabled.isChecked = false
                requestPerms()
                return@setOnCheckedChangeListener
            }
            if (checked && b.target.text.isNullOrBlank()) {
                b.enabled.isChecked = false
                toast("전달받을 번호를 먼저 입력하세요")
                return@setOnCheckedChangeListener
            }
            save()
        }

        b.test.setOnClickListener {
            if (!hasPerms()) { requestPerms(); return@setOnClickListener }
            save()
            try {
                sendSms(this, prefs.target, "[문자 자동전달] 테스트 메시지입니다.")
                toast("테스트 문자를 보냈습니다")
            } catch (e: Exception) {
                toast("전송 실패: ${e.message}")
            }
        }

        b.battery.setOnClickListener { requestIgnoreBattery() }

        if (!hasPerms()) requestPerms()
    }

    override fun onResume() {
        super.onResume()
        b.log.text = prefs.log.ifEmpty { "아직 전달 기록이 없습니다." }
    }

    private fun save() {
        prefs.target = b.target.text.toString().trim()
        prefs.filter = b.filter.text.toString().trim()
        prefs.enabled = b.enabled.isChecked
        toast(if (prefs.enabled) "저장됨 · 자동전달 켜짐" else "저장됨 · 자동전달 꺼짐")
    }

    private fun hasPerms() = perms.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestPerms() = ActivityCompat.requestPermissions(this, perms, 1)

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        if (!hasPerms()) toast("문자 수신/발송 권한이 있어야 동작합니다")
    }

    /** 일부 제조사(삼성 등)에서 앱이 잠들지 않도록 배터리 최적화 예외 요청 */
    private fun requestIgnoreBattery() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            toast("이미 배터리 최적화에서 제외되어 있습니다")
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData(Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
