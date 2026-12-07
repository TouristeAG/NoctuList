package com.eventmanager.app.ui.platform

import androidx.compose.runtime.Composable

/**
 * Asks the keyboard not to learn from what is typed in the fields inside [content] (an address typed by a guest must
 * not end up in a personal dictionary). Android: IME_FLAG_NO_PERSONALIZED_LEARNING. Desktop has no such thing.
 */
@Composable
expect fun NoPersonalizedKeyboardLearning(content: @Composable () -> Unit)
