package com.example.ui.i18n

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.example.data.local.AppColorTheme
import com.example.data.local.AppLanguage
import com.example.data.local.FocusHomeTheme
import com.example.data.local.PomodoroPhase
import com.example.service.FocusRuleEvaluator
import java.util.Locale

/**
 * Resolved concrete language for Compose UI (`KOREAN` or `ENGLISH`).
 */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.KOREAN }

/**
 * Locale-configured Android [Resources] matching [LocalAppLanguage], allowing instant
 * in-app language switching for `@StringRes` resources without restarting the Activity.
 */
val LocalLocalizedResources = staticCompositionLocalOf<Resources?> { null }

fun resolveEffectiveLanguage(preference: AppLanguage): AppLanguage = when (preference) {
    AppLanguage.KOREAN -> AppLanguage.KOREAN
    AppLanguage.ENGLISH -> AppLanguage.ENGLISH
    AppLanguage.SYSTEM -> {
        val sysLang = Locale.getDefault().language.lowercase(Locale.ROOT)
        if (sysLang == "ko") AppLanguage.KOREAN else AppLanguage.ENGLISH
    }
}

@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val effective = resolveEffectiveLanguage(language)
    val localizedResources = remember(context, effective) {
        val targetLocale = if (effective == AppLanguage.ENGLISH) Locale.ENGLISH else Locale.KOREA
        val config = Configuration(context.resources.configuration).apply {
            setLocale(targetLocale)
        }
        runCatching {
            context.createConfigurationContext(config).resources
        }.getOrElse { context.resources }
    }

    CompositionLocalProvider(
        LocalAppLanguage provides effective,
        LocalLocalizedResources provides localizedResources,
        content = content
    )
}

@Composable
fun isEnglishUi(): Boolean = LocalAppLanguage.current == AppLanguage.ENGLISH

@Composable
fun tr(ko: String, en: String): String =
    if (LocalAppLanguage.current == AppLanguage.ENGLISH) en else ko

@Composable
fun lStr(@StringRes id: Int): String {
    val res = LocalLocalizedResources.current ?: LocalContext.current.resources
    return res.getString(id)
}

@Composable
fun AppColorTheme.localizedName(): String =
    if (isEnglishUi()) enDisplayName else displayName

@Composable
fun AppColorTheme.localizedShortName(): String =
    if (isEnglishUi()) enDisplayName.substringBefore(" ") else displayName.substringBefore(" ")

@Composable
fun FocusHomeTheme.localizedName(): String =
    if (isEnglishUi()) enDisplayName else displayName

@Composable
fun PomodoroPhase.localizedName(): String =
    if (isEnglishUi()) enDisplayName else displayName

fun formatDurationLocalized(durationMillis: Long, isEnglish: Boolean): String {
    if (!isEnglish) return FocusRuleEvaluator.formatKoreanDuration(durationMillis)
    val totalMinutes = (durationMillis / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        minutes > 0 -> "${minutes}m"
        durationMillis > 0 -> "<1m"
        else -> "0m"
    }
}
