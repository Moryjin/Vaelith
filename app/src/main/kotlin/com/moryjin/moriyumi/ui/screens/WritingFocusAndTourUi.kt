package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.MoriyumiMotion
import com.moryjin.moriyumi.core.ui.components.tactilePressScale
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme

internal fun formatStopwatch(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) {
        "%02d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

/**
 * Compact live banner shown in the Vault header area displaying today's Daily Word Goal progress,
 * active Streak flame, and 1-tap Strict Focus Writing Timer control.
 */
@Composable
fun DailyGoalAndFocusStrip(
    vm: MoriyumiViewModel,
    onOpenStudioSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MoriyumiTheme.colors
    val gam by vm.gamification.collectAsState()
    val focus by vm.focusSession.collectAsState()
    val todayKey = remember { vm.todayDateKey() }
    val todayWords = gam.wordsWrittenOn(todayKey)
    val goal = gam.dailyWordGoal.coerceAtLeast(50)
    val progress = gam.dailyGoalProgress(todayKey)
    val goalMet = gam.isDailyGoalMet(todayKey)
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = if (reduceMotion) tween(0) else MoriyumiMotion.snappySpring(),
        label = "dailyGoalProgress",
    )
    val stripBg by animateColorAsState(
        targetValue = if (focus.isActive) c.primary.copy(alpha = 0.14f) else c.surface,
        animationSpec = tween(220),
        label = "stripBg",
    )
    val stripBorder by animateColorAsState(
        targetValue = if (focus.isActive) c.primary else c.border,
        animationSpec = tween(220),
        label = "stripBorder",
    )
    val pulseAlpha = if (focus.isActive && !reduceMotion) {
        val inf = rememberInfiniteTransition(label = "focusPulse")
        inf.animateFloat(
            initialValue = 0.72f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "focusPulseAlpha",
        ).value
    } else {
        1f
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = stripBg,
        border = BorderStroke(width = 1.dp, color = stripBorder),
        modifier = modifier
            .fillMaxWidth()
            .tactilePressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpenStudioSheet()
            },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (goalMet) Icons.Rounded.CheckCircle else Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = if (goalMet) c.success else c.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = trf("اليوم: %1\$s / %2\$s كلمة", todayWords, goal),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = c.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (gam.dailyGoalStreak > 0) {
                        AtelierChip(
                            label = trf("السلسلة %1\$s", gam.dailyGoalStreak),
                            containerColor = c.primary.copy(alpha = 0.16f),
                            contentColor = c.primary,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (focus.isActive) c.primary.copy(alpha = pulseAlpha) else c.surfaceTint,
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (focus.isActive) Icons.Rounded.Timer else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = if (focus.isActive) c.onPrimary else c.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (focus.isActive) formatStopwatch(focus.elapsedSeconds) else tr("مؤقت الكتابة"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (focus.isActive) c.onPrimary else c.primary,
                        )
                    }
                }
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = if (goalMet) c.success else c.primary,
                trackColor = c.surfaceElevated,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Full bottom sheet for configuring and operating:
 * 1. Strict Focus Writing Timer + Leave-App Persistent Warnings + Custom Personal Return Message
 * 2. Daily Word Goal + Adaptive Escalation + Writing Streak
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WritingFocusAndGoalSheet(
    vm: MoriyumiViewModel,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val gam by vm.gamification.collectAsState()
    val focus by vm.focusSession.collectAsState()
    val todayKey = remember { vm.todayDateKey() }
    val todayWords = gam.wordsWrittenOn(todayKey)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var graceMinutes by remember(settings.focusLeaveGraceMinutes) { mutableIntStateOf(settings.focusLeaveGraceMinutes) }
    var repeatMinutes by remember(settings.focusRepeatWarningMinutes) { mutableIntStateOf(settings.focusRepeatWarningMinutes) }
    var customMessage by remember(settings.focusCustomReturnMessage) { mutableStateOf(settings.focusCustomReturnMessage) }

    var goalInput by remember(gam.dailyWordGoal) { mutableStateOf(gam.dailyWordGoal.toString()) }
    var autoIncrease by remember(gam.autoIncreaseGoalEnabled) { mutableStateOf(gam.autoIncreaseGoalEnabled) }
    var stepAmount by remember(gam.goalIncreaseStep) { mutableIntStateOf(gam.goalIncreaseStep) }
    var stepDays by remember(gam.goalIncreaseEveryDays) { mutableIntStateOf(gam.goalIncreaseEveryDays) }

    var pendingStartAfterPerm by remember { mutableStateOf(false) }
    var activeSheetTab by remember { mutableIntStateOf(0) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (pendingStartAfterPerm) {
            pendingStartAfterPerm = false
            vm.updateFocusTimerSettings(graceMinutes, repeatMinutes, customMessage)
            vm.startFocusWritingSession()
            if (!granted) {
                Toast.makeText(context, tr("بدأ المؤقت، لكن فعّل إشعارات التطبيق لتصلك تحذيرات المغادرة!"), Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, tr("بدأ مؤقت الكتابة الصارم! لو خرجت سننبهك للعودة."), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun startFocusWithPermissionCheck() {
        vm.updateFocusTimerSettings(graceMinutes, repeatMinutes, customMessage)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingStartAfterPerm = true
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        vm.startFocusWritingSession()
        Toast.makeText(context, tr("بدأ مؤقت الكتابة الصارم — تركيز كامل!"), Toast.LENGTH_SHORT).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        containerColor = c.sheetSurface,
        scrimColor = c.sheetScrim,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            // Calm 2-Tab Segmented Switcher (keeps Focus Timer & Daily Goal uncrowded!)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.background.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        0 to tr("مؤقت الكتابة"),
                        1 to tr("الهدف اليومي"),
                    ).forEach { (idx, label) ->
                        val selected = activeSheetTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) c.primary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { activeSheetTab = idx },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) c.onPrimary else c.muted,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp),
                            )
                        }
                    }
                }
            }

            if (activeSheetTab == 0) {
            // ===== 1. STRICT FOCUS WRITING TIMER =====
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = c.primary)
                Column {
                    Text(
                        text = tr("مؤقت الكتابة الصارم"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.foreground,
                    )
                    Text(
                        text = tr("إذا غادرت التطبيق أثناء الجلسة تصلك تحذيرات متكررة للعودة برسالتك الخاصة"),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            }

            AtelierCard(containerColor = c.background) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = formatStopwatch(focus.elapsedSeconds),
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (focus.isActive) c.primary else c.foreground,
                    )
                    Text(
                        text = if (focus.isActive) {
                            trf("الجلسة نشطة · كتبت +%1\$s كلمة حتى الآن", focus.sessionWordsWritten)
                        } else {
                            tr("اضغط بدء الكتابة لتفعيل المراقبة الذكية ضد التشتت")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (focus.isActive) c.success else c.muted,
                        textAlign = TextAlign.Center,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (focus.isActive) {
                            Button(
                                onClick = {
                                    vm.stopFocusWritingSession()
                                    Toast.makeText(context, tr("تم إيقاف مؤقت الكتابة"), Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("إيقاف جلسة الكتابة"))
                            }
                        } else {
                            Button(
                                onClick = { startFocusWithPermissionCheck() },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("بدء جلسة الكتابة الآن"))
                            }
                        }
                    }
                }
            }

            // Leave grace & repeat interval pickers
            Text(
                text = tr("مهلة التحذير بعد مغادرة التطبيق:"),
                style = MaterialTheme.typography.labelLarge,
                color = c.foreground,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(1, 2, 3, 4, 5).forEach { min ->
                    val selected = graceMinutes == min
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) c.primary else c.background,
                        border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                graceMinutes = min
                                vm.updateFocusTimerSettings(min, repeatMinutes, customMessage)
                            },
                    ) {
                        Text(
                            text = when (min) {
                                1 -> tr("دقيقة واحدة")
                                2 -> tr("دقيقتان")
                                else -> trf("%1\$s دقائق", min)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) c.onPrimary else c.foreground,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Text(
                text = tr("تكرار التحذيرات إذا لم ترجع:"),
                style = MaterialTheme.typography.labelLarge,
                color = c.foreground,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(1, 2, 4).forEach { min ->
                    val selected = repeatMinutes == min
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) c.primary else c.background,
                        border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                repeatMinutes = min
                                vm.updateFocusTimerSettings(graceMinutes, min, customMessage)
                            },
                    ) {
                        Text(
                            text = when (min) {
                                1 -> tr("كل دقيقة")
                                2 -> tr("كل دقيقتين")
                                else -> trf("كل %1\$s دقائق", min)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) c.onPrimary else c.foreground,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Custom return-to-writing message written by the user
            OutlinedTextField(
                value = customMessage,
                onValueChange = { customMessage = it.take(240) },
                label = { Text(tr("رسالتك الشخصية التي تُعيدك للكتابة")) },
                placeholder = { Text(tr("مثال: تذكّر حلمك! ارجع الآن واكتب 50 كلمة فقط…")) },
                minLines = 1,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val quickPrompts = listOf(
                    tr("ارجع لصفحتك الآن!"),
                    tr("5 دقائق كتابة خير من ساعة تصفح!"),
                    tr("حافظ على سلسلتك اليومية!"),
                )
                quickPrompts.forEach { prompt ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surfaceTint,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                customMessage = prompt
                                vm.updateFocusTimerSettings(graceMinutes, repeatMinutes, prompt)
                            },
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.foreground,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    vm.updateFocusTimerSettings(graceMinutes, repeatMinutes, customMessage)
                    Toast.makeText(context, tr("تم حفظ إعدادات مؤقت الكتابة والرسالة!"), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("حفظ إعدادات المؤقت والرسالة"))
            }
            } else {
            // ===== 2. DAILY WORD GOAL + ADAPTIVE ESCALATION + STREAK =====
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = c.primary)
                Column {
                    Text(
                        text = tr("الهدف اليومي للكلمات والسلسلة"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.foreground,
                    )
                    Text(
                        text = tr("حدّد هدفك اليومي واجعله يتطوّر تدريجياً حسب وتيرتك"),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            }

            AtelierCard(containerColor = c.background) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = trf("إنجاز اليوم: %1\$s / %2\$s كلمة", todayWords, gam.dailyWordGoal),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                        )
                        AtelierChip(
                            label = trf("السلسلة: %1\$s يوم", gam.dailyGoalStreak),
                            containerColor = c.primary.copy(alpha = 0.16f),
                            contentColor = c.primary,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { gam.dailyGoalProgress(todayKey) },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                        color = if (gam.isDailyGoalMet(todayKey)) c.success else c.primary,
                        trackColor = c.surfaceElevated,
                        strokeCap = StrokeCap.Round,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(trf("أطول سلسلة: %1\$s يوم", gam.longestDailyGoalStreak), style = MaterialTheme.typography.labelSmall, color = c.muted)
                        Text(trf("إجمالي الأيام المنجزة: %1\$s", gam.totalGoalDaysCompleted), style = MaterialTheme.typography.labelSmall, color = c.muted)
                    }
                }
            }

            Text(tr("اختر هدفك اليومي (كلمة / يوم):"), style = MaterialTheme.typography.labelLarge, color = c.foreground)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(250, 500, 750, 1000, 1500).forEach { preset ->
                    val selected = goalInput.toIntOrNull() == preset
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) c.primary else c.background,
                        border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { goalInput = preset.toString() },
                    ) {
                        Text(
                            text = trf("%1\$s كلمة", preset),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) c.onPrimary else c.foreground,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = goalInput,
                onValueChange = { raw -> goalInput = raw.filter { it.isDigit() }.take(5) },
                label = { Text(tr("عدد الكلمات اليومي المخصّص (50 – 20,000)")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Adaptive Progressive Growth
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = c.secondary)
                    Column {
                        Text(
                            text = tr("التصعيد التدريجي التلقائي للهدف"),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                        )
                        Text(
                            text = tr("ارفع هدفك تلقائياً كلما أتممت فترة متواصلة"),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
                Switch(checked = autoIncrease, onCheckedChange = { autoIncrease = it })
            }

            if (autoIncrease) {
                Text(tr("مقدار الزيادة في كل ترقية:"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(50, 100, 150, 200)) { delta ->
                        val selected = stepAmount == delta
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) c.primary else c.background,
                            border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                            modifier = Modifier.clickable { stepAmount = delta },
                        ) {
                            Text(
                                text = trf("+%1\$s كلمة", delta),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) c.onPrimary else c.foreground,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }

                Text(tr("تُطبّق الزيادة كل:"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(7, 14, 30)) { days ->
                        val selected = stepDays == days
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) c.primary else c.background,
                            border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                            modifier = Modifier.clickable { stepDays = days },
                        ) {
                            Text(
                                text = trf("كل %1\$s يوم منجز", days),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) c.onPrimary else c.foreground,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val parsedGoal = (goalInput.toIntOrNull() ?: 500).coerceIn(50, 20_000)
                    goalInput = parsedGoal.toString()
                    vm.updateDailyGoalSettings(
                        dailyWordGoal = parsedGoal,
                        autoIncreaseEnabled = autoIncrease,
                        increaseStep = stepAmount,
                        increaseEveryDays = stepDays,
                    )
                    vm.updateFocusTimerSettings(graceMinutes, repeatMinutes, customMessage)
                    Toast.makeText(context, trf("تم حفظ هدفك اليومي (%1\$s كلمة) بنجاح!", parsedGoal), Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("حفظ الهدف اليومي والإعدادات"))
            }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

private data class TourStepSpec(
    val badge: String,
    val title: String,
    val body: String,
    val bullets: List<String>,
    val icon: ImageVector,
)

/**
 * First-Launch Interactive Guided Tour Assistant (re-playable anytime from Settings).
 * Lets new users discover Moriyumi's core superpowers AND configure their Daily Word Goal
 * + Personal Return-to-Writing Message right inside the guided tour.
 */
@Composable
fun OnboardingTourAssistantOverlay(
    vm: MoriyumiViewModel,
    onFinishTour: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val gam by vm.gamification.collectAsState()
    val settings by vm.settings.collectAsState()

    var stepIndex by remember { mutableIntStateOf(0) }
    var selectedGoal by remember(gam.dailyWordGoal) { mutableIntStateOf(gam.dailyWordGoal.coerceIn(250, 1500)) }
    var personalMsg by remember(settings.focusCustomReturnMessage) { mutableStateOf(settings.focusCustomReturnMessage) }

    val steps = remember {
        listOf(
            TourStepSpec(
                badge = tr("مساعد فاليث · 1 / 5"),
                title = tr("أهلاً بك في خزنتك المعرفية الخاصة!"),
                body = tr("أنا مساعدك الشخصي في فاليث (VÆLITH) — سآخذك في جولة سريعة لتبدأ بأقوى انطلاقة ممكنة."),
                bullets = listOf(
                    tr("محلي 100% بلا إنترنت ولا تتبّع — ملاحظاتك ملكك وحدك"),
                    tr("اربط أفكارك بـ [[الروابط المعرفية]] و #الوسوم الفورية"),
                    tr("استخرج أي ملاحظة بضغطة واحدة إلى PDF أو Word أو TXT أو MD"),
                ),
                icon = Icons.Rounded.AutoAwesome,
            ),
            TourStepSpec(
                badge = tr("غابة الأفكار · 2 / 5"),
                title = tr("ازرع بذرة فكرة وراقبها تزهر شجرة!"),
                body = tr("في تبويب «الشجرة»، كل فكرة تبدأ ببذرة واحدة ثم تنمو شتلة وتتفرّع إلى أغصان وملاحظات مرتبطة."),
                bullets = listOf(
                    tr("الشتلة تتوقف بانتظارك حتى تفرّع منها غصنين على الأقل"),
                    tr("أكمل 500 كلمة متماسكة لتحصل على الإزهار الفضّي (+300 XP)"),
                    tr("أو 1,000+ كلمة لتحصل على الشجرة الذهبية الأسطورية (+650 XP + ملصق نادر)"),
                ),
                icon = Icons.Rounded.Park,
            ),
            TourStepSpec(
                badge = tr("الخطاطات والكوكب 3D · 3 / 5"),
                title = tr("ارسم خطاطاتك واستكشف كوكب أفكارك!"),
                body = tr("حوّل أفكارك إلى مخططات بصرية قابلة للتحريك، واستعرض روابط خزنتك على كوكب ثلاثي الأبعاد."),
                bullets = listOf(
                    tr("استوديو خطاطات بـ 5 أشكال هندسية وأسهم مُعنونة وتصدير PNG"),
                    tr("كوكب معرفي تفاعلي ثلاثي الأبعاد للانتقال السريع بين الملاحظات"),
                    tr("واجهة تابليت ذكية بشاشتين (Two-Pane) على الشاشات الكبيرة"),
                ),
                icon = Icons.Rounded.AccountTree,
            ),
            TourStepSpec(
                badge = tr("الالتزام اليومي · 4 / 5"),
                title = tr("اضبط هدفك اليومي ورسالة العودة للكتابة"),
                body = tr("اختر عدد الكلمات الذي تريد كتابته يومياً للحفاظ على السلسلة، واكتب رسالتك لنفسك التي ينبّهك بها مؤقت الكتابة الصارم إذا خرجت من التطبيق:"),
                bullets = emptyList(),
                icon = Icons.Rounded.LocalFireDepartment,
            ),
            TourStepSpec(
                badge = tr("الحماية والنسخ · 5 / 5"),
                title = tr("بياناتك محمية ومستعدّة للانطلاق!"),
                body = tr("يمكنك في أي وقت حفظ نسخة احتياطية مشفّرة عبر Google Drive من الإعدادات دون أي أذونات إنترنت."),
                bullets = listOf(
                    tr("نسخ احتياطي مشفّر واستعادة سلسة عبر Google Drive أو جهازك"),
                    tr("توقيع رسمي دائم يحفظ خزنتك بسلاسة مع كل تحديث قادم"),
                    tr("يمكنك إعادة تشغيل هذه الجولة في أي وقت من الإعدادات"),
                ),
                icon = Icons.Rounded.CloudUpload,
            ),
        )
    }

    val currentStep = steps[stepIndex.coerceIn(0, steps.lastIndex)]

    fun finishAndSave(saveChanges: Boolean = true) {
        if (saveChanges) {
            if (selectedGoal != gam.dailyWordGoal.coerceIn(250, 1500)) {
                vm.updateDailyGoalSettings(
                    dailyWordGoal = selectedGoal,
                    autoIncreaseEnabled = gam.autoIncreaseGoalEnabled,
                    increaseStep = gam.goalIncreaseStep,
                    increaseEveryDays = gam.goalIncreaseEveryDays,
                )
            }
            if (personalMsg.isNotBlank() && personalMsg != settings.focusCustomReturnMessage) {
                vm.updateFocusTimerSettings(
                    graceMinutes = settings.focusLeaveGraceMinutes,
                    repeatMinutes = settings.focusRepeatWarningMinutes,
                    customReturnMessage = personalMsg,
                )
            }
        }
        vm.completeOnboardingTour()
        onFinishTour()
    }

    Dialog(
        onDismissRequest = { finishAndSave(saveChanges = false) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = c.surface,
                border = BorderStroke(1.2.dp, c.primary.copy(alpha = 0.45f)),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Pinned Header: badge + Skip button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AtelierChip(
                            label = currentStep.badge,
                            containerColor = c.primary.copy(alpha = 0.16f),
                            contentColor = c.primary,
                        )
                        TextButton(
                            onClick = { finishAndSave() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(tr("تخطي"), color = c.muted, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    // Pinned Progress pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        steps.indices.forEach { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (idx <= stepIndex) c.primary else c.border),
                            )
                        }
                    }

                    // Scrollable Middle Body so footer buttons NEVER clip on compact phones
                    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    val reduceTourMotion = LocalReduceMotion.current
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        AnimatedContent(
                            targetState = stepIndex,
                            transitionSpec = {
                                if (reduceTourMotion) {
                                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                                } else {
                                    val forward = targetState > initialState
                                    val dir = (if (forward) 1 else -1) * (if (isRtl) -1 else 1)
                                    (slideInHorizontally(tween(240, easing = MoriyumiMotion.NavCurve)) { (it * 0.22f * dir).toInt() } +
                                        fadeIn(tween(200)) +
                                        scaleIn(initialScale = 0.97f, animationSpec = tween(220)))
                                        .togetherWith(
                                            slideOutHorizontally(tween(180, easing = MoriyumiMotion.NavCurve)) { (-it * 0.14f * dir).toInt() } +
                                                fadeOut(tween(140)) +
                                                scaleOut(targetScale = 0.98f, animationSpec = tween(180)),
                                        )
                                }
                            },
                            label = "tourStep",
                        ) { idx ->
                            val step = steps[idx]
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(c.primary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = step.icon,
                                        contentDescription = null,
                                        tint = c.primary,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }

                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                                Text(
                                    text = step.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                )

                                if (step.bullets.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        step.bullets.forEach { line ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Shield,
                                                    contentDescription = null,
                                                    tint = c.secondary,
                                                    modifier = Modifier.padding(top = 3.dp).size(15.dp),
                                                )
                                                Text(
                                                    text = line,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = c.foreground,
                                                )
                                            }
                                        }
                                    }
                                }

                                // Interactive setup inside Step 4 (idx == 3) — Equal-width 4-chip Row (ZERO clipping!)
                                if (idx == 3) {
                                    Text(
                                        text = tr("هدفك اليومي المبدئي (كلمة / يوم):"),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = c.foreground,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        listOf(250, 500, 750, 1000).forEach { goalOpt ->
                                            val isSel = selectedGoal == goalOpt
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSel) c.primary else c.background,
                                                border = BorderStroke(1.dp, if (isSel) c.primary else c.border),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { selectedGoal = goalOpt },
                                            ) {
                                                Text(
                                                    text = "$goalOpt",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = if (isSel) c.onPrimary else c.foreground,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.padding(vertical = 9.dp),
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = personalMsg,
                                        onValueChange = { personalMsg = it.take(200) },
                                        label = { Text(tr("رسالتك لنفسك عند الخروج (اختياري)")) },
                                        placeholder = { Text(tr("مثال: ارجع لكتابتك الآن وحافظ على السلسلة!")) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }

                    // Pinned Bottom Navigation Row (ALWAYS visible, NEVER clipped!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (stepIndex > 0) {
                            OutlinedButton(onClick = { stepIndex -= 1 }) {
                                Text(tr("السابق"))
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        if (stepIndex < steps.lastIndex) {
                            Button(
                                onClick = { stepIndex += 1 },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            ) {
                                Text(tr("التالي"))
                            }
                        } else {
                            Button(
                                onClick = { finishAndSave() },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            ) {
                                Text(tr("ابدأ الكتابة الآن"))
                            }
                        }
                    }
                }
            }
        }
    }
}
