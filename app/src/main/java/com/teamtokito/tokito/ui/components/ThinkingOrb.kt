package com.teamtokito.tokito.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Native Jetpack Compose port of `thinking-orbs.tsx`.
 * Renders an animated 3D Fibonacci-sphere dotted orb representing AI agent states.
 */
enum class OrbState {
    BASE,
    WORKING,
    REASONING,
    SEARCHING,
    BACKGROUND,
    RETRYING,
    COMPACTING,
    WAITING
}

enum class OrbVariant {
    DEFAULT,
    GYRO,
    TWINS,
    LIGHTHOUSE,
    SPIRAL,
    SURGE,
    SQUEEZE,
    FUSE
}

private const val TAU = 2.0 * PI
private val GOLDEN = PI * (3.0 - sqrt(5.0))
private const val TWIST = 1.4
private val LEAN = 30.0 * PI / 180.0
private const val TRAIL = PI / 2.0
private const val LENS_MS = 1800.0
private const val MOVE = 0.4
private const val LENS = 0.6
private const val HOP = 220.0
private const val TAIL = 5
private const val REACH = 24
private const val WALK = 16

private val RING_AXIS = run {
    val tip = 30.0 * PI / 180.0
    val roll = 10.0 * PI / 180.0
    doubleArrayOf(-sin(roll) * cos(tip), cos(roll) * cos(tip), sin(tip))
}

private fun ease(x: Double): Double = (1.0 - cos(PI * x)) / 2.0

private fun hash(n: Double): Double {
    val s = sin(n * 127.1) * 43758.5453
    return s - floor(s)
}

private fun dist2(a: DoubleArray, b: DoubleArray): Double {
    val dx = a[0] - b[0]
    val dy = a[1] - b[1]
    val dz = a[2] - b[2]
    return dx * dx + dy * dy + dz * dz
}

private fun springCurve(x: Double): Double =
    1.0 - exp(-4.5 * x) * cos(3.0 * PI * x) - x * exp(-4.5)

private fun rewind(t: Double, w: Double): Double {
    val p = 3200.0
    val k = floor(t / p)
    val u = t - k * p
    val back = 0.6 * 2100.0 * w
    val fwd = 2200.0 * w
    val a = when {
        u < 2000.0 -> u * w
        u < 2200.0 -> {
            val x = (u - 2000.0) / 200.0
            (2000.0 + 200.0 * (x - x * x / 2.0)) * w
        }
        u < 3000.0 -> 2100.0 * w - back * springCurve((u - 2200.0) / 800.0)
        else -> {
            val x = (u - 3000.0) / 200.0
            2100.0 * w - back + 100.0 * x * x * w
        }
    }
    return k * (fwd - back) + a
}

private fun periodFor(state: OrbState): Double = when (state) {
    OrbState.BASE, OrbState.REASONING -> 6500.0
    OrbState.WORKING -> 3000.0
    OrbState.COMPACTING -> 10000.0
    else -> 13000.0
}

private fun yawOf(state: OrbState, variant: OrbVariant, t: Double): Double {
    if (state == OrbState.RETRYING && variant == OrbVariant.SURGE) {
        val turns = t / 3250.0
        val u = turns - floor(turns)
        return (floor(turns) + (1.0 - (1.0 - u).pow(3.0))) * TAU
    }
    if (state == OrbState.RETRYING) return rewind(2.0 * t, TAU / 9000.0)
    return (t / periodFor(state)) * TAU
}

private fun spot(k: Int): DoubleArray {
    val phi = k * 2.45 + hash(k.toDouble()) * 1.5
    val theta = (15.0 + 30.0 * hash(k + 0.5)) * PI / 180.0
    return doubleArrayOf(sin(theta) * cos(phi), sin(theta) * sin(phi), cos(theta))
}

private fun lensAt(t: Double): DoubleArray {
    val k = floor(t / LENS_MS).toInt()
    val u = t / LENS_MS - k
    val e = if (u < MOVE) (1.0 - cos((u / MOVE) * PI)) / 2.0 else 1.0
    val a = spot(k)
    val b = spot(k + 1)
    val vx = a[0] + (b[0] - a[0]) * e
    val vy = a[1] + (b[1] - a[1]) * e
    val vz = a[2] + (b[2] - a[2]) * e
    val n = hypot(hypot(vx, vy), vz).coerceAtLeast(1e-6)
    return doubleArrayOf(vx / n, vy / n, vz / n)
}

private fun nearestNeighbors(pts: Array<DoubleArray>, i: Int, k: Int): IntArray {
    val idx = IntArray(k)
    val d = DoubleArray(k)
    var len = 0
    val p = pts[i]
    for (j in pts.indices) {
        if (j == i) continue
        val e = dist2(p, pts[j])
        if (len == k && e >= d[k - 1]) continue
        var at = if (len == k) k - 1 else len
        while (at > 0 && d[at - 1] > e) {
            idx[at] = idx[at - 1]
            d[at] = d[at - 1]
            at--
        }
        idx[at] = j
        d[at] = e
        if (len < k) len++
    }
    return idx.copyOf(len)
}

