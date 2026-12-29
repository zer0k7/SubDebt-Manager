package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetScaffold(
    onDismissRequest: () -> Unit,
    isPrivate: Boolean = false,
    header: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val spec = LocalAdaptiveSpec.current
    if (spec.needsEditorWindow) {
        EditorWindow(onDismissRequest = onDismissRequest, isPrivate = isPrivate) {
            if (header != null) {
                header()
                Spacer(Modifier.height(12.dp))
            }
            content()
        }
        return
    }
    val role = if (isPrivate) GlassSurfaceRole.PRIVATE_SURFACE else GlassSurfaceRole.SHEET_HEADER
    val treatment = SubDebtThemeDefaults.resolveGlassTreatment(role, hasBackdropSource = false)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val containerColor =
        when {
            isPrivate || treatment == EffectiveGlassTreatment.SOLID -> palette.surface
            palette.isDark -> palette.surfaceElevated
            else -> palette.background
        }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = containerColor,
        contentColor = palette.textPrimary,
        scrimColor = palette.scrim,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .background(palette.textTertiary, CircleShape),
                )
            }
        },
        modifier = Modifier.statusBarsPadding(),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
            ) {
                if (header != null) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(top = 4.dp, bottom = 12.dp),
                        content = header,
                    )
                    HorizontalDivider(color = palette.divider, thickness = 0.75.dp)
                }
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(top = if (header != null) 14.dp else 6.dp, bottom = 24.dp),
                    content = content,
                )
            }
        }
    }
}
