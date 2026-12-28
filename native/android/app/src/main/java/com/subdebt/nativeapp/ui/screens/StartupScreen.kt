package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.components.SubDebtBrandMark
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun StartupLoadingScreen(statusText: String) {
    val palette = SubDebtThemeDefaults.palette
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background)
                .systemBarsPadding()
                .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SubDebtBrandMark(size = 56.dp)
        Spacer(modifier = Modifier.height(16.dp))
        CircularProgressIndicator(color = palette.accent)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun StartupErrorScreen(
    errorMessage: String,
    onRetry: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background)
                .systemBarsPadding()
                .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SubDebtBrandMark(size = 56.dp)
        Spacer(modifier = Modifier.height(18.dp))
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
            text = "No records were modified or erased.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        SubDebtButton(text = "Retry", onClick = onRetry)
    }
}
