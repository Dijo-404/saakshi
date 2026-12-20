package saakshi.rider.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** True when the user turned animations off (Developer options or accessibility). */
@Composable
fun reducedMotion(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** Leans its content a few degrees with the phone, using the gravity sensor while the screen is resumed. */
@Composable
fun Tilt(modifier: Modifier = Modifier, max: Float = 6f, content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    val still = reducedMotion()
    val rx = remember { Animatable(0f) }
    val ry = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    if (!still) {
        LifecycleResumeEffect(Unit) {
            val sensors = context.getSystemService(SensorManager::class.java)
            val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    // Rest pose is a phone held at about 45 degrees.
                    val x = (-e.values[0] / SensorManager.GRAVITY_EARTH * 2f).coerceIn(-1f, 1f) * max
                    val y = ((e.values[1] / SensorManager.GRAVITY_EARTH - 0.7f) * 2f).coerceIn(-1f, 1f) * max
                    scope.launch { ry.animateTo(x, spring(stiffness = Spring.StiffnessLow)) }
                    scope.launch { rx.animateTo(y, spring(stiffness = Spring.StiffnessLow)) }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensor?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            onPauseOrDispose { sensors.unregisterListener(listener) }
        }
    }
    Box(
        modifier.graphicsLayer {
            rotationX = rx.value
            rotationY = ry.value
            cameraDistance = 16f * density
        },
        content = content,
    )
}

/** A card with two faces; a tap turns it over. Only the face in view is in the accessibility tree. */
@Composable
fun Flip(
    showBack: String,
    showFront: String,
    modifier: Modifier = Modifier,
    back: @Composable BoxScope.() -> Unit,
    front: @Composable BoxScope.() -> Unit,
) {
    var flipped by rememberSaveable { mutableStateOf(false) }
    val still = reducedMotion()
    val angle = animateFloatAsState(
        if (flipped) 180f else 0f,
        tween(if (still) 0 else 650, easing = FastOutSlowInEasing),
        label = "flip",
    )
    val backUp by remember { derivedStateOf { angle.value > 90f } }
    Box(
        modifier
            .graphicsLayer {
                rotationY = angle.value
                cameraDistance = 14f * density
            }
            .clickable(
                interactionSource = null,
                // The turn itself is the feedback.
                indication = null,
                onClickLabel = if (flipped) showFront else showBack,
                role = Role.Button,
            ) { flipped = !flipped },
    ) {
        Box(Modifier.alpha(if (backUp) 0f else 1f).then(if (backUp) Modifier.clearAndSetSemantics {} else Modifier), content = front)
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    rotationY = 180f
                    alpha = if (backUp) 1f else 0f
                }
                .then(if (backUp) Modifier else Modifier.clearAndSetSemantics {}),
            content = back,
        )
    }
}

