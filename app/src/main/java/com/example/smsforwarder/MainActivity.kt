package com.example.smsforwarder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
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

        b.filter.setText(prefs.filter)
        b.enabled.isChecked = prefs.enabled
        renderTargets()

        b.add.setOnClickListener { addTarget() }
        b.newTarget.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { addTarget(); true } else false
        }

        b.save.setOnClickListener { save() }

        b.enabled.setOnCheckedChangeListener { _, checked ->
            if (checked && !hasPerms()) {
                b.enabled.isChecked = false
                requestPerms()
                return@setOnCheckedChangeListener
            }
            if (checked && prefs.targets.isEmpty()) {
                b.enabled.isChecked = false
                toast("전달받을 번호를 먼저 추가하세요")
                return@setOnCheckedChangeListener
            }
            save()
        }

        b.test.setOnClickListener {
            if (!hasPerms()) { requestPerms(); return@setOnClickListener }
            val targets = prefs.targets
            if (targets.isEmpty()) { toast("전달받을 번호를 먼저 추가하세요"); return@setOnClickListener }
            save()
            var ok = 0
            for (t in targets) {
                try {
                    sendSms(this, t, "[문자 자동전달] 테스트 메시지입니다.")
                    ok++
                } catch (e: Exception) {
                    toast("$t 전송 실패: ${e.message}")
                }
            }
            toast("테스트 문자를 ${ok}개 번호로 보냈습니다")
        }

        b.battery.setOnClickListener { requestIgnoreBattery() }

        b.notifAccess.setOnClickListener {
            try {
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
            toast("목록에서 '문자 자동전달'을 켜주세요")
        }

        b.notifAllApps.isChecked = prefs.notifAllApps
        b.notifAllApps.setOnCheckedChangeListener { _, c -> prefs.notifAllApps = c }

        b.notifEnabled.setOnCheckedChangeListener { _, checked ->
            if (checked && !hasPerms()) {
                b.notifEnabled.isChecked = false
                requestPerms(); return@setOnCheckedChangeListener
            }
            if (checked && !hasNotifAccess()) {
                b.notifEnabled.isChecked = false
                AlertDialog.Builder(this)
                    .setTitle("알림 접근 권한 필요")
                    .setMessage("알림을 읽어 전달하려면 '알림 접근' 권한을 켜야 합니다. 다음 화면 목록에서 '문자 자동전달'을 켜주세요.")
                    .setPositiveButton("설정 열기") { _, _ -> b.notifAccess.performClick() }
                    .setNegativeButton("취소", null)
                    .show()
                return@setOnCheckedChangeListener
            }
            prefs.notifEnabled = checked
            toast(if (checked) "알림 전달 켜짐" else "알림 전달 꺼짐")
        }

        if (!hasPerms()) requestPerms()
    }

    override fun onResume() {
        super.onResume()
        b.log.text = prefs.log.ifEmpty { "아직 전달 기록이 없습니다." }
        // 설정에서 알림 접근을 끄고 돌아온 경우 스위치 상태 맞추기
        val notifOn = prefs.notifEnabled && hasNotifAccess()
        if (prefs.notifEnabled && !hasNotifAccess()) prefs.notifEnabled = false
        b.notifEnabled.isChecked = notifOn
    }

    private fun addTarget() {
        val n = b.newTarget.text.toString().trim()
        if (normalizeNumber(n).length < 3 || n.none { it.isDigit() }) {
            toast("올바른 번호를 입력하세요")
            return
        }
        val list = prefs.targets
        if (list.any { normalizeNumber(it) == normalizeNumber(n) }) {
            toast("이미 등록된 번호입니다")
            return
        }
        prefs.targets = list + n
        b.newTarget.setText("")
        renderTargets()
        toast("$n 추가됨")
    }

    private fun removeTarget(n: String) {
        AlertDialog.Builder(this)
            .setMessage("$n 번호를 목록에서 삭제할까요?")
            .setPositiveButton("삭제") { _, _ ->
                prefs.targets = prefs.targets - n
                if (prefs.targets.isEmpty() && prefs.enabled) {
                    b.enabled.isChecked = false
                    prefs.enabled = false
                }
                renderTargets()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun renderTargets() {
        b.targetList.removeAllViews()
        val targets = prefs.targets
        b.emptyTargets.visibility = if (targets.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        for (n in targets) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val label = TextView(this).apply {
                text = "📱 $n"
                textSize = 17f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val del = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
                text = "삭제"
                setOnClickListener { removeTarget(n) }
            }
            row.addView(label)
            row.addView(del)
            b.targetList.addView(row)
        }
    }

    private fun save() {
        prefs.filter = b.filter.text.toString().trim()
        prefs.enabled = b.enabled.isChecked
        toast(if (prefs.enabled) "저장됨 · 자동전달 켜짐 (${prefs.targets.size}개 번호)" else "저장됨 · 자동전달 꺼짐")
    }

    private fun hasPerms() = perms.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestPerms() = ActivityCompat.requestPermissions(this, perms, 1)

    private fun hasNotifAccess(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.split(":").any { it.contains(packageName) }
    }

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
