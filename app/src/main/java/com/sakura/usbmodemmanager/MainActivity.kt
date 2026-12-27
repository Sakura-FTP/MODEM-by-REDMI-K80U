package com.sakura.usbmodemmanager

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 只读诊断版：这里的命令只读取状态，不写属性、ConfigFS、sysfs，不加载模块。
class MainActivity : Activity() {
    private lateinit var reportView: TextView
    private lateinit var statusView: TextView
    private lateinit var refreshButton: Button
    private var latestReport: String = "尚未运行诊断"

    private val checks: List<Pair<String, String>> = listOf(
        "Root 身份" to "id",
        "设备信息" to "for p in ro.product.model ro.product.device ro.board.platform ro.soc.model ro.build.version.release ro.build.fingerprint; do echo \"\$p=\$(getprop \$p)\"; done; uname -a",
        "USB 属性" to "for p in sys.usb.config sys.usb.state vendor.usb.acm_enable vendor.usb.acm_cnt vendor.usb.acm_port0 vendor.usb.acm_port1 vendor.usb.pid; do echo \"\$p=\$(getprop \$p)\"; done",
        "ConfigFS Gadget" to "cd /config/usb_gadget/g1 && { echo \"UDC=\$(cat UDC)\"; echo \"VID=\$(cat idVendor) PID=\$(cat idProduct)\"; ls -l configs/b.1; ls functions; }",
        "UDC 状态" to "for u in /sys/class/udc/*; do echo \"\$u: \$(cat \$u/state)\"; done",
        "串口节点" to "ls -l /dev/ttyGS* 2>&1",
        "占用串口的进程" to "ls -l /proc/[0-9]*/fd/* 2>/dev/null | grep '/dev/ttyGS' | while read -r line; do t=\${line##* }; p=\${line#*/proc/}; p=\${p%%/*}; echo \"\$t pid=\$p \$(tr '\\0' ' ' < /proc/\$p/cmdline)\"; done",
        "Rawbulk" to "for n in data atc ets gps pcv; do d=/sys/class/usb_rawbulk/\$n; echo \"--- \$n\"; ls \$d 2>&1; for a in enable statistics; do [ -f \$d/\$a ] && { echo \"[\$a]\"; cat \$d/\$a; }; done; done",
        "PPP / TUN 内核配置" to "gzip -dc /proc/config.gz | grep -E 'CONFIG_PPP|CONFIG_TUN'",
        "TUN 节点" to "ls -l /dev/tun /dev/net/tun 2>&1",
        "PPP 模块" to "grep -i ppp /proc/modules; find /system_dlkm/lib/modules /vendor/lib/modules /vendor_dlkm/lib/modules -type f -iname '*ppp*' 2>/dev/null",
        "原厂 USB init 规则" to "cat /vendor/etc/init/hw/init.mt6991.usb.rc"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        // targetSdk 35 默认全屏绘制，需要避开状态栏和导航栏
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(24 + bars.left, 24 + bars.top, 24 + bars.right, 24 + bars.bottom)
                insets
            }
        }
        val title = TextView(this).apply {
            text = "USB Modem Manager"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
        }
        statusView = TextView(this).apply {
            textSize = 14f
            setPadding(0, 8, 0, 16)
        }
        refreshButton = Button(this).apply {
            text = "运行 / 刷新诊断"
            setOnClickListener { runDiagnostics() }
        }
        val save = Button(this).apply {
            text = "保存报告到文件"
            setOnClickListener { saveReport() }
        }
        val share = Button(this).apply {
            text = "分享报告"
            setOnClickListener { shareReport() }
        }
        reportView = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        root.addView(title)
        root.addView(statusView)
        root.addView(refreshButton)
        root.addView(save)
        root.addView(share)
        val scroll = ScrollView(this).apply { addView(reportView) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        runDiagnostics()
    }

    private fun runRoot(command: String): Pair<Int, String> {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor() to output.trim()
        } catch (e: Exception) {
            -1 to "执行失败：${e.javaClass.simpleName}: ${e.message}"
        }
    }

    private fun runDiagnostics() {
        refreshButton.isEnabled = false
        statusView.text = "正在读取设备状态（只读）…"
        Thread {
            val (idCode, idOutput) = runRoot("id")
            val rooted = idCode == 0 && idOutput.contains("uid=0")
            val summary: String
            val body: String
            if (rooted) {
                val soc = runRoot("getprop ro.soc.model; getprop ro.board.platform").second
                val isMt6991 = soc.lowercase(Locale.US).contains("mt6991")
                summary = "Root 正常 · " + if (isMt6991) "已识别 MT6991" else "未识别到 MT6991"
                var step = 0
                body = checks.joinToString("\n\n") { (name, command) ->
                    val progress = "正在读取 ${++step}/${checks.size}：$name"
                    runOnUiThread { statusView.text = progress }
                    val (code, output) = runRoot(command)
                    val note = if (code == 0) "" else "（退出码 $code）"
                    "===== $name$note =====\n" + output.ifEmpty { "(空)" }
                }
            } else {
                summary = "没有 Root 权限"
                body = "请打开 KernelSU 管理器 → 超级用户 → 允许本应用，然后重新运行诊断。\n\n$idOutput"
            }
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val report = "USB Modem Manager diagnostic\nTime: $stamp\n" +
                "Model: ${Build.MODEL}\nDevice: ${Build.DEVICE}\n$summary\n\n$body"
            runOnUiThread {
                latestReport = report
                reportView.text = report
                statusView.text = "$summary · 只读模式"
                refreshButton.isEnabled = true
            }
        }.start()
    }

    private fun saveReport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, "usb-modem-diagnostic.txt")
        }
        startActivityForResult(intent, REQUEST_SAVE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SAVE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val message = try {
            contentResolver.openOutputStream(uri)!!.use { it.write(latestReport.toByteArray()) }
            "报告已保存"
        } catch (e: Exception) {
            "保存失败：${e.message}"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun shareReport() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "USB Modem Manager diagnostic")
            putExtra(Intent.EXTRA_TEXT, latestReport)
        }
        startActivity(Intent.createChooser(intent, "分享诊断报告"))
    }

    companion object {
        private const val REQUEST_SAVE = 1
    }
}
