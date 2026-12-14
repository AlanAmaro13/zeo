package dev.amarox.zeo.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import coil3.compose.AsyncImage
import dev.amarox.zeo.R
import dev.amarox.zeo.SongCoverFetcher

/** One color set. Named after the AmaroX Inox v3 tokens (personalBranding/brand/visual/tokens.css); the other designs fill the same slots. */
data class Inox(
    val bg: Color, val surface: Color, val raised: Color, val line: Color,
    val text: Color, val muted: Color, val steel: Color, val accent: Color, val onAccent: Color,
)

private fun inox(vararg c: Long) = Inox(Color(c[0]), Color(c[1]), Color(c[2]), Color(c[3]), Color(c[4]), Color(c[5]), Color(c[6]), Color(c[7]), Color(c[8]))

private fun inter(w: Int) = Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
private val Inter = FontFamily(inter(400), inter(500), inter(600))
private val Mono = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))))
private fun quick(w: Int) = Font(R.font.quicksand, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
private val Quicksand = FontFamily(quick(500), quick(600), quick(700))

/**
 * A look the user can pick in Settings. [neu] swaps borders for soft double shadows (neumorphism).
 * Body fonts are tuned per family: Quicksand reads light, so it runs one weight heavier.
 */
enum class Design(
    val label: Int, val dark: Inox, val light: Inox, val radius: Dp,
    val head: FontFamily, val body: FontFamily, val mono: FontFamily, val neu: Boolean = false,
) {
    INOX(R.string.design_inox,
        inox(0xFF0E0E10, 0xFF161619, 0xFF1A1A1D, 0xFF2A2A2E, 0xFFEDEBE6, 0xFF9A9B9F, 0xFFA9ABAE, 0xFFC29468, 0xFF121214),
        inox(0xFFEEECE7, 0xFFF7F6F2, 0xFFFFFFFF, 0xFFD3D1CB, 0xFF121214, 0xFF5B5C60, 0xFF66686C, 0xFF8A5A33, 0xFFFFFFFF),
        4.dp, Inter, Inter, Mono),
    NEU(R.string.design_neu,
        inox(0xFF262A31, 0xFF262A31, 0xFF2B2F37, 0xFF353A44, 0xFFE4E7EC, 0xFF9AA1AD, 0xFFB4BBC7, 0xFF8C96FF, 0xFF15171C),
        inox(0xFFE4E8EE, 0xFFE4E8EE, 0xFFEBEEF3, 0xFFD0D6DF, 0xFF2E3440, 0xFF5F6775, 0xFF586274, 0xFF5B66E0, 0xFFFFFFFF),
        16.dp, Inter, Inter, Mono, neu = true),
    GIRLIE(R.string.design_girlie,
        inox(0xFF1F1420, 0xFF2A1A2C, 0xFF33203A, 0xFF4A2E4F, 0xFFFBE4F0, 0xFFCDA6BE, 0xFFF2A0C8, 0xFFF48FBF, 0xFF2A1020),
        inox(0xFFFFF0F5, 0xFFFFE4EE, 0xFFFFFFFF, 0xFFF3C6D8, 0xFF4A2338, 0xFF85506B, 0xFFB8457E, 0xFFD94C8F, 0xFFFFFFFF),
        20.dp, Quicksand, Quicksand, Quicksand),
    CODE(R.string.design_code,
        inox(0xFF0B0F0C, 0xFF111712, 0xFF151C16, 0xFF24322A, 0xFFC8F7C5, 0xFF7FA184, 0xFF7CE38B, 0xFF39FF88, 0xFF04110A),
        inox(0xFFF4F7F2, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFC5D3C4, 0xFF102015, 0xFF4A6150, 0xFF1F7A3A, 0xFF1F7A3A, 0xFFFFFFFF),
        0.dp, Mono, Mono, Mono),
    RETRO(R.string.design_retro,
        inox(0xFF1C1510, 0xFF251C15, 0xFF2D231A, 0xFF433426, 0xFFF1E4CC, 0xFFB8A386, 0xFFD9A066, 0xFFE07A4A, 0xFF1C1510),
        inox(0xFFF3E9D7, 0xFFEADBC1, 0xFFFBF4E6, 0xFFD3BF9C, 0xFF2B1D12, 0xFF6A5641, 0xFF8A4B2A, 0xFFB5482A, 0xFFFFF8EC),
        6.dp, FontFamily.Serif, Inter, Mono);

    companion object {
        private const val KEY = "design"
        fun load(c: Context) = entries.find { it.name == c.getSharedPreferences("zeo", Context.MODE_PRIVATE).getString(KEY, null) } ?: INOX
        fun save(c: Context, d: Design) { c.getSharedPreferences("zeo", Context.MODE_PRIVATE).edit { putString(KEY, d.name) }; design = d }
    }
}

/** The picked design. Global state, so every screen (and [Type] / [BrandShape]) follows a change at once. */
var design by mutableStateOf(Design.INOX)

/** Destructive actions (delete): a red with 4.5:1+ contrast on every design's background. */
val Danger: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFFE58A7A) else Color(0xFFB3261E)

val LocalInox = staticCompositionLocalOf { Design.INOX.dark }
val BrandShape: Shape get() = RoundedCornerShape(design.radius)

