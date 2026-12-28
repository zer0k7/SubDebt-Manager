package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetScaffold(
    onDismissRequest: () -> Unit,
    isPrivate: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val role = if (isPrivate) GlassSurfaceRole.PRIVATE_SURFACE else GlassSurfaceRole.SHEET_HEADER
    val treatment = SubDebtThemeDefaults.resolveGlassTreatment(role, hasBackdropSource = false)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = metrics.radiusLarge, topEnd = metrics.radiusLarge),
        containerColor = if (treatment == EffectiveGlassTreatment.SOLID) palette.surface else palette.surfaceElevated,
        contentColor = palette.textPrimary,
        scrimColor = palette.scrim,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding()
                    .imePadding(),
            content = content,
        )
    }
}