/** Swings its content down into place, hinged at the top edge, once. */
@Composable
fun Unfold(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val still = reducedMotion()
    val angle = remember { Animatable(if (still) 0f else -90f) }
    LaunchedEffect(Unit) { angle.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
    Box(
        modifier.graphicsLayer {
            rotationX = angle.value
            transformOrigin = TransformOrigin(0.5f, 0f)
            cameraDistance = 12f * density
        },
        content = content,
    )
}

internal class Vec(val x: Float, val y: Float, val z: Float)

internal class Edge(val a: Int, val b: Int, val seen: Boolean)

internal class Slab(val points: List<Offset>, val edges: List<Edge>, val faces: Set<Int>, val project: (Vec) -> Offset)

private const val CAMERA = 5f

/** Face ids: axis * 2 + side, where axis 0..2 is x, y, z and side 1 is the positive face. */
internal fun face(axis: Int, positive: Boolean) = axis * 2 + if (positive) 1 else 0

private fun turn(v: Vec, yaw: Float, pitch: Float): Vec {
    val x1 = v.x * cos(yaw) + v.z * sin(yaw)
    val z1 = -v.x * sin(yaw) + v.z * cos(yaw)
    return Vec(x1, v.y * cos(pitch) - z1 * sin(pitch), v.y * sin(pitch) + z1 * cos(pitch))
}

/** A box of half-size [half] turned by [yaw] and [pitch], seen from a camera on the -z axis. */
internal fun slab(half: Vec, yaw: Float, pitch: Float): Slab {
    val h = floatArrayOf(half.x, half.y, half.z)
    fun project(v: Vec): Offset {
        val r = turn(v, yaw, pitch)
        val k = CAMERA / (r.z + CAMERA)
        return Offset(r.x * k, r.y * k)
    }
    val faces = buildSet {
        for (axis in 0..2) {
            for (positive in listOf(false, true)) {
                val s = if (positive) 1f else -1f
                val n = turn(Vec(if (axis == 0) s else 0f, if (axis == 1) s else 0f, if (axis == 2) s else 0f), yaw, pitch)
                val c = Vec(n.x * h[axis], n.y * h[axis], n.z * h[axis])
                if (n.x * c.x + n.y * c.y + n.z * (c.z + CAMERA) < 0f) add(face(axis, positive))
            }
        }
    }
    fun corner(i: Int) = Vec(
        if (i and 1 != 0) half.x else -half.x,
        if (i and 2 != 0) half.y else -half.y,
        if (i and 4 != 0) half.z else -half.z,
    )
    val edges = buildList {
        for (i in 0..7) {
            for (k in 0..2) {
                if (i and (1 shl k) != 0) continue
                val seen = (0..2).filter { it != k }.any { face(it, i and (1 shl it) != 0) in faces }
                add(Edge(i, i or (1 shl k), seen))
            }
        }
    }
    return Slab((0..7).map { project(corner(it)) }, edges, faces, ::project)
}

private val HALF = Vec(0.72f, 1f, 0.09f)
private const val TAU = (2 * PI).toFloat()

/** A slowly turning wireframe passport, drawn in rules; hidden edges are dashed. Decorative. */
@Composable
fun Wire(modifier: Modifier = Modifier) {
    val still = reducedMotion()
    val turn: State<Float> = if (still) {
        remember { mutableFloatStateOf(0.55f) }
    } else {
        rememberInfiniteTransition(label = "wire").animateFloat(
            0f,
            TAU,
            infiniteRepeatable(tween(16_000, easing = LinearEasing)),
            label = "turn",
        )
    }
    val t = tokens
    Canvas(modifier.clearAndSetSemantics {}) {
        val s = slab(HALF, turn.value, -0.32f)
        val scale = min(size.width, size.height) / 2.6f
        val mid = center
        fun at(p: Offset) = Offset(mid.x + p.x * scale, mid.y - p.y * scale)
        val line = 1.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
        s.edges.filter { !it.seen }.forEach { drawLine(t.hairline, at(s.points[it.a]), at(s.points[it.b]), line, pathEffect = dash) }
        if (face(0, false) in s.faces) {
            val spine = Path().apply {
                moveTo(at(s.points[0]).x, at(s.points[0]).y)
                listOf(2, 6, 4).forEach { lineTo(at(s.points[it]).x, at(s.points[it]).y) }
                close()
            }
            drawPath(spine, t.orange)
        }
        s.edges.filter { it.seen }.forEach { drawLine(t.contrast, at(s.points[it.a]), at(s.points[it.b]), line) }
        if (face(2, false) in s.faces) {
            fun on(u: Float, v: Float) = at(s.project(Vec(u * HALF.x, v * HALF.y, -HALF.z)))
            val qr = listOf(-0.55f to 0.05f, 0.55f to 0.05f, 0.55f to 0.8f, -0.55f to 0.8f)
            qr.indices.forEach { drawLine(t.contrast, on(qr[it].first, qr[it].second), on(qr[(it + 1) % 4].first, qr[(it + 1) % 4].second), line) }
            for (cell in 0..8) {
                if ("101011110"[cell] == '0') continue
                val u = -0.55f + (cell % 3 + 0.2f) * 1.1f / 3
                val v = 0.05f + (2 - cell / 3 + 0.2f) * 0.75f / 3
                val w = 0.6f * 1.1f / 3
                val h = 0.6f * 0.75f / 3
                val quad = Path().apply {
                    on(u, v).let { moveTo(it.x, it.y) }
                    listOf(on(u + w, v), on(u + w, v + h), on(u, v + h)).forEach { lineTo(it.x, it.y) }
                    close()
                }
                drawPath(quad, if (cell == 4) t.orange else t.contrast)
            }
            listOf(-0.2f to 0.6f, -0.4f to 0.6f, -0.6f to 0.35f).forEach { (v, w) -> drawLine(t.muted, on(-0.6f, v), on(-0.6f + w * 2, v), line) }
        }
    }
}
