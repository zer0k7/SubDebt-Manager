package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.adaptive.singlePanePadding
import com.subdebt.nativeapp.ui.components.AmbientBackdrop
import com.subdebt.nativeapp.ui.components.SubDebtBrandMark
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun StartupLoadingScreen(statusText: String) {
    val palette = SubDebtThemeDefaults.palette
    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        AmbientBackdrop()
        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(LocalAdaptiveSpec.current.singlePanePadding())
                    .widthIn(max = 480.dp)
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SubDebtBrandMark(size = 64.dp)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "SubDebt",
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(24.dp))
            if (!SubDebtThemeDefaults.reduceMotion) {
                CircularProgressIndicator(
                    color = palette.accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun StartupErrorScreen(
    errorMessage: String,
    onRetry: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        AmbientBackdrop()
        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(LocalAdaptiveSpec.current.singlePanePadding())
                    .widthIn(max = 480.dp)
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SubDebtBrandMark(size = 60.dp)
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Could not open your ledger",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Your local records were not modified or erased.",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textTertiary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            SubDebtButton(text = "Retry", onClick = onRetry)
        }
    }
}
