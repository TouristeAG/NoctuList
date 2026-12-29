package com.eventmanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel

@Composable
fun OrgColorDot(
    orgId: String,
    viewModel: EventManagerViewModel,
    modifier: Modifier = Modifier,
    size: Dp = 10.dp,
) {
    if (orgId.isBlank()) return
    val color = Color(viewModel.orgColorArgb(orgId))
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .semantics { contentDescription = orgId },
    )
}

