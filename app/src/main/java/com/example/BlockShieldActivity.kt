package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppPreferencesEntity
import com.example.service.FocusRuleEvaluator
import com.example.ui.i18n.ProvideAppLanguage
import com.example.ui.theme.FocusBlockTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MintAccent
import kotlinx.coroutines.delay

class BlockShieldActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val blockedAppName = intent.getStringExtra(EXTRA_APP_NAME) ?: "선택한 앱"
        val ruleName = intent.getStringExtra(EXTRA_RULE_NAME) ?: "빠른 차단"
        val detailText = intent.getStringExtra(EXTRA_DETAIL_TEXT)
            ?: "설정한 집중 시간이 끝날 때까지 잠시 쉬어가세요"
        val initialRemaining = intent.getLongExtra(EXTRA_REMAINING_MILLIS, 0L)
        val mindfulPause = intent.getBooleanExtra(EXTRA_MINDFUL_PAUSE, false)
        val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
        val app = applicationContext as FocusBlockApp

        setContent {
            val prefs by app.repository.appPreferences.collectAsStateWithLifecycle(
                initialValue = AppPreferencesEntity()
            )
            ProvideAppLanguage(language = prefs.parsedLanguage) {
                FocusBlockTheme(
                    darkTheme = true,
                    colorTheme = prefs.parsedColorTheme
                ) {
                    BackHandler {
                        navigateHomeOrClose(isPreview)
                    }
                    BlockShieldScreen(
                        blockedAppName = blockedAppName,
                        ruleName = ruleName,
                        detailText = detailText,
                        initialRemainingMillis = initialRemaining,
                        enforceMindfulPause = mindfulPause,
                        isPreview = isPreview,
                        onGoHome = { navigateHomeOrClose(isPreview) },
                        onOpenFocusBlock = {
                            val openIntent = Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                            runCatching { startActivity(openIntent) }
                            finish()
                        }
                    )
                }
            }
        }
    }

    private fun navigateHomeOrClose(isPreview: Boolean) {
        if (!isPreview) {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching { startActivity(homeIntent) }
        }
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_RULE_NAME = "extra_rule_name"
        const val EXTRA_DETAIL_TEXT = "extra_detail_text"
        const val EXTRA_REMAINING_MILLIS = "extra_remaining_millis"
        const val EXTRA_MINDFUL_PAUSE = "extra_mindful_pause"
        const val EXTRA_IS_PREVIEW = "extra_is_preview"
    }
}

@Composable
private fun BlockShieldScreen(
    blockedAppName: String,
    ruleName: String,
    detailText: String,
    initialRemainingMillis: Long,
    enforceMindfulPause: Boolean,
    isPreview: Boolean,
    onGoHome: () -> Unit,
    onOpenFocusBlock: () -> Unit
) {
    var remainingMs by remember(initialRemainingMillis) { mutableLongStateOf(initialRemainingMillis) }
    var pauseSecondsLeft by remember(enforceMindfulPause) {
        mutableIntStateOf(if (enforceMindfulPause) 10 else 0)
    }

    LaunchedEffect(Unit) {
        while (remainingMs > 0L || pauseSecondsLeft > 0) {
            delay(1000L)
            if (remainingMs > 0L) remainingMs = (remainingMs - 1000L).coerceAtLeast(0L)
            if (pauseSecondsLeft > 0) pauseSecondsLeft -= 1
        }
    }

    val quotes = remember {
        listOf(
            "짧은 유혹을 넘기면 깊은 몰입이 찾아옵니다.",
            "지금의 30분이 오늘의 가장 큰 성과를 만듭니다.",
            "잠시 휴대폰을 내려두고 숨을 깊게 들이마셔 보세요."
        )
    }
    val quote = remember(blockedAppName) {
        quotes[(blockedAppName.hashCode().and(0x7fffffff)) % quotes.size]
    }

    val shieldBg = MaterialTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(shieldBg)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_focus_shield_banner_1797210964887),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.42f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            shieldBg.copy(alpha = 0.65f),
                            shieldBg.copy(alpha = 0.92f),
                            shieldBg
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Shield Pill
            Surface(
                color = MintAccent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    width = 1.dp,
                    color = MintAccent.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MintAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.shield_badge),
                        style = MaterialTheme.typography.labelLarge,
                        color = MintAccent
                    )
                }
            }

            // Center Focus Message
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                    MintAccent.copy(alpha = 0.25f)
                                )
                            )
                        )
                        .border(1.5.dp, MintAccent.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }

                Text(
                    text = "${blockedAppName} 차단됨",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.shield_headline),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )

                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "적용 규칙 · $ruleName",
                            style = MaterialTheme.typography.labelLarge,
                            color = MintAccent
                        )
                        if (remainingMs > 0L) {
                            Text(
                                text = FocusRuleEvaluator.formatDurationHms(remainingMs),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
                            )
                        }
                        Text(
                            text = detailText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Text(
                    text = "“$quote”",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.68f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                if (isPreview) {
                    Text(
                        text = stringResource(R.string.shield_preview_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MintAccent.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            // Bottom Actions
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onGoHome,
                    enabled = pauseSecondsLeft == 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("shield_go_home_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = if (pauseSecondsLeft > 0) {
                            "심호흡 대기 중 (${pauseSecondsLeft}초)"
                        } else {
                            stringResource(R.string.shield_back_home)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = onOpenFocusBlock,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("shield_open_app_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.shield_open_app),
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}
