package dev.amarox.zeo.ui

import androidx.core.net.toUri
import android.widget.Toast
import android.os.Build
import android.content.Intent
import android.content.ClipboardManager
import android.content.ClipData
import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import dev.amarox.zeo.R

private const val PREFS = "zeo"
private const val THEME_KEY = "theme"

fun savedNightMode(context: Context) =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(THEME_KEY, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val c = LocalInox.current
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    var nightMode by remember { mutableStateOf(savedNightMode(context)) }
    var language by remember { mutableStateOf(AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')) }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(R.drawable.ic_back, stringResource(R.string.back), onBack)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings), color = c.text, style = Type.h2)
        }

        SectionLabel(R.string.appearance)
        Segmented(
            listOf(
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM to stringResource(R.string.theme_system),
                AppCompatDelegate.MODE_NIGHT_NO to stringResource(R.string.theme_light),
                AppCompatDelegate.MODE_NIGHT_YES to stringResource(R.string.theme_dark),
            ),
            nightMode,
        ) { mode ->
            nightMode = mode
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt(THEME_KEY, mode) }
            AppCompatDelegate.setDefaultNightMode(mode)
        }

        SectionLabel(R.string.design)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Design.entries.forEach { d -> DesignRow(d, d == design) { Design.save(context, d) } }
        }

        SectionLabel(R.string.language)
        Segmented(
            listOf("" to stringResource(R.string.theme_system), "en" to stringResource(R.string.lang_en), "es" to stringResource(R.string.lang_es)),
            language,
        ) { tag -> language = tag; AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) }

        SectionLabel(R.string.features)
        val titles = stringArrayResource(R.array.feature_titles)
        val bodies = stringArrayResource(R.array.feature_bodies)
        Column(Modifier.fillMaxWidth().panel().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            titles.zip(bodies).forEach { (t, b) ->
                Column {
                    Text(t, color = c.text, style = Type.title)
                    Spacer(Modifier.height(2.dp))
                    Text(b, color = c.muted, style = Type.sub)
                }
            }
        }

        SectionLabel(R.string.feedback)
        Column(Modifier.fillMaxWidth().panel().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.feedback_body), color = c.muted, style = Type.sub)
            Spacer(Modifier.height(4.dp))
            val noApp = stringResource(R.string.no_email_app)
            listOf(
                Triple(R.string.suggest_feature, R.string.mail_feature_subject, R.string.mail_feature_body),
                Triple(R.string.report_bug, R.string.mail_bug_subject, R.string.mail_bug_body),
            ).forEach { (label, subject, body) ->
                val sub = stringResource(subject)
                val text = stringResource(body)
                Act(stringResource(label), { mail(context, sub, text, noApp) }, Modifier.fillMaxWidth(), outlined = true)
            }
        }

        SectionLabel(R.string.about)
        Column(Modifier.fillMaxWidth().panel().padding(20.dp)) {
            ZeoWordmark(1f, Modifier.width(72.dp))
            Spacer(Modifier.height(12.dp))
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
            Label(stringResource(R.string.version, version))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.about_body), color = c.muted, style = Type.sub)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(stringResource(R.string.by))
                Spacer(Modifier.width(8.dp))
                Image(painterResource(R.drawable.amx_wordmark), "AmaroX", Modifier.height(14.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private const val FEEDBACK_EMAIL = "alan@amarox.dev"

/** Opens the email app to write to Zeo's author, with the app version and phone model below the message. */
private fun mail(context: Context, subject: String, body: String, noApp: String) {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    val details = "\n—\nZeo $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}"
    val intent = Intent(Intent.ACTION_SENDTO, "mailto:$FEEDBACK_EMAIL".toUri())
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL)).putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body + details)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("email", FEEDBACK_EMAIL))
        Toast.makeText(context, noApp, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun SectionLabel(text: Int) = Label(stringResource(text), Modifier.padding(top = 28.dp, bottom = 10.dp, start = 4.dp))

/** Bordered row of options; the chosen one is raised with a steel border. */
@Composable
private fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val c = LocalInox.current
    Row(Modifier.fillMaxWidth().panel().padding(4.dp).selectableGroup()) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(BrandShape)
                    .then(if (on) Modifier.panel(color = c.raised, border = c.steel, pressed = true) else Modifier)
                    .selectable(on, role = Role.RadioButton) { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) c.text else c.muted, style = Type.sub) }
        }
    }
}

/** One design to pick: its name in its own headline font, and its colors for the current light / dark mode. */
@Composable
private fun DesignRow(d: Design, on: Boolean, onSelect: () -> Unit) {
    val c = LocalInox.current
    val p = if (isSystemInDarkTheme()) d.dark else d.light
    Row(
        Modifier.fillMaxWidth().height(64.dp).panel(color = if (on) c.raised else c.surface, border = if (on) c.steel else c.line, pressed = on)
            .clip(BrandShape).selectable(on, role = Role.RadioButton, onClick = onSelect).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(d.radius)).background(p.bg).border(1.dp, p.line, RoundedCornerShape(d.radius)), contentAlignment = Alignment.Center) {
            Text("Aa", color = p.text, style = Type.sub.copy(fontFamily = d.head))
        }
        Spacer(Modifier.width(12.dp))
        Text(stringResource(d.label), Modifier.weight(1f), c.text, style = Type.title.copy(fontFamily = d.head))
        listOf(p.surface, p.steel, p.accent).forEach { Box(Modifier.padding(start = 6.dp).size(16.dp).clip(CircleShape).background(it).border(1.dp, c.line, CircleShape)) }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(20.dp).border(2.dp, if (on) c.text else c.steel, CircleShape).padding(5.dp)) {
            if (on) Box(Modifier.fillMaxSize().background(c.text, CircleShape))
        }
    }
}

@Composable
fun PermissionScreen(denied: Boolean, onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    val c = LocalInox.current
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        ZeoWordmark(1f, Modifier.width(160.dp))
        Spacer(Modifier.height(48.dp))
        Text(stringResource(R.string.permission_title), color = c.text, style = Type.h2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.permission_body), color = c.muted, style = Type.body, textAlign = TextAlign.Center)
        Spacer(Modifier.height(40.dp))
        // the screen's one crema element
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(BrandShape).background(c.accent)
                .clickable(role = Role.Button, onClick = if (denied) onOpenSettings else onRequest),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(if (denied) R.string.open_settings else R.string.grant), color = c.onAccent, style = Type.title) }
    }
}
