package com.vedant.dhanora

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun BrandLaunch(onSettled: () -> Unit) {
    val separation = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        separation.animateTo(1f, tween(100, easing = FastOutSlowInEasing))
        separation.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        onSettled()
    }
    val appName = stringResource(R.string.app_name)
    Box(
        Modifier.fillMaxSize().background(colorResource(R.color.dhanora_launch_paper))
            .semantics { contentDescription = appName },
        contentAlignment = Alignment.Center
    ) {
        BrandMark { separation.value }
    }
}

@Composable
internal fun BrandMark(separation: () -> Float = { 0f }) {
    Box(Modifier.size(128.dp)) {
        Image(
            painterResource(R.drawable.dhanora_symbol_invoice),
            contentDescription = null,
            modifier = Modifier.matchParentSize().graphicsLayer { translationY = -12.dp.toPx() * separation() }
        )
        Image(
            painterResource(R.drawable.dhanora_symbol_order),
            contentDescription = null,
            modifier = Modifier.matchParentSize().graphicsLayer { translationY = 12.dp.toPx() * separation() }
        )
    }
}
