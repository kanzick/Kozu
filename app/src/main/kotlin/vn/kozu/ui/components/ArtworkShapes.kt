package vn.kozu.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Shape
import vn.kozu.domain.model.ArtworkShape
import vn.kozu.ui.theme.Cookies

fun ArtworkShape.toShape(fallback: Shape): Shape =
    when (this) {
        ArtworkShape.DEFAULT -> fallback
        ArtworkShape.CIRCLE -> CircleShape
        ArtworkShape.COOKIE -> Cookies.Soft9
        ArtworkShape.FLOWER -> Cookies.Flower8
        ArtworkShape.CLOVER -> Cookies.Clover4
    }

@Composable
@ReadOnlyComposable
fun resolveArtworkShape(fallback: Shape): Shape =
    LocalAppSettings.current.appearance.artworkShape.toShape(fallback)