private fun spiralArms(count: Int): Array<DoubleArray> {
    val g = sqrt((4.0 * PI) / count)
    val n = 8
    val along = 0.6 * g
    val out = ArrayList<DoubleArray>(count)
    for (m in 0 until n) {
        val room = if (m != 0) m and -m else n
        val lim = min(85.0 * PI / 180.0, acos(min(1.0, (g * n) / (TAU * room))))
        var lat = -lim + ((m * 0.618) % 1.0) * along
        while (lat <= lim) {
            val lon = (m.toDouble() / n) * TAU - lat
            out.add(doubleArrayOf(cos(lat) * cos(lon), sin(lat), cos(lat) * sin(lon)))
            lat += along / sqrt(1.0 + cos(lat) * cos(lat))
        }
    }
    return out.toTypedArray()
}

private fun distributePoints(state: OrbState, variant: OrbVariant, count: Int): Array<DoubleArray> {
    if (state == OrbState.BACKGROUND && variant == OrbVariant.SPIRAL) {
        return spiralArms(count)
    }
    return Array(count) { i ->
        val y = 1.0 - (2.0 * (i + 0.5)) / count
        val r = sqrt(max(0.0, 1.0 - y * y))
        val th = i * GOLDEN
        doubleArrayOf(r * cos(th), y, r * sin(th))
    }
}

