package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.SystemPermissionStatus

/**
 * Interactive step-by-step system permission prompt displayed automatically when
 * FocusBlock needs Android system permissions to detect and overlay-block apps.
 */
@Composable
fun PermissionSetupDialog(
    status: SystemPermissionStatus,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlayPermissionSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
    onTestOverlayNow: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (status.canBlockReliably) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                contentDescription = null,
                tint = if (status.canBlockReliably) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (status.canBlockReliably) {
                    "차단 권한 준비 완료"
                } else {
                    "앱 차단을 위해 권한을 허용해 주세요"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "최신 안드로이드(14~16)에서는 아래 필수 2가지 권한을 켜야 다른 앱이 열릴 때 즉시 차단막을 띄울 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                PermissionDialogRow(
                    icon = Icons.Rounded.BarChart,
                    badge = "필수 1",
                    title = "사용 정보 접근 허용",
                    description = "실행 중인 앱을 실시간으로 감지합니다.",
                    granted = status.usageAccessGranted,
                    actionLabel = "허용하기",
                    testTag = "dialog_perm_usage_button",
                    onClick = onOpenUsageAccessSettings
                )

                PermissionDialogRow(
                    icon = Icons.Rounded.Layers,
                    badge = "필수 2",
                    title = "다른 앱 위에 표시",
                    description = "차단된 앱이 열리면 즉시 차단 화면으로 덮어씁니다.",
                    granted = status.overlayGranted,
                    actionLabel = "허용하기",
                    testTag = "dialog_perm_overlay_button",
                    onClick = onOpenOverlayPermissionSettings
                )

                PermissionDialogRow(
                    icon = Icons.Rounded.NotificationsActive,
                    badge = "권장",
                    title = "알림 권한 허용",
                    description = "백그라운드 감시 유지 및 차단 알림을 표시합니다.",
                    granted = status.notificationsGranted,
                    actionLabel = "허용하기",
                    testTag = "dialog_perm_notif_button",
                    onClick = onRequestNotificationPermission
                )

                PermissionDialogRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    badge = "속도 강화",
                    title = "접근성 서비스 (선택)",
                    description = if (status.accessibilityServiceConnected) {
                        "초고속 감지 및 즉시 홈 복귀가 활성화되었습니다."
                    } else {
                        "켜면 더 빠르게 차단합니다. 스위치가 막혀 있으면 아래 '앱 정보' → ⋮ → 제한된 설정 허용을 눌러 주세요."
                    },
                    granted = status.accessibilityServiceConnected,
                    actionLabel = "설정 열기",
                    testTag = "dialog_perm_accessibility_button",
                    onClick = onOpenAccessibilitySettings
                )

                if (!status.accessibilityServiceConnected) {
                    OutlinedButton(
                        onClick = onOpenAppDetailsSettings,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_open_app_details_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsApplications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("제한된 설정 해제 (앱 정보 열기)")
                    }
                }

                if (status.canBlockReliably) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Button(
                        onClick = {
                            onDismiss()
                            onTestOverlayNow()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_test_overlay_button")
                    ) {
                        Text("차단막 정상 작동 즉시 테스트")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dialog_perm_close_button")
            ) {
                Text(if (status.canBlockReliably) "완료" else "나중에")
            }
        }
    )
}

@Composable
private fun PermissionDialogRow(
    icon: ImageVector,
    badge: String,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = if (granted) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "[$badge] $title",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (granted) {
                Text(
                    text = "허용됨",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Button(
                    onClick = onClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
