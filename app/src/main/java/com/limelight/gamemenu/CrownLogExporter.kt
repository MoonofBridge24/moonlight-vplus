package com.limelight.gamemenu

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.io.File

/**
 * 冷启动时把上一次会话留下的王冠排查日志搬到剪贴板。
 *
 * 卡死时进程被系统杀掉、开发者又拿不到 adb，最省事的取证方式就是：
 * 复现 → 重进 App → 直接粘贴。日志文件同时改名保留一份，
 * 需要原文时也能在 `Android/data/<包名>/files/` 里翻到。
 */
internal object CrownLogExporter {

    fun restoreLastRunLog(context: Context) {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val log = File(dir, CrownWatchdog.LOG_NAME)
        if (!log.exists() || log.length() == 0L) {
            return
        }
        val content = try {
            log.readText()
        } catch (t: Throwable) {
            return
        }
        val prev = File(dir, CrownWatchdog.PREV_LOG_NAME)
        try {
            prev.delete()
            log.renameTo(prev)
        } catch (t: Throwable) {
            // 改名失败也无所谓，剪贴板里已经有一份
        }
        Handler(Looper.getMainLooper()).postDelayed({
            val copied = try {
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                manager.setPrimaryClip(ClipData.newPlainText("crown_watchdog", content))
                true
            } catch (t: Throwable) {
                false
            }
            val message = if (copied) {
                "上次王冠排查日志已复制到剪贴板，直接粘贴给开发者即可"
            } else {
                "上次王冠排查日志在：" + prev.absolutePath
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }, START_DELAY_MS)
    }

    /** 等首个界面拿到前台焦点再写剪贴板，Android 10+ 才允许。 */
    private const val START_DELAY_MS = 3_000L
}
