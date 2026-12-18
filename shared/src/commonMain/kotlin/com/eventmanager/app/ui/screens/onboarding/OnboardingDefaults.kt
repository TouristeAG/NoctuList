package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.eventmanager.app.onboarding.OnboardingDefaultNames
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.onboarding_default_check_training
import com.eventmanager.app.resources.onboarding_default_check_visit
import com.eventmanager.app.resources.onboarding_default_column_accounts
import com.eventmanager.app.resources.onboarding_default_column_contacted
import com.eventmanager.app.resources.onboarding_default_column_done
import com.eventmanager.app.resources.onboarding_default_column_new
import com.eventmanager.app.resources.onboarding_default_column_progress
import com.eventmanager.app.resources.onboarding_field_email
import com.eventmanager.app.resources.onboarding_field_first_name
import com.eventmanager.app.resources.onboarding_field_last_name
import com.eventmanager.app.resources.onboarding_field_phone
import org.jetbrains.compose.resources.stringResource

/** Names of the first board and fields, in the app's language. */
@Composable
fun rememberOnboardingDefaultNames(): OnboardingDefaultNames {
    val columns = listOf(
        stringResource(Res.string.onboarding_default_column_new),
        stringResource(Res.string.onboarding_default_column_contacted),
        stringResource(Res.string.onboarding_default_column_progress),
        stringResource(Res.string.onboarding_default_column_accounts),
        stringResource(Res.string.onboarding_default_column_done),
    )
    val checks = listOf(
        stringResource(Res.string.onboarding_default_check_visit),
        stringResource(Res.string.onboarding_default_check_training),
    )
    val firstName = stringResource(Res.string.onboarding_field_first_name)
    val lastName = stringResource(Res.string.onboarding_field_last_name)
    val email = stringResource(Res.string.onboarding_field_email)
    val phone = stringResource(Res.string.onboarding_field_phone)
    return remember(columns, checks, firstName, lastName, email, phone) {
        OnboardingDefaultNames(columns, checks, firstName, lastName, email, phone)
    }
}
