package com.subdebt.nativeapp.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.data.DomainPlanStatus
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate

private data class CancelPortal(
    val url: String,
    val label: String,
    val isDirect: Boolean,
)

private fun resolveCancelPortal(name: String): CancelPortal {
    val n = name.lowercase().trim()
    return when {
        n.contains("google") || n.contains("play store") || n.contains("youtube") ->
            CancelPortal("https://play.google.com/store/account/subscriptions", "Google Play Subscriptions", true)
        n.contains("apple") || n.contains("icloud") ->
            CancelPortal("https://apps.apple.com/account/subscriptions", "Apple Subscriptions", true)
        n.contains("netflix") ->
            CancelPortal("https://www.netflix.com/youraccount", "Netflix Account", true)
        n.contains("spotify") ->
            CancelPortal("https://www.spotify.com/account/subscription/", "Spotify Plan", true)
        n.contains("amazon") || n.contains("prime") ->
            CancelPortal("https://www.amazon.com/mc/manage", "Amazon Prime", true)
        n.contains("chatgpt") || n.contains("openai") ->
            CancelPortal("https://chatgpt.com/#settings/Subscription", "ChatGPT Settings", true)
        n.contains("disney") || n.contains("hotstar") ->
            CancelPortal("https://www.hotstar.com/in/mypage", "JioHotstar Account", true)
        n.contains("github") ->
            CancelPortal("https://github.com/settings/billing", "GitHub Billing", true)
        n.contains("adobe") ->
            CancelPortal("https://account.adobe.com/plans", "Adobe Plans", true)
        n.contains("microsoft") || n.contains("office") || n.contains("xbox") ->
            CancelPortal("https://account.microsoft.com/services", "Microsoft Services", true)
        n.contains("linkedin") ->
            CancelPortal("https://www.linkedin.com/premium/cancel", "LinkedIn Cancel", true)
        else -> {
            val encoded = URLEncoder.encode(name, StandardCharsets.UTF_8.toString())
            CancelPortal(
                "https://www.google.com/search?q=how+to+cancel+$encoded+subscription",
                "Search cancellation steps",
                false,
            )
        }
    }
}

@Composable
fun PlanCancelDialog(
    isOpen: Boolean,
    plan: DomainPlanRecord,
    onMarkEnded: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    val portal = remember(plan.name) { resolveCancelPortal(plan.name) }
    val checklist =
        remember(plan.id) {
            listOf(
                "Confirm the end of the current billing cycle (${DisplayFormatters.formatIsoDate(plan.nextDueDate)}).",
                "Pause or revoke any UPI autopay or card mandate with the provider.",
                "Save the cancellation confirmation email or screenshot.",
                "Mark this plan ended in SubDebt so alerts stop.",
            )
        }
    val checked = remember(plan.id) { mutableStateListOf(false, false, false, false) }
    val amountLabel = DisplayFormatters.formatMinorDisplay(plan.amountMinor, plan.currency)
    val draft =
        remember(plan.id, plan.amountMinor, plan.scheduleKind) {
            buildString {
                appendLine("Subject: Cancellation Request - ${plan.name}")
                appendLine()
                appendLine("Hello Support Team,")
                appendLine()
                appendLine("Please cancel my ${plan.name} plan and stop future automatic renewals.")
                appendLine()
                appendLine("Plan details:")
                appendLine("1. Service: ${plan.name}")
                appendLine("2. Amount: $amountLabel (${plan.scheduleKind.label})")
                appendLine("3. Request date: ${DisplayFormatters.formatIsoDate(LocalDate.now().toString())}")
                appendLine()
                appendLine("Kindly confirm once the cancellation is completed.")
                appendLine()
                appendLine("Thank you,")
                append("[Your Name]")
            }
        }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text("Cancel assistant", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(plan.name, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        Spacer(modifier = Modifier.height(10.dp))

        Text("1. Provider portal", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtButton(
            text = portal.label,
            onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(portal.url)))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (portal.url != "https://play.google.com/store/account/subscriptions") {
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtButton(
                text = "Google Play Subscriptions",
                onClick = {
                    runCatching {
                        val url = "https://play.google.com/store/account/subscriptions"
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("2. Cancellation checklist", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            checklist.forEachIndexed { idx, step ->
                val shape = RoundedCornerShape(metrics.radiusSmall)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = metrics.minTouchTarget)
                            .clip(shape)
                            .background(palette.surfaceSubtle, shape)
                            .border(BorderStroke(1.dp, palette.divider), shape)
                            .clickable { checked[idx] = !checked[idx] }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = checked[idx],
                        onCheckedChange = { checked[idx] = it },
                    )
                    Text(
                        text = step,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("3. Cancellation email draft", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        val previewShape = RoundedCornerShape(metrics.radiusSmall)
        Text(
            text = draft,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceSubtle, previewShape)
                    .border(BorderStroke(1.dp, palette.divider), previewShape)
                    .padding(12.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = "Share draft",
            onClick = {
                val send =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Cancellation Request - ${plan.name}")
                        putExtra(Intent.EXTRA_TEXT, draft)
                    }
                runCatching {
                    context.startActivity(Intent.createChooser(send, "Share cancellation request"))
                }
            },
            variant = SubDebtButtonVariant.TONAL,
            modifier = Modifier.fillMaxWidth(),
        )

        if (plan.status != DomainPlanStatus.ENDED) {
            Spacer(modifier = Modifier.height(12.dp))
            SubDebtButton(
                text = "Mark ended in SubDebt",
                onClick = {
                    onMarkEnded()
                    onDismiss()
                },
                variant = SubDebtButtonVariant.DESTRUCTIVE,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
