package com.subdebt.nativeapp.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.R
import com.subdebt.nativeapp.data.OfficialLinks
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

object TelegramLinkLauncher {
    fun openChannel(context: Context): Boolean =
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(OfficialLinks.TELEGRAM_PUBLIC_URL))
            context.startActivity(intent)
            true
        }.getOrDefault(false)

    fun copyLink(context: Context) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(OfficialLinks.TELEGRAM_CHANNEL_NAME, OfficialLinks.TELEGRAM_PUBLIC_URL))
    }
}

@Composable
fun TelegramHomeUpdateCard(
    onOpened: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    var fallbackMessage by remember { mutableStateOf<String?>(null) }
    val noHandlerMsg = stringResource(R.string.telegram_no_handler)
    val copiedMsg = stringResource(R.string.telegram_copied)
    val dismissDesc = stringResource(R.string.telegram_dismiss)

    val triggerOpen: () -> Unit = {
        val opened = TelegramLinkLauncher.openChannel(context)
        if (opened) {
            fallbackMessage = null
            onOpened()
        } else {
            fallbackMessage = noHandlerMsg
        }
    }

    GroupedSection {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(38.dp)
                            .background(Color(0x1A229ED9), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_brand_telegram),
                        contentDescription = OfficialLinks.TELEGRAM_CHANNEL_NAME,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.telegram_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${stringResource(R.string.telegram_card_subtitle)} · ${OfficialLinks.TELEGRAM_HANDLE}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier =
                        Modifier
                            .defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget)
                            .semantics { contentDescription = dismissDesc },
                ) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (fallbackMessage != null) {
                Text(fallbackMessage!!, style = MaterialTheme.typography.labelSmall, color = palette.payable)
                SubDebtButton(
                    text = stringResource(R.string.telegram_copy_link),
                    onClick = {
                        TelegramLinkLauncher.copyLink(context)
                        fallbackMessage = copiedMsg
                    },
                    variant = SubDebtButtonVariant.TONAL,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SubDebtButton(
                        text = stringResource(R.string.telegram_join_action),
                        onClick = triggerOpen,
                        variant = SubDebtButtonVariant.TONAL,
                    )
                }
            }
        }
    }
}
