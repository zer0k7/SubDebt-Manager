package com.subdebt.nativeapp.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainWalletItem
import com.subdebt.nativeapp.security.SecureClipboard
import com.subdebt.nativeapp.security.SecureWindowEffect
import com.subdebt.nativeapp.state.SecurityUiState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.PinchZoomImage
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val REVEAL_AUTO_HIDE_SECONDS = 30

@Composable
fun WalletSheet(
    state: SecurityUiState,
    onSearchChange: (String) -> Unit,
    onToggleShowArchived: (Boolean) -> Unit,
    onAddCard: (String, String?, String?, String, String) -> Unit,
    onUpdateCard: (DomainWalletItem, String, String?, String?, String, String?) -> Unit,
    onSetArchived: (String, Boolean) -> Unit,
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
    val scope = rememberCoroutineScope()
    val mediaDir = remember(context) { File(context.noBackupFilesDir, "wallet_media") }

    var pendingMediaTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var mediaChooserTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var copiedMessage by remember { mutableStateOf<String?>(null) }
    var revealSecondsLeft by remember { mutableIntStateOf(REVEAL_AUTO_HIDE_SECONDS) }

    val handleSelectedUri: (android.net.Uri?) -> Unit = { uri ->
        val target = pendingMediaTarget
        pendingMediaTarget = null
        if (uri != null && target != null) {
            scope.launch {
                val payload =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            if (bytes != null) mime to bytes else null
                        }.getOrNull()
                    }
                if (payload != null) {
                    onAttachMedia(target.first, target.second, payload.second, payload.first, mediaDir)
                }
            }
        }
    }

    val photoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            handleSelectedUri(uri)
        }
    val documentPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            handleSelectedUri(uri)
        }

    LaunchedEffect(state.revealedItemId, state.revealedPlaintext) {
        if (state.revealedItemId != null && state.revealedPlaintext != null) {
            revealSecondsLeft = REVEAL_AUTO_HIDE_SECONDS
            while (revealSecondsLeft > 0) {
                delay(1_000L)
                revealSecondsLeft -= 1
            }
            onHideReveal()
        }
    }

    LaunchedEffect(copiedMessage) {
        if (copiedMessage != null) {
            delay(4_000L)
            copiedMessage = null
        }
    }

    var editingItem by remember { mutableStateOf<DomainWalletItem?>(null) }
    var selectedCategory by remember { mutableStateOf(WalletCategory.CARD) }
    var selectedNetwork by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var issuer by remember { mutableStateOf("") }
    var last4 by remember { mutableStateOf("") }
    var secretNote by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    val resetForm: () -> Unit = {
        editingItem = null
        selectedCategory = WalletCategory.CARD
        selectedNetwork = ""
        nickname = ""
        issuer = ""
        last4 = ""
        secretNote = ""
        formError = null
    }

    mediaChooserTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { mediaChooserTarget = null },
            title = { Text("Attach ${target.second} image") },
            text = { Text("Choose a photo from your gallery or pick an image file.") },
            confirmButton = {
                TextButton(onClick = {
                    mediaChooserTarget = null
                    pendingMediaTarget = target
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Photo picker") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        mediaChooserTarget = null
                        pendingMediaTarget = target
                        documentPicker.launch(arrayOf("image/*"))
                    }) { Text("File picker") }
                    TextButton(onClick = { mediaChooserTarget = null }) { Text("Cancel") }
                }
            },
        )
    }

    AdaptiveEditorScaffold(onDismissRequest = {
        onHideReveal()
        onDismiss()
    }, tabletopHeader = "Protected Wallet", isPrivate = true) {
        Text("Protected Wallet", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "Kept encrypted on this device and excluded from CSV or PDF exports.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SubDebtTextField(
                value = state.walletSearch,
                onValueChange = onSearchChange,
                label = "Search nickname or issuer",
                modifier = Modifier.weight(1f),
            )
            WalletFilterChip(
                label = if (state.showArchivedWallet) "Archived on" else "Archived",
                selected = state.showArchivedWallet,
                onClick = { onToggleShowArchived(!state.showArchivedWallet) },
            )
        }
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
                        .background(palette.surface, shape)
                        .border(BorderStroke(1.dp, palette.divider), shape)
                        .padding(metrics.cardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WalletCardVisual(item = item, mediaSlots = mediaList.map { it.slot })
                if (item.needsLegacyReview) {
                    Text(
                        "Imported item needs your review.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.payable,
                    )
                }
                if (state.walletRevealing && state.revealedItemId == null) {
                    Text(
                        "Unlocking...",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                    )
                }
                if (state.revealedItemId == item.id && state.revealedPlaintext != null) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(palette.surfaceSubtle, RoundedCornerShape(metrics.radiusSmall))
                                .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = state.revealedPlaintext,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.accent,
                        )
                        Text(
                            text = "Hides automatically in ${revealSecondsLeft}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                        copiedMessage?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        }
                        SubDebtButton(
                            text = "Copy securely",
                            onClick = {
                                SecureClipboard.copySensitive(context, "SubDebt Wallet", state.revealedPlaintext)
                                copiedMessage = "Copied. Clipboard clears in 30s."
                            },
                            variant = SubDebtButtonVariant.TONAL,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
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
                                "Saved ${m.slot} photo is unavailable on this device.",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.payable,
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SubDebtButton(
                            text = if (hasFront) "Replace front" else "Add front",
                            onClick = { mediaChooserTarget = item.id to "front" },
                            variant = SubDebtButtonVariant.SECONDARY,
                            modifier = Modifier.weight(1f),
                        )
                        SubDebtButton(
                            text = if (hasBack) "Replace back" else "Add back",
                            onClick = { mediaChooserTarget = item.id to "back" },
                            variant = SubDebtButtonVariant.SECONDARY,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SubDebtButton(
                        text = "Hide",
                        onClick = onHideReveal,
                        variant = SubDebtButtonVariant.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SubDebtButton(
                            text = "Reveal",
                            onClick = { onReveal(item, mediaDir) },
                            variant = SubDebtButtonVariant.SECONDARY,
                            modifier = Modifier.weight(1f),
                        )
                        SubDebtButton(
                            text = "Edit",
                            onClick = {
                                val identity = parseWalletIssuerAndNetwork(item.nickname, item.issuer)
                                editingItem = item
                                selectedCategory = WalletCategory.fromStored(item.category)
                                nickname = item.nickname
                                issuer = identity.issuer
                                selectedNetwork = identity.network
                                last4 = item.maskedLast4.orEmpty()
                                secretNote =
                                    if (state.revealedItemId == item.id) state.revealedPlaintext.orEmpty() else ""
                                formError = null
                            },
                            variant = SubDebtButtonVariant.SECONDARY,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubDebtButton(
                        text = if (item.isArchived) "Restore" else "Archive",
                        onClick = { onSetArchived(item.id, !item.isArchived) },
                        variant = SubDebtButtonVariant.SECONDARY,
                        modifier = Modifier.weight(1f),
                    )
                    SubDebtButton(
                        text = "Delete",
                        onClick = {
                            if (editingItem?.id == item.id) resetForm()
                            onDelete(item.id)
                        },
                        variant = SubDebtButtonVariant.DESTRUCTIVE,
                        modifier = Modifier.weight(1f),
                    )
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
        Text(
            text = if (editingItem == null) "Add card or document" else "Edit wallet item",
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        Text(
            "Never enter OTPs, ATM PIN, or UPI PIN here.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text("Category", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        Spacer(modifier = Modifier.height(6.dp))
        WalletCategoryChipRow(selected = selectedCategory, onSelect = { selectedCategory = it })
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtTextField(nickname, { nickname = it }, "Nickname (e.g. Salary Debit)")
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtTextField(issuer, { issuer = it }, "Issuer (optional)", modifier = Modifier.weight(1f))
            SubDebtTextField(
                last4,
                { if (it.length <= 4 && it.all(Char::isDigit)) last4 = it },
                "Last 4 digits",
                modifier = Modifier.weight(0.8f),
            )
        }
        if (selectedCategory == WalletCategory.CARD || selectedCategory == WalletCategory.BANK) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Card network (optional)", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            WalletNetworkChipRow(selectedNetwork = selectedNetwork, onSelect = { selectedNetwork = it })
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtTextField(
            value = secretNote,
            onValueChange = { secretNote = it },
            label =
                if (editingItem == null) {
                    "Private note / reference"
                } else {
                    "New private note (leave blank to keep current)"
                },
        )
        formError?.let {
            Spacer(modifier = Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.labelSmall, color = palette.payable)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (editingItem != null) {
                SubDebtButton(
                    text = "Cancel edit",
                    onClick = resetForm,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(0.8f),
                )
            }
            SubDebtButton(
                text = if (editingItem == null) "Save encrypted" else "Save changes",
                onClick = {
                    val target = editingItem
                    val formattedIssuer = formatWalletIssuer(issuer, selectedNetwork)
                    if (nickname.isBlank()) {
                        formError = "Enter a nickname."
                    } else if (target == null && secretNote.isBlank()) {
                        formError = "Enter a private note or reference."
                    } else if (target == null) {
                        onAddCard(nickname, formattedIssuer, last4, selectedCategory.storageCategory, secretNote)
                        resetForm()
                    } else {
                        onUpdateCard(
                            target,
                            nickname,
                            formattedIssuer,
                            last4,
                            selectedCategory.storageCategory,
                            secretNote.takeIf { it.isNotBlank() },
                        )
                        resetForm()
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton("Close", {
            onHideReveal()
            onDismiss()
        }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
