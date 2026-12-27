package app.deckard.player

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Process
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.deckard.data.PerfLevel
import app.deckard.tr
import app.deckard.ui.Palette
import app.deckard.ui.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** One second of play, as the overlay shows it. What the device won't tell is null. */
internal data class PerfNumbers(
    val fps: Int,
    /** Of the console's own speed, in percent. */
    val speed: Int,
    /** The time from one picture to the next: the usual, and the longest. */
    val frameMs: Double, val worstMs: Double,
    /** Frames per second over the slowest 1% of the last ones. */
    val low: Int?,
    val width: Int, val height: Int,
    val cpu: Int? = null, val gpu: Int? = null,
    val batteryPercent: Int? = null, val batteryTemp: Float? = null, val watts: Float? = null,
    val ramUsed: Float? = null, val ramTotal: Float? = null,
)

/** The native player's running totals ([Native.perf]). */
internal class PerfCount(a: DoubleArray) {
    val pictures = a[0]; val frames = a[1]
    val width = a[2].toInt(); val height = a[3].toInt(); val rate = a[4]
    /** Milliseconds between the last pictures, oldest first. */
    val gaps: List<Float> = a.drop(5).map { it.toFloat() }
}

internal object Perf {
    /** What happened between two counts, [ms] apart. */
    fun between(a: PerfCount, b: PerfCount, ms: Double): PerfNumbers {
        val frames = b.frames - a.frames
        val gaps = b.gaps.takeLast((b.pictures - a.pictures).toInt().coerceAtLeast(0))
        return PerfNumbers(
            fps = ((b.pictures - a.pictures) * 1000 / ms).roundToInt(),
            speed = if (b.rate > 0) (frames * 1000 / ms / b.rate * 100).roundToInt() else 0,
            frameMs = if (gaps.isEmpty()) 0.0 else gaps.average(),
            worstMs = gaps.maxOrNull()?.toDouble() ?: 0.0,
            low = low(b.gaps), width = b.width, height = b.height,
        )
    }

    /** The slowest 1% of [gaps] as frames per second; null with too few to say. */
    fun low(gaps: List<Float>): Int? {
        if (gaps.size < 100) return null
        val worst = gaps.sortedDescending().take(gaps.size / 100)
        return (1000 / worst.average()).roundToInt()
    }

    private val gpuFiles = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",   // Adreno
        "/sys/class/misc/mali0/device/utilization", "/sys/kernel/gpu/gpu_busy",   // Mali
    )
    private val gpuFile by lazy { gpuFiles.firstOrNull { read(it) != null } }

    private fun read(path: String): Int? =
        runCatching { File(path).readText().trim().takeWhile { it.isDigit() }.toInt() }.getOrNull()

    /** How busy the GPU is, where Android lets apps see it. */
    fun gpu(): Int? = gpuFile?.let { read(it) }

    /** The device's own numbers added to [n]. [cpuMs]: processor time this player used in [ms]. */
    fun withDevice(context: Context, n: PerfNumbers, cpuMs: Long, ms: Double): PerfNumbers {
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val volts = (b?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000f
        val plugged = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val now = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        // In microamps; some devices say milliamps.
        val amps = if (now == Int.MIN_VALUE) 0f else abs(now.toFloat()).let { if (it < 20_000) it / 1_000 else it / 1_000_000 }
        val mem = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val gb = 1024f * 1024 * 1024
        return n.copy(
            cpu = (cpuMs * 100 / ms / Runtime.getRuntime().availableProcessors()).roundToInt().coerceIn(0, 100),
            gpu = gpu(),
            batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
            batteryTemp = b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.takeIf { it > 0 }?.let { it / 10f },
            watts = (amps * volts).takeIf { !plugged && it > 0.05f },   // plugged in, it's the charger's
            ramUsed = (mem.totalMem - mem.availMem) / gb, ramTotal = mem.totalMem / gb,
        )
    }

    /** What [level] shows, a line each: the label and its value. */
    fun lines(level: PerfLevel, n: PerfNumbers?, core: String): List<Pair<String, String>> = buildList {
        fun f(s: String, vararg a: Any) = String.format(Locale.US, s, *a)
        add("FPS" to (n?.fps?.toString() ?: "–"))
        if (n == null || level == PerfLevel.Fps) return@buildList
        add(tr("Speed") to "${n.speed}%")
        add(tr("Frame") to f(tr("%.1f ms · max %.1f"), n.frameMs, n.worstMs))
        if (level == PerfLevel.Basic) return@buildList
        n.cpu?.let { add("CPU" to "$it%") }
        n.gpu?.let { add("GPU" to "$it%") }
        n.batteryPercent?.let { p -> add(tr("Battery") to listOfNotNull("$p%", n.batteryTemp?.let { f("%.0f °C", it) }).joinToString(" · ")) }
        if (level == PerfLevel.Detailed) return@buildList
        n.low?.let { add(tr("1% low") to "$it FPS") }
        n.watts?.let { add(tr("Power") to f("%.1f W", it)) }
        if (n.ramUsed != null && n.ramTotal != null) add(tr("Memory") to f(tr("%.1f of %.1f GB"), n.ramUsed, n.ramTotal))
        if (n.width > 0) add(tr("Picture") to "${n.width}×${n.height}")
        add(tr("Emulator") to core)
    }
}

