package com.voltikhealth.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.ui.components.PlainChip
import com.voltikhealth.app.ui.theme.VoltikTheme

/** Screen title (a heading for TalkBack), optional line under it, and the "Dados de exemplo" chip in demo mode. */
@Composable
fun ScreenHeader(title: String, mode: SessionMode, modifier: Modifier = Modifier, subtitle: String? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (subtitle != null) Text(subtitle, style = VoltikTheme.type.label, color = VoltikTheme.colors.textSecondary)
            Text(title, Modifier.semantics { heading() }, style = VoltikTheme.type.h1, color = VoltikTheme.colors.textPrimary)
        }
        if (mode == SessionMode.Demo) PlainChip(stringResource(R.string.demo_chip))
    }
}