@Composable
fun ThinkingOrb(
    modifier: Modifier = Modifier,
    state: OrbState = OrbState.WORKING,
    variant: OrbVariant = OrbVariant.DEFAULT,
    size: Dp = 22.dp,
    speed: Float = 1f,
    paused: Boolean = false,
    tint: Color = Tokito.colors.accent,
    densityScale: Float = 1f,
    dotSizeScale: Float = 1f,
    tiltDegrees: Float = 20f,
    contentDescription: String? = null
) {
    val reducedMotion = rememberReducedMotion()
    val sizePx = with(LocalDensity.current) { size.toPx() }
    val sizeDpVal = size.value

    val dens = if (state == OrbState.BACKGROUND && variant == OrbVariant.DEFAULT) 1.0 else 4.0
    val count = max(8, (sizeDpVal * dens * densityScale).roundToInt())
    val pts = remember(state, variant, count) { distributePoints(state, variant, count) }

    val isReasoning = state == OrbState.REASONING && pts.size > 1
    val isCompacting = state == OrbState.COMPACTING && (variant == OrbVariant.DEFAULT || variant == OrbVariant.FUSE)
    val near = remember(pts, isReasoning) {
        if (isReasoning) Array(pts.size) { i -> nearestNeighbors(pts, i, REACH) } else emptyArray()
    }

    val walks = remember(state, variant, pts.size) {
        val walkCount = if (state == OrbState.REASONING && variant == OrbVariant.TWINS) 2 else 1
        Array(walkCount) { ArrayList<Int>(WALK + 1) }
    }
    var hops = remember(state, variant, pts.size) { 0 }
    var elapsedMs by remember(state, variant) { mutableLongStateOf(0L) }

    LaunchedEffect(state, variant, speed, paused, reducedMotion) {
        if (paused || reducedMotion) return@LaunchedEffect
        var lastFrame = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val dt = (now - lastFrame).coerceIn(0L, 100L)
            lastFrame = now
            elapsedMs += (dt * speed).toLong()
        }
    }

    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.role = Role.Image
            this.contentDescription = contentDescription
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(semanticsModifier)
    ) {
        val t = elapsedMs.toDouble()
        val c = sizePx / 2.0
        val radius = c * 0.8
        val rs = ((sizeDpVal / 64.0).pow(0.6) * (0.72 * sqrt(4.0 / dens)) * dotSizeScale) * (sizePx / sizeDpVal.coerceAtLeast(1f))
        val minDotPx = 0.45f * (sizePx / sizeDpVal.coerceAtLeast(1f))

        val period = periodFor(state)
        val yaw = yawOf(state, variant, t)
        val gyro = if (state == OrbState.WORKING && variant == OrbVariant.GYRO) (t / 5000.0) * TAU else Double.NaN
        val pitchDeg = tiltDegrees + if (gyro.isNaN()) 0.0 else 10.0 * cos(gyro)
        val pitch = pitchDeg * PI / 180.0
        val roll = if (gyro.isNaN()) 0.0 else 12.0 * sin(gyro) * PI / 180.0
        val sr = sin(roll)
        val cr = cos(roll)
        val sy = sin(yaw)
        val cy = cos(yaw)
        val st = sin(pitch)
        val ct = cos(pitch)

        fun facing(k: Int): Double = pts[k][1] * st + (-pts[k][0] * sy + pts[k][2] * cy) * ct

        val lit = HashMap<Int, Double>()
        if (isReasoning) {
            val s = t / HOP
            val n = floor(s).toInt()
            val f = s - n
            if (walks[0].isEmpty()) {
                var first = 0
                var bestFacing = facing(0)
                for (k in 1 until pts.size) {
                    val fk = facing(k)
                    if (fk > bestFacing) {
                        bestFacing = fk
                        first = k
                    }
                }
                walks.forEachIndexed { w, walk ->
                    if (w == 0) {
                        walk.add(first)
                    } else {
                        var best = 0
                        var bestScore = Double.NEGATIVE_INFINITY
                        for (k in pts.indices) {
                            val sc = facing(k) + dist2(pts[k], pts[first])
                            if (sc > bestScore) {
                                bestScore = sc
                                best = k
                            }
                        }
                        walk.add(best)
                    }
                }
            }
            hops = max(hops, n - WALK)
            while (hops < n) {
                walks.forEachIndexed { w, walk ->
                    val recentStart = max(0, walk.size - 8)
                    val from = walk.last()
                    var best = -1
                    var score = Double.NEGATIVE_INFINITY
                    val otherHead = if (variant == OrbVariant.TWINS) walks[1 - w].lastOrNull() else null
                    val neighbors = near[from]
                    for (j in neighbors.indices) {
                        val k = neighbors[j]
                        var isRecent = false
                        for (rIdx in recentStart until walk.size) {
                            if (walk[rIdx] == k) {
                                isRecent = true
                                break
                            }
                        }
                        if (isRecent) continue
                        val apart = if (otherHead == null) 0.0 else 1.2 * min(sqrt(dist2(pts[k], pts[otherHead])), 0.8)
                        val sc = facing(k) + 0.35 * hash(hops * 31.0 + j + w * 977.0) + apart
                        if (sc > score) {
                            score = sc
                            best = k
                        }
                    }
                    walk.add(if (best < 0 && neighbors.isNotEmpty()) neighbors[0] else max(0, best))
                    if (walk.size > WALK) walk.removeAt(0)
                }
                hops++
            }
            for (walk in walks) {
                for (j in TAIL - 1 downTo 0) {
                    val idx = walk.size - 1 - j
                    if (idx >= 0) {
                        val k = walk[idx]
                        val v = if (j == 0) ease(min(1.0, f * 2.0)) else 1.0 - (j - 1 + f) / TAIL
                        val prev = lit[k] ?: 0.0
                        if (v > prev) lit[k] = v
                    }
                }
            }
        }

        val head = (t / 2000.0) * TAU + yaw
        val ahead = TAU / 2000.0 + TAU / period
        fun headLat(tt: Double): Double = (70.0 * PI / 180.0) * (1.0 - 2.0 * ((tt % 6000.0) / 6000.0))
        val glow = min(1.0, 3.0 * sin(PI * ((t % 6000.0) / 6000.0)))

        val lens = if (state == OrbState.SEARCHING && variant == OrbVariant.DEFAULT) lensAt(t) else null
        val tw = when {
            state == OrbState.WORKING && variant == OrbVariant.GYRO -> 0.5 * sin((t / 2600.0) * TAU)
            state == OrbState.COMPACTING && variant == OrbVariant.SQUEEZE -> sin((t / 2600.0) * TAU)
            else -> 0.0
        }

        var sweepAt = 0.0
        var sweepHold = 0.0
        if (isCompacting) {
            val u = (t % 2800.0) / 2800.0
            val s = (u - 0.7) / 0.3
            val release = when {
                variant == OrbVariant.FUSE -> (1.0 - s).pow(3.0)
                s < 0.45 -> 1.0 - 1.25 * ease(s / 0.45)
                s < 0.7 -> -0.25 * (1.0 - (s - 0.45) / 0.25).pow(2.0)
                else -> 0.0
            }
            sweepAt = -1.15 + 2.3 * min(1.0, u / 0.7)
            sweepHold = if (u < 0.7) 1.0 else release
        }

        for (i in pts.indices) {
            val p = pts[i]
            val x = p[0]
            val y = p[1]
            val z = p[2]

            val turn = yaw + TWIST * tw * y
            val ly = if (tw != 0.0) sin(turn) else sy
            val lc = if (tw != 0.0) cos(turn) else cy
            val z1 = -x * ly + z * lc
            var vx = x * lc + z * ly
            var vy = y * ct - z1 * st
            val vz = y * st + z1 * ct
            val d = (vz + 1.0) / 2.0

            var r = (0.5 + 1.4 * d) * rs
            var a = max(0.0, (d - 0.3) / 0.7)

            if (lens != null) {
                val norm = hypot(hypot(vx, vy), vz).coerceAtLeast(1e-6)
                val dot = min(1.0, (vx * lens[0] + vy * lens[1] + vz * lens[2]) / norm)
                val ang = acos(dot)
                val w = if (ang < LENS) (1.0 - (ang / LENS).pow(2.0)).pow(2.0) else 0.0
                a *= 1.0 - 0.55 * (1.0 - w)
                if (sizeDpVal <= 24f) r *= 1.0 + 0.5 * w
                if (w > 0.0) {
                    vx *= 1.0 + 0.12 * w
                    vy *= 1.0 + 0.12 * w
                    vx += (vx - lens[0]) * 0.35 * w
                    vy += (vy - lens[1]) * 0.35 * w
                    r *= 1.0 + 0.9 * w
                    a += (1.0 - a) * w
                }
            }

            if (isCompacting) {
                val q = vx
                val w = min(1.0, max(0.0, (sweepAt - q) / 0.2)) * sweepHold
                val k = if (variant == OrbVariant.DEFAULT) 1.5 else 1.0
                vx *= 1.0 - 0.2 * k * w
                vy *= 1.0 - 0.2 * k * w
                r *= 1.0 - 0.3 * k * w
                if (variant == OrbVariant.FUSE) {
                    a *= 1.0 - 0.5 * w
                    val g = exp(-((q - sweepAt) / 0.08).pow(2.0)) * max(0.0, sweepHold) * min(1.0, d / 0.5)
                    r *= 1.0 + 0.8 * g
                    a += (1.0 - a) * g
                }
            }

            if (state == OrbState.WORKING && variant == OrbVariant.DEFAULT) {
                val u = t % 1700.0
                val at = 1.3 - 2.6 * ease(min(1.0, u / 1200.0))
                val q = vx * RING_AXIS[0] + vy * RING_AXIS[1] + vz * RING_AXIS[2]
                val g = if (u < 1200.0) exp(-((q - at) / 0.2).pow(2.0)) else 0.0
                r *= 1.0 + 0.6 * g
                a += (1.0 - a) * g
                val w = min(1.0, max(0.0, (q - at) / 0.2)) * if (u < 1200.0) 1.0 else 1.0 - min(1.0, 1.6 * ((u - 1200.0) / 800.0))
                vx *= 1.0 - 0.08 * w
                vy *= 1.0 - 0.08 * w
                r *= 1.0 - 0.15 * w
            }

            if (state == OrbState.SEARCHING && variant == OrbVariant.LIGHTHOUSE) {
                a *= 0.5
                val lr = sin(LEAN)
                val lc = cos(LEAN)
                val across = vx * lc - vy * lr
                val toward = -st * (vx * lr + vy * lc) + ct * vz
                val off = atan2(across, toward) - (((t / 2500.0) % 1.0) * TAU - PI)
                val dphi = ((((off + PI) % TAU) + TAU) % TAU) - PI
                val beam = if (dphi < 0.0) max(0.0, 1.0 + dphi / TRAIL) else exp(-(dphi / 0.45).pow(2.0))
                val g = beam * (0.25 + 0.75 * min(1.0, max(0.0, (d - 0.4) / 0.3)))
                r *= 1.0 + 0.6 * g
                a += (1.0 - a) * g
            }

            if (isReasoning) {
                val spark = lit[i] ?: 0.0
                a *= 0.5
                if (spark > 0.0) {
                    r *= 1.0 + 0.8 * spark
                    a += (1.0 - a) * spark
                }
            }

            if (state == OrbState.WAITING) {
                val pNorm = hypot(hypot(x, y), z).coerceAtLeast(1e-6)
                val lat = asin((y / pNorm).coerceIn(-1.0, 1.0))
                val lon = atan2(z, x)
                val off = atan2(sin(lon - head), cos(lon - head))
                val along = off * cos(lat)
                val g = exp(-((lat - headLat(t + off / ahead)) / 0.28).pow(2.0)) *
                    exp(-(along / if (off * ahead > 0.0) 0.12 else 1.0).pow(2.0))
                val w = glow * max(0.0, g).pow(0.6)
                a = a * 0.5 + (1.0 - a * 0.5) * w
                r *= 1.0 + 1.1 * w
            }

            if (roll != 0.0) {
                val rx = vx * cr - vy * sr
                val ry = vx * sr + vy * cr
                vx = rx
                vy = ry
            }

            val alpha = a.toFloat().coerceIn(0f, 1f)
            if (alpha > 0.005f) {
                drawCircle(
                    color = tint.copy(alpha = alpha * tint.alpha),
                    radius = max(minDotPx, r.toFloat()),
                    center = Offset((c + vx * radius).toFloat(), (c - vy * radius).toFloat())
                )
            }
        }
    }
}