/**
 * The performance overlay: how the game is running, in a corner while it
 * plays. Nothing is measured while it's off. [playing]: false holds the last numbers.
 */
@Composable
internal fun PerfOverlay(level: PerfLevel, core: String, playing: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    var numbers by remember { mutableStateOf<PerfNumbers?>(null) }
    var gaps by remember { mutableStateOf(emptyList<Float>()) }
    var budget by remember { mutableStateOf(0.0) }
    if (playing) LaunchedEffect(level) {
        var last = PerfCount(Native.perf())
        var lastAt = SystemClock.elapsedRealtimeNanos()
        var lastCpu = Process.getElapsedCpuTime()
        while (true) {
            delay(if (level == PerfLevel.Full) 250 else 1_000)
            val count = PerfCount(Native.perf())
            if (level == PerfLevel.Full) { gaps = count.gaps.takeLast(GRAPH); budget = if (count.rate > 0) 1000 / count.rate else 0.0 }
            val at = SystemClock.elapsedRealtimeNanos()
            val ms = (at - lastAt) / 1e6
            if (ms < 990) continue
            val cpu = Process.getElapsedCpuTime()
            val n = Perf.between(last, count, ms)
            numbers = if (level < PerfLevel.Detailed) n
            else withContext(Dispatchers.IO) { runCatching { Perf.withDevice(context, n, cpu - lastCpu, ms) }.getOrDefault(n) }
            last = count; lastAt = at; lastCpu = cpu
        }
    }
    Column(
        modifier.width(IntrinsicSize.Max).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        val lines = Perf.lines(level, numbers, core)
        if (lines.size == 1) Text("${lines[0].second} FPS", style = Type.label, color = Color.White)
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.padding(end = 10.dp)) { lines.forEach { Text(it.first, style = Type.label, color = Palette.Accent, maxLines = 1) } }
            Column(horizontalAlignment = Alignment.End) { lines.forEach { Text(it.second, style = Type.label, color = Color.White, maxLines = 1) } }
        }
        if (level == PerfLevel.Full && gaps.isNotEmpty()) Graph(gaps, budget)
    }
}

private const val GRAPH = 120

/** The time between the last pictures, a bar each: the line is the console's own pace. */
@Composable
private fun Graph(gaps: List<Float>, budget: Double) {
    val bar = Palette.Accent
    Canvas(Modifier.padding(top = 4.dp).widthIn(min = 150.dp).fillMaxWidth().height(28.dp)) {
        val top = maxOf(budget.toFloat() * 3, 20f)
        val w = size.width / GRAPH
        gaps.forEachIndexed { i, g ->
            val h = size.height * (g / top).coerceIn(0f, 1f)
            drawRect(if (g > budget * 1.5) Color(0xFFFFB74D) else bar, Offset((GRAPH - gaps.size + i) * w, size.height - h), Size(w * 0.8f, h))
        }
        val y = size.height * (1 - (budget.toFloat() / top))
        drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y))
    }
}
