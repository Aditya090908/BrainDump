package com.example.braindump.ui.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.components.*
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.rememberBdHaptics
import com.example.braindump.ui.theme.BrainDumpTheme
import com.example.braindump.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeChanged: (ThemeMode) -> Unit,
    onOpenReminders: () -> Unit,
    onOpenAssistant: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val haptics = rememberBdHaptics()
    val system = themeMode == ThemeMode.System
    val dark = themeMode.resolveDark(isSystemInDarkTheme())
    val context = LocalContext.current
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
            Text("Settings", style = t.headline, color = c.textPrimary)
        }
        SectionLabel("Appearance")
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(BdIcons.System, null, Modifier.size(22.dp), c.textSecondary)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Use device theme", style = t.titleSmall, color = c.textPrimary)
                        Text(if (system) "Follows your phone" else "Choose light or dark",
                            style = t.bodySmall, color = c.textSecondary)
                    }
                    Switch(
                        checked = system,
                        onCheckedChange = { follow ->
                            haptics.perform(if (follow) BdHaptic.ToggleOn else BdHaptic.ToggleOff)
                            onThemeChanged(if (follow) ThemeMode.System else if (dark) ThemeMode.Dark else ThemeMode.Light)
                        },
                        modifier = Modifier.semantics { contentDescription = "Use device theme" },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = c.accentDefault,
                            checkedThumbColor = c.bgSolidSurface,
                            uncheckedTrackColor = c.glassFillStrong,
                            uncheckedThumbColor = c.textSecondary,
                            uncheckedBorderColor = c.textTertiary
                        )
                    )
                }
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
                        val active = themeMode == mode
                        val isDark = mode == ThemeMode.Dark
                        GlassSurface(
                            Modifier.weight(1f).semantics { selected = active },
                            shape = RoundedCornerShape(18.dp), level = GlassLevel.Secondary,
                            elevation = 0.dp, role = Role.RadioButton,
                            fill = if (active) c.accentSubtle else null,
                            edgeColor = if (active) c.accentBorder else null,
                            haptic = if (active) null else if (isDark) BdHaptic.ToggleOn else BdHaptic.ToggleOff,
                            onClick = { onThemeChanged(mode) }
                        ) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween) {
                                    Icon(if (isDark) BdIcons.Moon else BdIcons.Sun, null, Modifier.size(22.dp),
                                        if (active) c.accentDefault else c.textSecondary)
                                    if (active) Icon(BdIcons.Check, null, Modifier.size(18.dp), c.accentDefault)
                                }
                                Text(if (isDark) "Dark" else "Light", style = t.labelLarge, color = c.textPrimary)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        SectionLabel("Tools")
        SettingsLink(BdIcons.Bell, "Reminders", "Upcoming alerts and delivery settings", onOpenReminders)
        SettingsLink(BdIcons.Sparkle, "AI Assistant", "Gemma 3 1B · Runs on this device", onOpenAssistant, ai = true)
        Spacer(Modifier.height(2.dp))
        SectionLabel("About")
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
            level = GlassLevel.Secondary, elevation = 0.dp) {
            Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(BdIcons.Pen, null, Modifier.size(22.dp), c.textSecondary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("BrainDump", style = t.titleMedium, color = c.textPrimary)
                    Text("Built with Kotlin and Jetpack Compose", style = t.bodySmall, color = c.textSecondary)
                }
                Text("v$version", style = t.labelMedium, color = c.textTertiary)
            }
        }
    }
}

@Composable
private fun SettingsLink(icon: ImageVector, title: String, detail: String, onOpen: () -> Unit, ai: Boolean = false) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), elevation = 8.dp,
        onClick = onOpen, role = Role.Button) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, Modifier.size(22.dp), if (ai) c.aiDefault else c.accentDefault)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = t.titleMedium, color = c.textPrimary)
                Text(detail, style = t.bodySmall, color = c.textSecondary)
            }
            Icon(BdIcons.Next, null, Modifier.size(18.dp), c.textTertiary)
        }
    }
}
