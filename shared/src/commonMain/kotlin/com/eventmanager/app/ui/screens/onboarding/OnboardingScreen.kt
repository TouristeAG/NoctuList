package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.onboarding_title
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

/** The Intégration tab. Placeholder: the board arrives in the next step. */
@Composable
fun OnboardingScreen(viewModel: EventManagerViewModel, isPhone: Boolean, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().padding(if (isPhone) 16.dp else 24.dp)) {
        Text(
            text = stringResource(Res.string.onboarding_title),
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}
