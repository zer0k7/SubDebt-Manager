package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.subdebt.nativeapp.ui.adaptive.AdaptiveLayoutSpec
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.adaptive.singlePanePadding
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
fun AdaptiveEditorScaffold(
    onDismissRequest: () -> Unit,
    tabletopHeader: String? = null,
    isPrivate: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spec = LocalAdaptiveSpec.current
    if (!spec.needsEditorWindow && actions == null) {
        BottomSheetScaffold(onDismissRequest = onDismissRequest, isPrivate = isPrivate, content = content)
        return
    }
    EditorWindow(onDismissRequest, isPrivate, tabletopHeader, actions, content = content)
}

internal val AdaptiveLayoutSpec.needsEditorWindow: Boolean
    get() = useFullScreenEditor || foldPosture.isSeparatingOrOccluding || fontScale >= 1.4f

@Composable
internal fun EditorWindow(
    onDismissRequest: () -> Unit,
    isPrivate: Boolean,
    tabletopHeader: String? = null,
    actions: (@Composable () -> Unit)? = null,
    compactActions: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spec = LocalAdaptiveSpec.current
    val palette = SubDebtThemeDefaults.palette
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !palette.isDark
            insets.isAppearanceLightNavigationBars = !palette.isDark
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(if (isPrivate) palette.surface else palette.background)
                .padding(spec.singlePanePadding())
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            BoxWithConstraints(Modifier.widthIn(max = 580.dp).fillMaxSize().padding(horizontal = 20.dp)) {
                val minHeightForActions = if (compactActions) 128.dp else 300.dp
                val pinActions = actions != null && maxHeight >= minHeightForActions * spec.fontScale.coerceAtLeast(1f)
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 16.dp),
                    ) {
                        if (spec.foldPosture.isTabletop && !tabletopHeader.isNullOrBlank()) {
                            Text(tabletopHeader, style = SubDebtType.summaryAmount, color = palette.textPrimary)
                            Spacer(Modifier.height(12.dp))
                        }
                        content()
                        if (!pinActions) actions?.invoke()
                    }
                    if (pinActions) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) { actions?.invoke() }
                    }
                }
            }
        }
    }
}
