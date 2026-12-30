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

// 诊断命令全部只读。唯一会改 USB 状态的是“ACM 测试”：走原厂 init 的 acm_gs0 开关，超时自动恢复。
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
        listOf(
            "开始 ACM 测试（3 分钟后自动恢复）" to "start",
            "立即恢复原 USB 模式" to "restore",
            "查看 ACM 测试记录" to "log"
        ).forEach { (label, action) ->
            root.addView(Button(this).apply {
                text = label
                setOnClickListener { acmTest(action) }
            })
        }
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
                statusView.text = "$summary · 诊断完成"
                refreshButton.isEnabled = true
            }
        }.start()
    }

    private fun acmTest(action: String) {
        statusView.text = "正在执行…"
        Thread {
            val command = if (action == "log") {
                "cat /data/local/tmp/umm_acm.log"
            } else {
                "cat > /data/local/tmp/umm_acm.sh <<'UMM_END'\n" + ACM_SCRIPT +
                    "\nUMM_END\nsh /data/local/tmp/umm_acm.sh " + action
            }
            val output = runRoot(command).second
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            runOnUiThread {
                latestReport = "USB Modem Manager ACM test\nTime: $stamp\n\n$output"
                reportView.text = latestReport
                statusView.text = if (action == "start") "约 10 秒后点“查看 ACM 测试记录”" else "完成"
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
        private val ACM_SCRIPT = """
D=/data/local/tmp
G=/config/usb_gadget/g1
snap() {
  echo "--- ${'$'}1 ${'$'}(date '+%H:%M:%S')"
  for p in sys.usb.config sys.usb.state vendor.usb.acm_enable vendor.usb.acm_cnt vendor.usb.acm_port0; do echo "${'$'}p=${'$'}(getprop ${'$'}p)"; done
  echo "UDC=${'$'}(cat ${'$'}G/UDC) PID=${'$'}(cat ${'$'}G/idProduct) cfg=${'$'}(cat ${'$'}G/configs/b.1/strings/0x409/configuration)"
  ls -l ${'$'}G/configs/b.1 | grep -e '->' | sed 's/.* \(f[0-9]\) -> .*\//\1 -> /'
  for u in /sys/class/udc/*; do echo "udc_state=${'$'}(cat ${'$'}u/state)"; done
}
restore() {
  [ -f ${'$'}D/umm_acm.orig ] || { echo "没有需要恢复的测试"; return; }
  O=${'$'}(cat ${'$'}D/umm_acm.orig)
  setprop vendor.usb.acm_cnt 0
  setprop vendor.usb.acm_enable 0
  setprop vendor.usb.acm_port0 ""
  setprop vendor.usb.acm_idx ""
  setprop sys.usb.config none
  sleep 2
  setprop sys.usb.config "${'$'}O"
  sleep 5
  snap "恢复后"
  if [ "${'$'}(getprop sys.usb.state)" = "${'$'}O" ]; then echo "结果：已恢复为 ${'$'}O"; rm -f ${'$'}D/umm_acm.orig ${'$'}D/umm_acm.pid
  else echo "结果：未确认恢复，请再点一次立即恢复，仍不行就重启手机"; fi
}
case "${'$'}1" in
start)
  C=${'$'}(getprop sys.usb.config)
  if [ "${'$'}(getprop vendor.usb.acm_enable)" = "1" ]; then echo "ACM 已经开启，请先点立即恢复或重启手机"; exit 1; fi
  case "${'$'}C" in
    mtp|mtp,adb|adb) ;;
    *) echo "当前 USB 模式是 '${'$'}C'，请先切到文件传输模式再测试"; exit 1 ;;
  esac
  echo "${'$'}C" > ${'$'}D/umm_acm.orig
  setsid sh ${'$'}D/umm_acm.sh run </dev/null >${'$'}D/umm_acm.log 2>&1 &
  echo "测试已启动" ;;
run)
  echo ${'$'}${'$'} > ${'$'}D/umm_acm.pid
  snap "切换前"
  setprop sys.usb.config acm_gs0
  sleep 6
  snap "切换后"
  if ls -l ${'$'}G/configs/b.1 | grep -q 'acm.gs0'; then echo "结果：acm.gs0 已挂载"; else echo "结果：acm.gs0 没有挂载"; fi
  sleep 180
  restore ;;
restore)
  P=${'$'}(cat ${'$'}D/umm_acm.pid 2>/dev/null)
  if [ -n "${'$'}P" ] && grep -q umm_acm /proc/${'$'}P/cmdline 2>/dev/null; then kill ${'$'}P; fi
  restore >>${'$'}D/umm_acm.log 2>&1
  cat ${'$'}D/umm_acm.log ;;
esac
"""
    }
}
