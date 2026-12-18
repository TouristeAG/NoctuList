package com.eventmanager.app.ui.screens.onboarding

import com.eventmanager.app.onboarding.OnboardingDefaultsResult
import kotlin.test.Test
import kotlin.test.assertEquals

class OnboardingLoadStateTest {

    @Test
    fun aBoardJustCreatedKeepsLoadingUntilItArrives() {
        assertEquals(OnboardingLoad.LOADING, onboardingLoadState(loaded = true, hasBoard = false, defaults = OnboardingDefaultsResult.CREATED, timedOut = false))
        assertEquals(OnboardingLoad.LOADING, onboardingLoadState(loaded = true, hasBoard = false, defaults = OnboardingDefaultsResult.PRESENT, timedOut = false))
        assertEquals(OnboardingLoad.LOADING, onboardingLoadState(loaded = true, hasBoard = false, defaults = null, timedOut = false))
        assertEquals(OnboardingLoad.READY, onboardingLoadState(loaded = true, hasBoard = true, defaults = OnboardingDefaultsResult.CREATED, timedOut = false))
    }

    @Test
    fun aFailedCreationOrTheTimeoutSaysItCannotLoad() {
        assertEquals(OnboardingLoad.UNAVAILABLE, onboardingLoadState(loaded = true, hasBoard = false, defaults = OnboardingDefaultsResult.FAILED, timedOut = false))
        assertEquals(OnboardingLoad.UNAVAILABLE, onboardingLoadState(loaded = true, hasBoard = false, defaults = OnboardingDefaultsResult.CREATED, timedOut = true))
        assertEquals(OnboardingLoad.UNAVAILABLE, onboardingLoadState(loaded = false, hasBoard = false, defaults = null, timedOut = true))
        assertEquals(OnboardingLoad.LOADING, onboardingLoadState(loaded = false, hasBoard = false, defaults = null, timedOut = false))
    }

    @Test
    fun aBoardThatArrivedStaysShownAfterTheTimeout() {
        assertEquals(OnboardingLoad.READY, onboardingLoadState(loaded = true, hasBoard = true, defaults = null, timedOut = true))
    }
}
