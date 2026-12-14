package dev.amarox.zeo.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.amarox.zeo.R
import kotlinx.coroutines.delay

// Zeo mark in brand units (cap band y 200..380), built like the AmaroX "Gap" mark: light bars (stroke 18) stop
// 14 units before the heavy steel diagonal (stroke 36), cut parallel to it. Same polygons as ic_launcher_foreground.xml.
private fun poly(vararg p: Float) = Path().apply {
    moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close()
}
private val TOP = poly(0.1f, 200f, 131.79f, 200f, 116.79f, 218f, 0.1f, 218f)
private val BOTTOM = poly(80.12f, 362f, 196.8f, 362f, 196.8f, 380f, 65.12f, 380f)
private val DIAGONAL = poly(150.01f, 200f, 196.87f, 200f, 46.9f, 380f, 0.04f, 380f)
// "eo" in the wordmark's lowercase: ellipses rx 56 / ry 56.5 on the x-height, 30 units apart.
private val E = Path().apply {
    moveTo(236f, 317.5f); lineTo(348f, 317.5f)
    arcTo(Rect(236f, 261f, 348f, 374f), 0f, -320f, false)
}
private val O = Path().apply { addOval(Rect(396f, 261f, 508f, 374f)) }
private const val WIDTH = 517f // Z at x 0, "o" outer edge at 517
private const val HEIGHT = 183f // y 200..383

private const val TOTAL = 1600f
private fun phase(t: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(((t * TOTAL - from) / (to - from)).coerceIn(0f, 1f))

/** The "Zeo" wordmark; [t] 0..1 runs the draw-in animation (1 = complete). */
@Composable
fun ZeoWordmark(t: Float, modifier: Modifier = Modifier) {
    val c = LocalInox.current
    val name = stringResource(R.string.app_name)
    Canvas(modifier.aspectRatio(WIDTH / HEIGHT).semantics { contentDescription = name }) {
        val s = size.width / WIDTH
        val diag = phase(t, 0f, 450f)
        val bars = phase(t, 300f, 750f)
        val eo = phase(t, 700f, 1100f)
        withTransform({ scale(s, s, Offset.Zero); translate(top = -200f) }) {
            // clips are in brand units (the defaults would be the canvas size in px)
            // the steel diagonal draws from the top down, then both bars grow out of the gap
            clipRect(left = -10f, top = 200f, right = 210f, bottom = 200f + 180f * diag) { drawPath(DIAGONAL, c.text) }
            clipRect(left = 131.8f - 131.8f * bars, top = 190f, right = 132f, bottom = 390f) { drawPath(TOP, c.text) }
            clipRect(left = 65f, top = 190f, right = 65f + 132f * bars, bottom = 390f) { drawPath(BOTTOM, c.text) }
            translate(left = 24f * (1 - eo)) {
                drawPath(E, c.text, alpha = eo, style = Stroke(18f))
                drawPath(O, c.text, alpha = eo, style = Stroke(18f))
            }
        }
    }
}

/** The finished wordmark drawn on an android Canvas (the story image): [width] px wide, top-left at [x], [y]. */
internal fun drawZeoWordmark(cv: android.graphics.Canvas, x: Float, y: Float, width: Float, color: Int) {
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).also { it.color = color }
    val stroke = android.graphics.Paint(fill).also { it.style = android.graphics.Paint.Style.STROKE; it.strokeWidth = 18f }
    val s = width / WIDTH
    cv.save()
    cv.translate(x, y); cv.scale(s, s); cv.translate(0f, -200f)
    for (p in listOf(DIAGONAL, TOP, BOTTOM)) cv.drawPath(p.asAndroidPath(), fill)
    cv.drawPath(E.asAndroidPath(), stroke); cv.drawPath(O.asAndroidPath(), stroke)
    cv.restore()
}

internal const val ZEO_ASPECT = WIDTH / HEIGHT

/** Cold-start splash: Zeo draws itself in, then "by AmaroX". Reduced motion (animations off): a still frame. */
@Composable
fun Splash(onDone: () -> Unit) {
    val c = LocalInox.current
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (ValueAnimator.areAnimatorsEnabled()) {
            t.animateTo(1f, tween(TOTAL.toInt(), easing = LinearEasing))
            delay(350)
        } else {
            t.snapTo(1f)
            delay(600)
        }
        onDone()
    }
    Column(Modifier.fillMaxSize().background(c.bg), Arrangement.Center, Alignment.CenterHorizontally) {
        ZeoWordmark(t.value, Modifier.width(200.dp))
        Spacer(Modifier.height(36.dp))
        Row(Modifier.alpha(phase(t.value, 1000f, 1400f)), verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(R.string.by))
            Spacer(Modifier.width(10.dp))
            Image(painterResource(R.drawable.amx_wordmark), "AmaroX", Modifier.height(18.dp))
        }
    }
}
