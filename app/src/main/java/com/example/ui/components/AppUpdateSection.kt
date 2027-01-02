package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.i18n.lStr
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.update.AppUpdateMetadata
import com.example.update.AppUpdateUiState

@Composable
fun AppUpdateCard(
    updateState: AppUpdateUiState,
    onSaveMetadataUrl: (String) -> Unit,
    onCheckNow: () -> Unit,
    onStartDownload: () -> Unit,
    onInstallPendingApk: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var urlInput by rememberSaveable { mutableStateOf(updateState.metadataUrl) }
    var showUrlEditor by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(updateState.metadataUrl) {
        if (urlInput.isBlank() && updateState.metadataUrl.isNotBlank()) {
            urlInput = updateState.metadataUrl
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = lStr(R.string.update_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "v${updateState.currentVersionName} (${updateState.currentVersionCode})",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    TextButton(
                        onClick = { showUrlEditor = !showUrlEditor },
                        modifier = Modifier.testTag("update_toggle_url_button")
                    ) {
                        Text(
                            text = tr("URL", "URL"),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            if (showUrlEditor) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(lStr(R.string.update_url_label)) },
                    placeholder = { Text(lStr(R.string.update_url_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_metadata_url_input")
                )
            }

            Button(
                onClick = {
                    if (urlInput.trim() != updateState.metadataUrl) {
                        onSaveMetadataUrl(urlInput)
                    }
                    onCheckNow()
                },
                enabled = !updateState.isChecking,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("update_check_button")
            ) {
                if (updateState.isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(
                        text = lStr(R.string.update_check_now),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Available update banner
            val available = updateState.availableUpdate
            if (available != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = tr(
                                "새 버전 v${available.versionName} (${available.versionCode})",
                                "New version v${available.versionName} (${available.versionCode})"
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = onStartDownload,
                            enabled = !updateState.isDownloading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (updateState.isDownloading) {
                                    tr("다운로드 중...", "Downloading...")
                                } else {
                                    lStr(R.string.update_download_install)
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Ready-to-install verified APK banner
            if (!updateState.pendingVerifiedApkPath.isNullOrBlank()) {
                Button(
                    onClick = onInstallPendingApk,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("update_install_pending_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.InstallMobile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("업데이트 설치", "Install Update"), fontWeight = FontWeight.Bold)
                }
            }

            // Android 13+ notification permission warning
            if (!updateState.hasNotificationPermission) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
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
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = tr("업데이트 알림 권한 필요", "Notification permission required"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier.testTag("update_request_notif_perm_button")
                        ) {
                            Text(tr("허용", "Allow"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Android 8.0+ unknown app sources permission warning
            if (!updateState.canInstallPackages) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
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
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = tr("'알 수 없는 앱 설치' 권한 필요", "Install unknown apps permission needed"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenUnknownSourcesSettings,
                            modifier = Modifier.testTag("update_open_install_perm_button")
                        ) {
                            Text(tr("설정", "Settings"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (!updateState.statusMessage.isNullOrBlank()) {
                Text(
                    text = updateState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun InstallPermissionRequiredDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = tr("앱 설치 권한 필요", "Install Permission Needed"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = tr(
                    "설정에서 '이 출처 허용'을 켠 뒤 다시 시도하세요.",
                    "Enable 'Allow from this source' in Settings to install the update."
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("install_perm_dialog_confirm")
            ) {
                Text(lStr(R.string.update_grant_install_perm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("install_perm_dialog_dismiss")
            ) {
                Text(tr("나중에", "Later"))
            }
        }
    )
}

@Composable
fun UpdateAvailableDialog(
    currentVersionName: String,
    metadata: AppUpdateMetadata,
    onDownloadNow: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = tr("새 버전 v${metadata.versionName}", "Update Available (v${metadata.versionName})"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = tr(
                    "v$currentVersionName → v${metadata.versionName} (${metadata.versionCode})",
                    "v$currentVersionName → v${metadata.versionName} (${metadata.versionCode})"
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onDownloadNow,
                modifier = Modifier.testTag("update_dialog_confirm_download")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("업데이트", "Update"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("update_dialog_dismiss")
            ) {
                Text(tr("나중에", "Later"))
            }
        }
    )
}
