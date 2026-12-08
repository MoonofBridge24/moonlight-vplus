package com.limelight.gamemenu

import android.content.Context
import android.os.Looper
import android.os.Process
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 王冠手势的现场取证：手势触发后起守护线程，连续采样主线程栈 + 抓本进程 logcat 并落盘。
 *
 * 前几版修复都靠「猜窗口时序」，每次都要主人推一次 CI 才知道对不对；
 * 这里把「卡在哪一帧、主线程是在等锁还是在等输入」直接写进文件，
 * 复现一次就能定位，不用再猜。
 *
 * 落盘位置：`Android/data/<包名>/files/crown_watchdog.log`。
 * 下次冷启动时 [CrownLogExporter] 会把它复制到剪贴板并改名成 `crown_watchdog.prev.log`。
 */
internal class CrownWatchdog(
    private val context: Context,
    private val probe: () -> String = { "" },
) {

    private val dir: File by lazy {
        context.getExternalFilesDir(null) ?: context.filesDir
    }

    private val logFile: File by lazy { File(dir, LOG_NAME) }

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Volatile
    private var worker: Thread? = null

    @Volatile
    private var logcatWorker: Thread? = null

    /** 记录一个步骤标记（与屏幕上的 CG Toast 同步，方便对照）。 */
    fun mark(step: String) {
        append("MARK " + step)
    }

    /** 开始采样：主线程栈每 200ms 采一次，logcat 每 1s 抓一次，持续 12 秒。 */
    fun start(tag: String) {
        mark("=== START " + tag)
        if (worker?.isAlive != true) {
            startStackSampler()
        }
        if (logcatWorker?.isAlive != true) {
            startLogcatSampler()
        }
    }

    private fun startStackSampler() {
        val mainThread = Looper.getMainLooper().thread
        val sampler = Thread {
            val startedAt = System.currentTimeMillis()
            val deadline = startedAt + SAMPLE_DURATION_MS
            while (System.currentTimeMillis() < deadline) {
                val elapsed = System.currentTimeMillis() - startedAt
                val frames = try {
                    mainThread.stackTrace
                } catch (t: Throwable) {
                    emptyArray()
                }
                val head = frames.take(MAX_FRAMES).joinToString(" <- ") { it.toString() }
                val state = try {
                    probe()
                } catch (t: Throwable) {
                    "probe-failed"
                }
                append("T+" + elapsed + "ms main=" + mainThread.state + " [" + state + "] " + head)
                try {
                    Thread.sleep(SAMPLE_INTERVAL_MS)
                } catch (e: InterruptedException) {
                    return@Thread
                }
            }
            append("=== END SAMPLING")
        }
        sampler.isDaemon = true
        sampler.name = "crown-watchdog"
        worker = sampler
        sampler.start()
    }

    /**
     * 每秒 `logcat -d --pid <自己>` 抓一次，只把新增部分追加进文件。
     * logcat 里能看到框架自己的告警（输入分发超时、窗口移除、Focus 变化），
     * 这些在应用内看不到。
     */
    private fun startLogcatSampler() {
        val pid = Process.myPid().toString()
        val sampler = Thread {
            val startedAt = System.currentTimeMillis()
            val deadline = startedAt + SAMPLE_DURATION_MS
            var lastDump = ""
            while (System.currentTimeMillis() < deadline) {
                val dump = try {
                    val process = ProcessBuilder(
                        "logcat", "-d", "-v", "threadtime", "--pid", pid
                    ).redirectErrorStream(true).start()
                    process.inputStream.bufferedReader().use { it.readText() }
                } catch (t: Throwable) {
                    ""
                }
                if (dump.isNotEmpty()) {
                    val delta = when {
                        lastDump.isEmpty() -> dump
                        dump.startsWith(lastDump) -> dump.substring(lastDump.length)
                        else -> dump
                    }
                    lastDump = dump
                    if (delta.isNotBlank()) {
                        append("--- logcat +" + (System.currentTimeMillis() - startedAt) + "ms ---")
                        append(delta.trimEnd())
                    }
                }
                try {
                    Thread.sleep(LOGCAT_INTERVAL_MS)
                } catch (e: InterruptedException) {
                    return@Thread
                }
            }
        }
        sampler.isDaemon = true
        sampler.name = "crown-logcat"
        logcatWorker = sampler
        sampler.start()
    }

    private fun append(line: String) {
        try {
            logFile.appendText(timeFormat.format(Date()) + " " + line + "\n")
        } catch (t: Throwable) {
            // 取证失败不影响功能，忽略
        }
    }

    companion object {
        const val LOG_NAME = "crown_watchdog.log"
        const val PREV_LOG_NAME = "crown_watchdog.prev.log"

        private const val SAMPLE_INTERVAL_MS = 200L
        private const val LOGCAT_INTERVAL_MS = 1_000L
        private const val SAMPLE_DURATION_MS = 12_000L
        private const val MAX_FRAMES = 12
    }
}
