package com.vedant.dhanora

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.Group
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.RenderVectorGroup
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun BrandMark(modifier: Modifier) {
    Image(painterResource(R.drawable.dhanora_symbol), contentDescription = null, modifier = modifier)
}

@Composable
internal fun BrandLaunch(onSettled: () -> Unit) {
    val lid = remember { Animatable(0f) }
    val coin = remember { Animatable(0f) }
    val wordmark = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                lid.animateTo(0f, keyframes {
                    durationMillis = 910
                    0f at 0 using FastOutSlowInEasing
                    1f at 260 using LinearOutSlowInEasing
                    .92f at 535 using FastOutSlowInEasing
                    0f at 755 using LinearOutSlowInEasing
                    .09f at 815 using FastOutSlowInEasing
                })
            }
            launch {
                coin.animateTo(0f, keyframes {
                    durationMillis = 720
                    0f at 115 using LinearOutSlowInEasing
                    1f at 355 using FastOutSlowInEasing
                    0f at 575 using LinearOutSlowInEasing
                    .14f at 635 using FastOutSlowInEasing
                })
            }
            launch { wordmark.animateTo(1f, tween(350, delayMillis = 395, easing = LinearOutSlowInEasing)) }
        }
        onSettled()
    }

    val symbol = ImageVector.vectorResource(R.drawable.dhanora_symbol)
    val painter = rememberVectorPainter(
        defaultWidth = symbol.defaultWidth,
        defaultHeight = 152.dp,
        viewportWidth = symbol.viewportWidth,
        viewportHeight = symbol.viewportHeight + 112f,
        autoMirror = false
    ) { _, _ ->
        // Reserve 56 vector units on both sides of the jar for the lid to lift.
        Group(translationY = 56f) {
            for (part in symbol.root) {
                if (part !is VectorGroup) continue
                when (part.name) {
                    "lid" -> Group(
                        pivotX = 96f, pivotY = 16f, rotation = -9f * lid.value,
                        translationY = -40f * lid.value
                    ) { RenderVectorGroup(part) }
                    "coin" -> Group(
                        translationX = -22f * coin.value,
                        translationY = -24f * coin.value
                    ) { RenderVectorGroup(part) }
                    else -> RenderVectorGroup(part)
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Mist), contentAlignment = Alignment.Center) {
        Image(painter, contentDescription = null, modifier = Modifier.size(120.dp, 190.dp))
        Text(
            stringResource(R.string.app_name),
            Modifier.offset(y = 93.dp).graphicsLayer {
                alpha = wordmark.value
                translationY = 9.dp.toPx() * (1f - wordmark.value)
            },
            fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold,
            letterSpacing = (-1.6).sp, color = Ink
        )
    }
}
