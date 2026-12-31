package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainWalletItem
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.theme.ContrastUtils
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

enum class WalletCategory(
    val id: String,
    val label: String,
    val storageCategory: String,
) {
    CARD("card", "Card", "card"),
    ID("id", "ID", "document"),
    BANK("bank", "Bank", "custom"),
    DOCUMENT("document", "Document", "document"),
    CUSTOM("custom", "Custom", "custom"),
    ;

    companion object {
        fun fromStored(category: String): WalletCategory =
            when (category.lowercase()) {
                "card" -> CARD
                "id" -> ID
                "bank" -> BANK
                "document" -> DOCUMENT
                else -> CUSTOM
            }
    }
}

val WALLET_NETWORK_OPTIONS: List<Pair<String, String>> =
    listOf(
        "" to "Auto",
        "Visa" to "Visa",
        "Mastercard" to "Mastercard",
        "RuPay" to "RuPay",
        "American Express" to "Amex",
    )

data class ParsedCardIdentity(
    val issuer: String,
    val network: String,
)

private val NETWORK_KEYWORDS: List<Pair<String, String>> =
    listOf(
        "american express" to "American Express",
        "master card" to "Mastercard",
        "mastercard" to "Mastercard",
        "ru pay" to "RuPay",
        "rupay" to "RuPay",
        "amex" to "American Express",
        "visa" to "Visa",
    )

fun parseWalletIssuerAndNetwork(
    nickname: String,
    rawIssuer: String?,
): ParsedCardIdentity {
    val trimmed = rawIssuer?.trim().orEmpty()
    if (trimmed.contains(" · ")) {
        val parts = trimmed.split(" · ", limit = 2)
        val left = parts[0].trim()
        val right = parts[1].trim()
        return ParsedCardIdentity(issuer = left, network = right)
    }
    val combinedLower = "$trimmed $nickname".lowercase()
    val detectedNetwork =
        NETWORK_KEYWORDS
            .firstOrNull { (token, _) ->
                Regex("""\b${Regex.escape(token)}\b""").containsMatchIn(combinedLower)
            }?.second
            .orEmpty()
    return ParsedCardIdentity(issuer = trimmed, network = detectedNetwork)
}

fun formatWalletIssuer(
    issuer: String,
    network: String,
): String? {
    val cleanIssuer = issuer.trim()
    val cleanNetwork = network.trim()
    return when {
        cleanIssuer.isNotBlank() && cleanNetwork.isNotBlank() -> "$cleanIssuer · $cleanNetwork"
        cleanIssuer.isNotBlank() -> cleanIssuer
        cleanNetwork.isNotBlank() -> cleanNetwork
        else -> null
    }
}

@Composable
fun WalletCardVisual(
    item: DomainWalletItem,
    mediaSlots: List<String>,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val identity = parseWalletIssuerAndNetwork(item.nickname, item.issuer)
    val issuerQuery = identity.issuer.ifBlank { item.nickname }
    val brandResolution =
        BrandResolver.resolveCard(
            issuerName = issuerQuery,
            networkName = identity.network.ifBlank { null },
        )
    val issuerBrand = brandResolution.issuer
    val networkBrand = brandResolution.network
    val isGenericBrand = issuerBrand.id.startsWith("generic_")
    val baseColor =
        if (isGenericBrand) {
            palette.surfaceSubtle
        } else {
            lerp(Color(issuerBrand.badgeBgHex), palette.textPrimary, 0.14f)
        }
    val endColor =
        if (isGenericBrand) {
            palette.surface
        } else {
            lerp(Color(issuerBrand.badgeBgHex), Color.Black, 0.34f)
        }
    val onCard = if (isGenericBrand) palette.textPrimary else ContrastUtils.bestForegroundOn(baseColor)
    val onCardMuted = onCard.copy(alpha = 0.78f)
    val pillBg = onCard.copy(alpha = 0.14f)
    val cardShape = RoundedCornerShape(metrics.radiusMedium)
    val categoryLabel = WalletCategory.fromStored(item.category).label

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(Brush.linearGradient(listOf(baseColor, endColor)))
                .border(BorderStroke(1.dp, onCard.copy(alpha = 0.16f)), cardShape)
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                BrandArtwork(brand = issuerBrand, size = 34.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.nickname,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = onCard,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle =
                        identity.issuer.ifBlank {
                            if (isGenericBrand) categoryLabel else issuerBrand.displayName
                        }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = onCardMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (networkBrand != null) {
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(pillBg)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = networkBrand.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = onCard,
                        maxLines = 1,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(28.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(onCard.copy(alpha = 0.22f))
                            .border(1.dp, onCard.copy(alpha = 0.35f), RoundedCornerShape(4.dp)),
                )
                Text(
                    text = item.maskedLast4?.let { "••••  ••••  ••••  $it" } ?: "Stored privately",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = onCard,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CardMetaBadge(label = categoryLabel, background = pillBg, contentColor = onCard)
                if (item.isArchived) {
                    CardMetaBadge(label = "Archived", background = pillBg, contentColor = onCard)
                }
            }
            if (mediaSlots.isNotEmpty()) {
                Text(
                    text = "Photos: ${mediaSlots.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = onCardMuted,
                    maxLines = 1,
                )
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }
        }
    }
}

@Composable
private fun CardMetaBadge(
    label: String,
    background: Color,
    contentColor: Color,
) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(background)
                .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
fun WalletCategoryChipRow(
    selected: WalletCategory,
    onSelect: (WalletCategory) -> Unit,
) {
    val scroll = rememberScrollState()
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WalletCategory.entries.forEach { cat ->
            WalletFilterChip(
                label = cat.label,
                selected = selected == cat,
                onClick = { onSelect(cat) },
            )
        }
    }
}

@Composable
fun WalletNetworkChipRow(
    selectedNetwork: String,
    onSelect: (String) -> Unit,
) {
    val scroll = rememberScrollState()
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WALLET_NETWORK_OPTIONS.forEach { (value, label) ->
            WalletFilterChip(
                label = label,
                selected = selectedNetwork.equals(value, ignoreCase = true),
                onClick = { onSelect(value) },
            )
        }
    }
}

@Composable
fun WalletFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusSmall)
    Box(
        modifier =
            Modifier
                .defaultMinSize(minHeight = metrics.minTouchTarget, minWidth = metrics.minTouchTarget)
                .clip(shape)
                .background(if (selected) palette.accentSoft else palette.surfaceSubtle)
                .border(
                    BorderStroke(1.dp, if (selected) palette.accent else palette.divider),
                    shape,
                ).clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.accent else palette.textPrimary,
            maxLines = 1,
        )
    }
}
