package vn.kozu.ui.components

import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.Modifier

fun Modifier.loopingMarquee(): Modifier = basicMarquee(iterations = Int.MAX_VALUE)
