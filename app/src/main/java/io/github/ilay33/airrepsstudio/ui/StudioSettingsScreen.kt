package io.github.ilay33.airrepsstudio.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ilay33.airrepsstudio.studioUpdater
import java.util.Locale

internal enum class StudioLanguage(val tag: String, val title: String) {
    SYSTEM("", "System default"), ENGLISH("en", "English"), CHINESE("zh", "简体中文"),
    SPANISH("es", "Español"), ITALIAN("it", "Italiano"), RUSSIAN("ru", "Русский"),
    VIETNAMESE("vi", "Tiếng Việt"), GERMAN("de", "Deutsch"), HEBREW("he", "עברית");

    companion object {
        private const val PREFS = "ui"
        private const val KEY = "studio.language"
        fun current(context: Context): StudioLanguage = runCatching {
            valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, SYSTEM.name) ?: SYSTEM.name)
        }.getOrDefault(SYSTEM)

        fun apply(context: Context, language: StudioLanguage) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit { putString(KEY, language.name) }
            if (Build.VERSION.SDK_INT >= 33) {
                context.getSystemService(android.app.LocaleManager::class.java).applicationLocales =
                    LocaleList.forLanguageTags(language.tag)
            }
        }

        fun wrap(context: Context): Context {
            if (Build.VERSION.SDK_INT >= 33) return context
            val language = current(context)
            if (language == SYSTEM) return context
            val configuration = Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language.tag))
                setLocales(LocaleList.forLanguageTags(language.tag))
            }
            return context.createConfigurationContext(configuration)
        }
    }
}

@Composable
internal fun StudioSettingsScreen(model: io.github.ilay33.airrepsstudio.AppModel? = null, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    var language by remember { mutableStateOf(StudioLanguage.current(context)) }
    val appearance by Appearance.mode.collectAsState()
    val use3D by Appearance.use3D.collectAsState() 
    // Opening Settings checks for an app update too (launch already checks daily).
    LaunchedEffect(Unit) { context.studioUpdater.checkOnSettingsOpen() }

    Column(Modifier.fillMaxSize().background(StudioDesign.background)) {
        BackTopBar(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.tab_settings), onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
                .padding(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsSection(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.language), Icons.Rounded.Language) {
                Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.panel_studio_language_choose),
                    color = StudioDesign.secondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                StudioLanguage.entries.forEach { option ->
                    SettingsOption(option.title, language == option, "Set app language to ${option.title}") {
                        language = option
                        StudioLanguage.apply(context, option)
                        if (Build.VERSION.SDK_INT < 33) activity?.recreate()
                    }
                }
            }

            SettingsSection(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.appearance), Icons.Rounded.Palette) {
                Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.panel_studio_appearance_detail),
                    color = StudioDesign.secondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                listOf(
                    AppearanceMode.SYSTEM to androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.mode_system),
                    AppearanceMode.DARK to androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.mode_dark),
                    AppearanceMode.LIGHT to androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.mode_light),
                ).forEach { (option, label) ->
                    SettingsOption(label, appearance == option, "Use $label appearance") { Appearance.setMode(option) }
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.appearance_3d),
                            color = Color.White, fontSize = 15.sp)
                        Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.appearance_3d_footer),
                            color = StudioDesign.secondary, fontSize = 13.sp)
                    }
                    StudioLiquidToggle(use3D, Appearance::setUse3D)
                }
            }

            SettingsSection(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.section_updates), Icons.Rounded.SystemUpdate) {
                UpdateSection(title = false)
            }

            SettingsSection(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.panel_studio_about_licenses), Icons.AutoMirrored.Rounded.OpenInNew) {
                Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.panel_studio_about_body),
                    color = StudioDesign.secondary, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                LicenseRow(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.panel_studio_license_flyeq), "GPL-3.0", "https://github.com/janhurn9400/FlyEQ", context)
                LicenseRow(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.panel_studio_license_studio), "MIT", "https://github.com/airpodsreplicas/airreps-studio", context)
                LicenseRow(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.panel_studio_license_ios), "GPL-3.0", "https://github.com/wa019a/AirReps-iOS", context)
                Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.panel_studio_about_credits),
                    color = StudioDesign.secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = StudioDesign.secondary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
        StudioGlassSurface(Modifier.fillMaxWidth().heightIn(min = 60.dp), RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Icon(icon, null, tint = StudioDesign.accent)
                    Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                content()
            }
        }
    }
}

@Composable
private fun SettingsOption(label: String, selected: Boolean, description: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Rounded.Check, description, tint = StudioDesign.accent)
    }
}

@Composable
private fun LicenseRow(title: String, license: String, url: String, context: Context) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, url.toUri())) }
        }.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(license, color = StudioDesign.secondary, fontSize = 12.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open $title repository", tint = StudioDesign.accent)
    }
}