/** Type scale: headline, body and mono-caps label families come from the [design]. */
object Type {
    private val d get() = design
    private val bodyWeight get() = if (d.body == Quicksand) FontWeight.SemiBold else FontWeight.Normal
    val display get() = TextStyle(fontFamily = d.head, fontWeight = FontWeight.Medium, fontSize = 40.sp, letterSpacing = (-0.045).em, lineHeight = 0.98.em)
    val h2 get() = TextStyle(fontFamily = d.head, fontWeight = if (d.head == Inter) FontWeight.Medium else FontWeight.SemiBold, fontSize = 26.sp, letterSpacing = if (d.head == Inter) (-0.04).em else (-0.01).em, lineHeight = 1.1.em)
    val title get() = TextStyle(fontFamily = d.body, fontWeight = bodyWeight, fontSize = 16.sp)
    val body get() = TextStyle(fontFamily = d.body, fontWeight = bodyWeight, fontSize = 16.sp, lineHeight = 1.5.em)
    val sub get() = TextStyle(fontFamily = d.body, fontWeight = bodyWeight, fontSize = 14.sp)
    val label get() = TextStyle(fontFamily = d.mono, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = if (d.mono == Mono) 0.16.em else 0.08.em)
    val lyric get() = TextStyle(fontFamily = d.body, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 1.35.em)
}

@Composable
fun ZeoTheme(content: @Composable () -> Unit) {
    // AppCompat's night mode rewrites the configuration, so this honors the in-app theme choice too.
    val dark = isSystemInDarkTheme()
    val c = if (dark) design.dark else design.light
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        background = c.bg, surface = c.raised, surfaceContainer = c.raised, onBackground = c.text, onSurface = c.text,
        primary = c.steel, onSurfaceVariant = c.muted, outline = c.line,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalInox provides c, LocalContentColor provides c.text, content = content)
    }
}

/**
 * Background of a field, card or tile: a 1dp line border on flat designs, a raised soft
 * double shadow on neumorphism ([pressed] = sunk in, for selected / input wells).
 */
@Composable
fun Modifier.panel(shape: Shape = BrandShape, color: Color = LocalInox.current.surface, border: Color = LocalInox.current.line, pressed: Boolean = false): Modifier {
    if (!design.neu) return border(1.dp, border, shape).background(color, shape)
    val dark = isSystemInDarkTheme()
    val shade = if (dark) Color(0xFF16181D) else Color(0xFFA7B1C2)
    val light = if (dark) Color(0xFF363B45) else Color.White
    return drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path().apply { addOutline(outline) }.asAndroidPath()
        drawIntoCanvas { canvas ->
            val fp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
            val r = 6.dp.toPx()
            // shortcut: shadow layers only draw on Android 9+; on 8.x neumorphism falls back to flat fills.
            if (!pressed) {
                fp.setShadowLayer(r * 1.5f, r, r, shade.toArgb()); canvas.nativeCanvas.drawPath(path, fp)
                fp.setShadowLayer(r * 1.5f, -r, -r, light.toArgb()); canvas.nativeCanvas.drawPath(path, fp)
            }
            fp.clearShadowLayer(); canvas.nativeCanvas.drawPath(path, fp)
        }
    }.then(if (pressed) Modifier.border(1.dp, shade.copy(alpha = 0.5f), shape) else Modifier)
}

/** Mono uppercase label (brand "labels / data"). */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = LocalInox.current.muted) =
    Text(text.uppercase(), modifier, color = color, style = Type.label, maxLines = 1)

/**
 * 48dp round icon button in steel, like the viewer's `.v-btn`. With [on] it is a toggle:
 * the icon turns to text color and gets the small dot, and TalkBack reads it as on/off.
 */
@Composable
fun IconBtn(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, on: Boolean? = null, enabled: Boolean = true, size: Dp = 24.dp) {
    val c = LocalInox.current
    val action = if (on == null) Modifier.clickable(enabled = enabled, role = Role.Button, onClickLabel = null, onClick = onClick)
    else Modifier.toggleable(on, enabled = enabled, role = Role.Switch) { onClick() }
    Box(modifier.size(48.dp).clip(CircleShape).then(action), contentAlignment = Alignment.Center) {
        val tint = when { !enabled -> c.steel.copy(alpha = 0.35f); on == true -> c.text; else -> c.steel }
        Icon(painterResource(icon), label, Modifier.size(size), tint = tint)
        if (on == true) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(4.dp).background(c.text, CircleShape))
    }
}

/** The one crema element of a screen: play / pause. */
@Composable
fun PlayBtn(playing: Boolean, onClick: () -> Unit, size: Dp = 48.dp, label: String? = null) {
    val c = LocalInox.current
    Box(
        Modifier.size(size).panel(CircleShape, c.accent, c.accent).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
            label ?: androidx.compose.ui.res.stringResource(if (playing) R.string.pause else R.string.play),
            Modifier.size(size * 0.5f), tint = c.onAccent,
        )
    }
}

/** Text action in brand mono caps (the viewer's `.act`), optionally outlined. */
@Composable
fun Act(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, outlined: Boolean = false, danger: Boolean = false) {
    val c = LocalInox.current
    Box(
        modifier.defaultMinSize(minHeight = 48.dp).clip(BrandShape)
            .then(if (outlined) Modifier.panel(color = c.raised) else Modifier)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, color = if (danger) Danger else c.steel)
    }
}

/** Square cover, or a placeholder note when the song has none (the viewer's `Cover`). */
@Composable
fun Cover(item: MediaItem?, modifier: Modifier) {
    val c = LocalInox.current
    Box(modifier.panel(border = c.surface).clip(BrandShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_note), null, Modifier.fillMaxSize(0.38f), tint = c.muted)
        // Android 10+: the file's own cover (SongCoverFetcher); older: MediaStore's per-album art
        val model = if (android.os.Build.VERSION.SDK_INT >= 29) item?.mediaId else item?.mediaMetadata?.artworkUri
        if (model != null && model.toString() !in SongCoverFetcher.noCover) AsyncImage(model, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
