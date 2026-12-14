package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FocusRepository
import com.example.data.FocusSessionEntity
import com.example.data.UserWalletEntity
import com.example.ui.FocusUiState
import com.example.ui.formatCredits
import com.example.ui.formatDurationBadge
import com.example.ui.formatTimer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CrimsonViolation
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueDeep
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val durationPresets = listOf(15, 30, 60, 90)

@Composable
fun HomeScreen(
    uiState: FocusUiState,
    wallet: UserWalletEntity,
    recentSessions: List<FocusSessionEntity>,
    onSelectPreset: (Int) -> Unit,
    onSelectCustomMinutes: (Int) -> Unit,
    onStartClick: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissPermissions: () -> Unit,
    onRequestCameraAndContinue: () -> Unit,
    onContinueWithoutCamera: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A1933),
                        ObsidianBg,
                        Color(0xFF04070E)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                HomeHeader(
                    streak = wallet.currentStreak,
                    totalFocusedSeconds = wallet.totalFocusedSeconds,
                    onOpenSettings = onOpenSettings
                )
            }

            item {
                WalletHeroCard(
                    creditsBalance = wallet.creditsBalance,
                    activePassRemainingSeconds = uiState.activePassRemainingSeconds,
                    onOpenWallet = onOpenWallet
                )
            }

            item {
                DurationPickerCard(
                    selectedMinutes = uiState.selectedDurationMinutes,
                    isCustom = uiState.isCustomDuration,
                    onSelectPreset = onSelectPreset,
                    onSelectCustomMinutes = onSelectCustomMinutes
                )
            }

            item {
                StartFocusCtaButton(
                    selectedMinutes = uiState.selectedDurationMinutes,
                    onClick = onStartClick
                )
            }

            item {
                Text(
                    text = "Recent Focus Sessions",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (recentSessions.isEmpty()) {
                item {
                    EmptySessionsCard()
                }
            } else {
                items(recentSessions, key = { it.id }) { session ->
                    SessionHistoryItem(session = session)
                }
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (uiState.showPermissionExplainer) {
        PermissionsExplainerDialog(
            onDismiss = onDismissPermissions,
            onGrantCamera = onRequestCameraAndContinue,
            onContinueFallback = onContinueWithoutCamera
        )
    }
}

@Composable
private fun HomeHeader(
    streak: Int,
    totalFocusedSeconds: Long,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(ElectricBlue, ElectricBlueDeep)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ViewInAr,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "FocusZone",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                val totalMins = totalFocusedSeconds / 60L
                Text(
                    text = if (totalMins > 0) "${totalMins}m focused total" else "Spatial focus timer",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ElevatedSurface,
                border = BorderStroke(
                    1.dp,
                    if (streak > 0) AmberWarning.copy(alpha = 0.5f) else SurfaceStroke
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalFireDepartment,
                        contentDescription = "Focus streak",
                        tint = if (streak > 0) AmberWarning else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "${streak}d",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (streak > 0) TextPrimary else TextSecondary
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = ElevatedSurface,
                border = BorderStroke(1.dp, SurfaceStroke)
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Open Settings",
                        tint = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletHeroCard(
    creditsBalance: Double,
    activePassRemainingSeconds: Int,
    onOpenWallet: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SurfaceStroke),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ElectricBlue.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "SCREEN TIME WALLET",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlueBright
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatCredits(creditsBalance),
                            style = MaterialTheme.typography.displayMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "credits",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                }

                Button(
                    onClick = onOpenWallet,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElevatedSurface,
                        contentColor = CyanAccent
                    ),
                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_wallet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Spend",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (activePassRemainingSeconds > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldSuccess.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Free Scrolling Active",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldSuccess
                            )
                        }
                        Text(
                            text = formatTimer(activePassRemainingSeconds),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }
                }
            } else {
                Text(
                    text = "Earn +${FocusRepository.CREDITS_PER_MINUTE.toInt()} credits/min face-down • 15 credits = 10m scrolling",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun DurationPickerCard(
    selectedMinutes: Int,
    isCustom: Boolean,
    onSelectPreset: (Int) -> Unit,
    onSelectCustomMinutes: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SurfaceStroke),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Session Length",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }
                Text(
                    text = formatDurationBadge(selectedMinutes),
                    style = MaterialTheme.typography.titleMedium,
                    color = CyanAccent
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                durationPresets.forEach { mins ->
                    val selected = !isCustom && selectedMinutes == mins
                    DurationChip(
                        label = formatDurationBadge(mins),
                        selected = selected,
                        testTag = "duration_${mins}m_chip",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectPreset(mins) }
                    )
                }
                DurationChip(
                    label = "Custom",
                    selected = isCustom,
                    testTag = "duration_custom_chip",
                    modifier = Modifier.weight(1.15f),
                    onClick = { onSelectCustomMinutes(selectedMinutes) }
                )
            }

            AnimatedVisibility(
                visible = isCustom,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Custom Duration",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "$selectedMinutes minutes",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricBlueBright
                        )
                    }
                    Slider(
                        value = selectedMinutes.toFloat(),
                        onValueChange = { onSelectCustomMinutes(it.toInt()) },
                        valueRange = 1f..180f,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricBlueBright,
                            activeTrackColor = ElectricBlue,
                            inactiveTrackColor = ElevatedSurface
                        ),
                        modifier = Modifier.testTag("custom_duration_slider")
                    )
                }
            }

            val projectedCredits = selectedMinutes * FocusRepository.CREDITS_PER_MINUTE
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = EmeraldSuccess,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Reward: +${formatCredits(projectedCredits)} credits on completion",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun DurationChip(
    label: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) ElectricBlue else ElevatedSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) ElectricBlueBright else SurfaceStroke
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StartFocusCtaButton(
    selectedMinutes: Int,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = ElectricBlue,
            contentColor = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .testTag("start_focus_button")
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "Start Focus Session • ${formatDurationBadge(selectedMinutes)}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun EmptySessionsCard() {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardSurface.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, SurfaceStroke),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(ElevatedSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ViewInAr,
                    contentDescription = null,
                    tint = ElectricBlueBright
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = "No sessions yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Place a virtual Focus Zone on your desk and put your phone face-down to begin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun SessionHistoryItem(session: FocusSessionEntity) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SurfaceStroke),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (session.completed) Icons.Default.CheckCircle else Icons.Default.Close,
                    contentDescription = null,
                    tint = if (session.completed) EmeraldSuccess else CrimsonViolation,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (session.completed) {
                            "Focused ${formatTimer(session.focusedSeconds)}"
                        } else {
                            "Failed • ${session.violationsCount} violations"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Goal ${formatDurationBadge(session.plannedDurationSeconds / 60)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
            Text(
                text = if (session.completed) "+${formatCredits(session.creditsEarned)} cr" else "0.00 cr",
                style = MaterialTheme.typography.titleMedium,
                color = if (session.completed) EmeraldSuccess else TextMuted
            )
        }
    }
}

@Composable
private fun PermissionsExplainerDialog(
    onDismiss: () -> Unit,
    onGrantCamera: () -> Unit,
    onContinueFallback: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = "Camera & Motion Setup",
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "FocusZone uses your device sensors locally on-device so you stay distraction-free:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Rear Camera lets you place your 3D Focus Zone on your desk and confirms darkness when placed down.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.Sensors,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Motion & Orientation Sensors detect face-down placement and warn you if your phone is picked up.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onGrantCamera,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier.testTag("grant_permissions_button")
            ) {
                Text("Allow Camera & Start")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onContinueFallback) {
                    Text("No Camera", color = TextSecondary)
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = TextMuted)
                }
            }
        }
    )
}
