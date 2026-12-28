package com.subdebt.nativeapp.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainWalletItem
import com.subdebt.nativeapp.security.SecureWindowEffect
import com.subdebt.nativeapp.state.SecurityUiState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.PinchZoomImage
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import java.io.File

@Composable
fun WalletSheet(
    state: SecurityUiState,
    onSearchChange: (String) -> Unit,
    onAddCard: (String, String?, String?, String, String) -> Unit,
    onAttachMedia: (String, String, ByteArray, String, File) -> Unit,
    onReveal: (DomainWalletItem, File) -> Unit,
    onHideReveal: () -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!state.showWalletSheet) return
    SecureWindowEffect(enabled = true)
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    val mediaDir = remember(context) { File(context.noBackupFilesDir, "wallet_media") }

    var pendingMediaTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val mediaPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val target = pendingMediaTarget ?: return@rememberLauncherForActivityResult
            pendingMediaTarget = null
            if (uri != null) {
                runCatching {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                    onAttachMedia(target.first, target.second, bytes, mime, mediaDir)
                }
            }
        }

    var nickname by remember { mutableStateOf("") }
    var issuer by remember { mutableStateOf("") }
    var last4 by remember { mutableStateOf("") }
    var secretNote by remember { mutableStateOf("") }

    AdaptiveEditorScaffold(onDismissRequest = {
        onHideReveal()
        onDismiss()
    }, tabletopHeader = "Protected Wallet", isPrivate = true) {
        Text("Protected Wallet", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "Encrypted at rest using Android Keystore AES-256-GCM. Never included in ordinary CSV/PDF exports.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        SubDebtTextField(state.walletSearch, onSearchChange, "Search nickname or issuer")
        Spacer(modifier = Modifier.height(10.dp))

        state.walletItems.forEach { item ->
            val shape = RoundedCornerShape(metrics.radiusMedium)
            val mediaList = state.walletMediaByItem[item.id].orEmpty()
            val hasFront = mediaList.any { it.slot == "front" }
            val hasBack = mediaList.any { it.slot == "back" }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(
                            palette.surface,
                            shape,
                        ).border(BorderStroke(1.dp, palette.divider), shape)
                        .padding(metrics.cardPadding),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val walletBrand = BrandResolver.resolve(displayName = item.issuer, fallbackGenericId = "generic_card")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BrandArtwork(brand = walletBrand, size = 30.dp)
                        Text(item.nickname, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    Text(
                        item.maskedLast4?.let { "•••• $it" } ?: "Masked",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
                item.issuer?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary) }
                if (mediaList.isNotEmpty()) {
                    Text(
                        "Encrypted media: ${mediaList.joinToString(", ") { it.slot }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
                if (item.needsLegacyReview) {
                    Text(
                        "Legacy item requires owner review (do not assume empty).",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.payable,
                    )
                }
                if (state.revealedItemId == item.id && state.revealedPlaintext != null) {
                    Text(state.revealedPlaintext, style = MaterialTheme.typography.bodyMedium, color = palette.accent)
                    mediaList.forEach { m ->
                        val raw = state.revealedMediaBytes[m.id]
                        if (raw != null) {
                            val bmp = remember(raw) { BitmapFactory.decodeByteArray(raw, 0, raw.size) }
                            if (bmp != null) {
                                PinchZoomImage(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "${item.nickname} ${m.slot}",
                                    height = 140.dp,
                                )
                            }
                        } else {
                            Text(
                                "Encrypted ${m.slot} file missing on device.",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.payable,
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SubDebtButton(if (hasFront) "Replace front" else "Add front", {
                            pendingMediaTarget = item.id to "front"
                            mediaPicker.launch(arrayOf("image/*"))
                        }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
                        SubDebtButton(if (hasBack) "Replace back" else "Add back", {
                            pendingMediaTarget = item.id to "back"
                            mediaPicker.launch(arrayOf("image/*"))
                        }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
                    }
                    SubDebtButton("Hide", onHideReveal, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SubDebtButton(
                            "Reveal",
                            { onReveal(item, mediaDir) },
                            variant = SubDebtButtonVariant.SECONDARY,
                            modifier = Modifier.weight(1f),
                        )
                        SubDebtButton(
                            "Delete",
                            { onDelete(item.id) },
                            variant = SubDebtButtonVariant.DESTRUCTIVE,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        state.walletError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = palette.payable)
            Spacer(modifier = Modifier.height(6.dp))
        }

        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Add card or document", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Text(
            "Only nickname is required. Never enter OTPs, ATM PIN, or UPI PIN here.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtTextField(nickname, { nickname = it }, "Nickname (e.g. Salary Debit)")
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtTextField(issuer, { issuer = it }, "Issuer (optional)", modifier = Modifier.weight(1f))
            SubDebtTextField(last4, { if (it.length <= 4) last4 = it }, "Last 4 digits", modifier = Modifier.weight(0.8f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        SubDebtTextField(secretNote, { secretNote = it }, "Encrypted note / reference")
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton("Save encrypted", {
            if (nickname.isNotBlank() && secretNote.isNotBlank()) {
                onAddCard(nickname, issuer, last4, "card", secretNote)
                nickname = ""
                issuer = ""
                last4 = ""
                secretNote = ""
            }
        }, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton("Close", {
            onHideReveal()
            onDismiss()
        }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
