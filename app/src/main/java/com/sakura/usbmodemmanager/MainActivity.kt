package com.sakura.usbmodemmanager

import android.app.Activity
import android.os.Bundle
import android.os.Build
import android.content.Intent
import android.graphics.Typeface
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var reportView: TextView
    private lateinit var statusView: TextView
    private var latestReport: String = "尚未运行诊断"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 20)
        }
        val title = TextView(this).apply {
            text = "USB Modem Manager"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
        }
        statusView = TextView(this).apply {
            text = "Redmi K80 Ultra · 只读诊断模式"
            textSize = 14f
            setPadding(0, 8, 0, 16)
        }
        val refresh = Button(this).apply {
            text = "运行 / 刷新诊断"
            setOnClickListener { runDiagnostics() }
        }
        val export = Button(this).apply {
            text = "导出诊断报告"
            setOnClickListener { shareReport() }
        }
        val warning = TextView(this).apply {
            text = "安全提示：本版本不会更改 USB 配置、系统属性或 Rawbulk，也不会加载模块或拨号。"
            textSize = 13f
            setPadding(0, 12, 0, 12)
        }
        reportView = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        root.addView(title)
        root.addView(statusView)
        root.addView(refresh)
        root.addView(export)
        root.addView(warning)
        val scroll = ScrollView(this).apply { addView(reportView) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        runDiagnostics()
    }

    private fun runRoot(command: String): String {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            if (code == 0) output.trim().ifEmpty { "(空)" }
            else "退出码 $code\n$output".trim()
        } catch (e: Exception) {
            "执行失败：${e.javaClass.simpleName}: ${e.message}"
        }
    }

    private fun runDiagnostics() {
        statusView.text = "正在读取设备状态（只读）…"
        Thread {
            val sections = mutableListOf<String>()
            fun add(name: String, command: String) {
                sections += "===== ${'ame =====\n" + runRoot(command)
            }
            add("Root 身份", "id")
            add("设备信息", "getprop ro.product.model; getprop ro.product.device; getprop ro.board.platform; getprop ro.soc.model; getprop ro.build.version.release")
            add("USB 属性", "getprop sys.usb.config; getprop sys.usb.state; getprop vendor.usb.acm_enable; getprop vendor.usb.acm_cnt; getprop vendor.usb.acm_port0; getprop vendor.usb.acm_port1; getprop vendor.usb.pid")
            add("ConfigFS Gadget", "ls -la /config/usb_gadget/g1; ls -la /config/usb_gadget/g1/configs/b.1; ls -la /config/usb_gadget/g1/functions")
            add("UDC", "cat /sys/class/udc/16701000.usb0/state 2>/dev/null; ls -la /sys/class/udc")
            add("串口设备节点", "ls -l /dev/ttyGS* /dev/ttyACM* 2>/dev/null")
            add("Rawbulk 节点", "for n in data atc ets gps pcv; do echo --- ${'$'}n; ls -la /sys/class/usb_rawbulk/${'$'}n 2>/dev/null; cat /sys/class/usb_rawbulk/${'$'}n/enable 2>/dev/null; done")
            add("PPP 内核配置", "if [ -r /proc/config.gz ]; then gzip -dc /proc/config.gz 2>/dev/null | grep -E 'CONFIG_PPP(=|_)'; else echo /proc/config.gz unavailable; fi")
            add("PPP 模块", "grep -i ppp /proc/modules; find /system_dlkm/lib/modules /vendor/lib/modules /vendor_dlkm/lib/modules -maxdepth 2 -type f -iname '*ppp*' 2>/dev/null")
            add("内核与 Android", "uname -a; getprop ro.build.fingerprint")
            val body = sections.joinToString("\n\n")
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val report = "USB Modem Manager diagnostic\nTime: $stamp\nModel: ${Build.MODEL}\nDevice: ${Build.DEVICE}\n\n$body"
            runOnUiThread {
                latestReport = report
                reportView.text = report
                statusView.text = "诊断完成 · 只读 · Root 输出如有权限拒绝会显示在报告中"
            }
        }.start()
    }

    private fun shareReport() {
        val file = File(cacheDir, "usb-modem-diagnostic.txt")
        file.writeText(latestReport)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "USB Modem Manager diagnostic")
            putExtra(Intent.EXTRA_TEXT, latestReport)
        }
        startActivity(Intent.createChooser(intent, "分享诊断报告"))
    }
}
}name =====\n" + runRoot(command)
            }
            add("Root 身份", "id")
            add("设备信息", "getprop ro.product.model; getprop ro.product.device; getprop ro.board.platform; getprop ro.soc.model; getprop ro.build.version.release")
            add("USB 属性", "getprop sys.usb.config; getprop sys.usb.state; getprop vendor.usb.acm_enable; getprop vendor.usb.acm_cnt; getprop vendor.usb.acm_port0; getprop vendor.usb.acm_port1; getprop vendor.usb.pid")
            add("ConfigFS Gadget", "ls -la /config/usb_gadget/g1; ls -la /config/usb_gadget/g1/configs/b.1; ls -la /config/usb_gadget/g1/functions")
            add("UDC", "cat /sys/class/udc/16701000.usb0/state 2>/dev/null; ls -la /sys/class/udc")
            add("串口设备节点", "ls -l /dev/ttyGS* /dev/ttyACM* 2>/dev/null")
            add("Rawbulk 节点", "for n in data atc ets gps pcv; do echo --- ${'; ls -la /sys/class/usb_rawbulk/${'$'}n 2>/dev/null; cat /sys/class/usb_rawbulk/${'$'}n/enable 2>/dev/null; done")
            add("PPP 内核配置", "if [ -r /proc/config.gz ]; then gzip -dc /proc/config.gz 2>/dev/null | grep -E 'CONFIG_PPP(=|_)'; else echo /proc/config.gz unavailable; fi")
            add("PPP 模块", "grep -i ppp /proc/modules; find /system_dlkm/lib/modules /vendor/lib/modules /vendor_dlkm/lib/modules -maxdepth 2 -type f -iname '*ppp*' 2>/dev/null")
            add("内核与 Android", "uname -a; getprop ro.build.fingerprint")
            val body = sections.joinToString("\n\n")
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val report = "USB Modem Manager diagnostic\nTime: $stamp\nModel: ${Build.MODEL}\nDevice: ${Build.DEVICE}\n\n$body"
            runOnUiThread {
                latestReport = report
                reportView.text = report
                statusView.text = "诊断完成 · 只读 · Root 输出如有权限拒绝会显示在报告中"
            }
        }.start()
    }

    private fun shareReport() {
        val file = File(cacheDir, "usb-modem-diagnostic.txt")
        file.writeText(latestReport)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "USB Modem Manager diagnostic")
            putExtra(Intent.EXTRA_TEXT, latestReport)
        }
        startActivity(Intent.createChooser(intent, "分享诊断报告"))
    }
}
}n; ls -la /sys/class/usb_rawbulk/${' 2>/dev/null; cat /sys/class/usb_rawbulk/${'$'}n/enable 2>/dev/null; done")
            add("PPP 内核配置", "if [ -r /proc/config.gz ]; then gzip -dc /proc/config.gz 2>/dev/null | grep -E 'CONFIG_PPP(=|_)'; else echo /proc/config.gz unavailable; fi")
            add("PPP 模块", "grep -i ppp /proc/modules; find /system_dlkm/lib/modules /vendor/lib/modules /vendor_dlkm/lib/modules -maxdepth 2 -type f -iname '*ppp*' 2>/dev/null")
            add("内核与 Android", "uname -a; getprop ro.build.fingerprint")
            val body = sections.joinToString("\n\n")
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val report = "USB Modem Manager diagnostic\nTime: $stamp\nModel: ${Build.MODEL}\nDevice: ${Build.DEVICE}\n\n$body"
            runOnUiThread {
                latestReport = report
                reportView.text = report
                statusView.text = "诊断完成 · 只读 · Root 输出如有权限拒绝会显示在报告中"
            }
        }.start()
    }

    private fun shareReport() {
        val file = File(cacheDir, "usb-modem-diagnostic.txt")
        file.writeText(latestReport)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "USB Modem Manager diagnostic")
            putExtra(Intent.EXTRA_TEXT, latestReport)
        }
        startActivity(Intent.createChooser(intent, "分享诊断报告"))
    }
}
}n 2>/dev/null; cat /sys/class/usb_rawbulk/${'/enable 2>/dev/null; done")
            add("PPP 内核配置", "if [ -r /proc/config.gz ]; then gzip -dc /proc/config.gz 2>/dev/null | grep -E 'CONFIG_PPP(=|_)'; else echo /proc/config.gz unavailable; fi")
            add("PPP 模块", "grep -i ppp /proc/modules; find /system_dlkm/lib/modules /vendor/lib/modules /vendor_dlkm/lib/modules -maxdepth 2 -type f -iname '*ppp*' 2>/dev/null")
            add("内核与 Android", "uname -a; getprop ro.build.fingerprint")
            val body = sections.joinToString("\n\n")
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val report = "USB Modem Manager diagnostic\nTime: $stamp\nModel: ${Build.MODEL}\nDevice: ${Build.DEVICE}\n\n$body"
            runOnUiThread {
                latestReport = report
                reportView.text = report
                statusView.text = "诊断完成 · 只读 · Root 输出如有权限拒绝会显示在报告中"
            }
        }.start()
    }

    private fun shareReport() {
        val file = File(cacheDir, "usb-modem-diagnostic.txt")
        file.writeText(latestReport)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "USB Modem Manager diagnostic")
            putExtra(Intent.EXTRA_TEXT, latestReport)
        }
        startActivity(Intent.createChooser(intent, "分享诊断报告"))
    }
}
}n/enable 2>/dev/null; done")
            add("PPP 内核配置", "if [ -r /proc/config.gz ]; then gzip -dc /proc/config.gz 2>/dev/null | grep -E 'CONFIG_PPP(=|_)'; else echo /proc/config.gz unavailable; fi")
            add("PPP 模块", "grep -i ppp /proc/modules; find /system_dlkm/lib/modules /vendor/lib/modules /vendor_dlkm/lib/modules -maxdepth 2 -type f -iname '*ppp*' 2>/dev/null")
            add("内核与 Android", "uname -a; getprop ro.build.fingerprint")
            val body = sections.joinToString("\n\n")
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val report = "USB Modem Manager diagnostic\nTime: $stamp\nModel: ${Build.MODEL}\nDevice: ${Build.DEVICE}\n\n$body"
            runOnUiThread {
                latestReport = report
                reportView.text = report
                statusView.text = "诊断完成 · 只读 · Root 输出如有权限拒绝会显示在报告中"
            }
        }.start()
    }

    private fun shareReport() {
        val file = File(cacheDir, "usb-modem-diagnostic.txt")
        file.writeText(latestReport)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "USB Modem Manager diagnostic")
            putExtra(Intent.EXTRA_TEXT, latestReport)
        }
        startActivity(Intent.createChooser(intent, "分享诊断报告"))
    }
}
