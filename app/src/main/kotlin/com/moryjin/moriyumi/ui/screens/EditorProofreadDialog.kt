package com.moryjin.moriyumi.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.data.ProofreadIssue
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme

/**
 * Offline Multilingual Proofreading & Spell-Check Review Dialog.
 * Displays detected spelling, Arabic hamza/taa-marbuta, duplicate words, punctuation,
 * and unclosed bracket issues with 1-tap individual fix or "Fix All".
 */
@Composable
internal fun EditorProofreadDialog(
    issues: List<ProofreadIssue>,
    isAnalyzing: Boolean = false,
    onApplyOne: (ProofreadIssue) -> Unit,
    onApplyAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val fixableCount = if (isAnalyzing) 0 else issues.count { it.canAutoFix }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Spellcheck, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
                Text(tr("التدقيق اللغوي والإملائي"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
            }
        },
        text = {
            if (isAnalyzing) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = c.primary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            } else if (issues.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.success.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, c.success.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(26.dp))
                        Text(
                            text = tr("النص سليم تماماً! لم يتم العثور على أخطاء إملائية أو تنسيقية."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.foreground,
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = trf("تم العثور على %1\$s ملاحظة لغوية (تدقيق محلي بلا إنترنت)", issues.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.muted,
                    )
                    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                    val arrowSymbol = if (isRtl) "←" else "→"
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(issues.size, key = { idx -> "${idx}_${issues[idx].start}_${issues[idx].end}" }) { idx ->
                            val issue = issues[idx]
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = c.background.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = c.primary.copy(alpha = 0.15f),
                                        ) {
                                            Text(
                                                text = tr(issue.category.labelAr),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                        if (issue.canAutoFix) {
                                            TextButton(
                                                onClick = { onApplyOne(issue) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            ) {
                                                Text(tr("تصحيح"), color = c.secondary, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = issue.original.replace(" ", "␣"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = c.error,
                                            textDecoration = TextDecoration.LineThrough,
                                        )
                                        Text(arrowSymbol, color = c.muted)
                                        Text(
                                            text = issue.suggestion.replace(" ", "␣"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = c.success,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        text = issue.reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.muted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (fixableCount > 0) {
                Button(
                    onClick = onApplyAll,
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(trf("تصحيح الكل (%1\$s)", fixableCount))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(tr("تم"), color = c.primary)
                }
            }
        },
        dismissButton = {
            if (fixableCount > 0) {
                TextButton(onClick = onDismiss) {
                    Text(tr("إغلاق"), color = c.muted)
                }
            }
        },
    )
}
