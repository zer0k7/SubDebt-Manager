package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
fun AdaptiveEditorScaffold(
    onDismissRequest: () -> Unit,
    tabletopHeader: String? = null,
    isPrivate: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spec = LocalAdaptiveSpec.current
    val palette = SubDebtThemeDefaults.palette

    if (spec.useFullScreenEditor || spec.foldPosture.isTabletop) {
        Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(if (isPrivate) palette.surface else palette.surfaceElevated)
                        .systemBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                if (spec.foldPosture.isTabletop && !tabletopHeader.isNullOrBlank()) {
                    Text(tabletopHeader, style = SubDebtType.summaryAmount, color = palette.textPrimary)
                    Spacer(modifier = Modifier.height(spec.foldPosture.hingeThicknessDp.coerceAtLeast(16.dp)))
                }
                content()
            }
        }
    } else {
        BottomSheetScaffold(onDismissRequest = onDismissRequest, isPrivate = isPrivate, content = content)
    }
}
