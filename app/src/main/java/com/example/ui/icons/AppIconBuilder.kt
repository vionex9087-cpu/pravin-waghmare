package com.example.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

internal fun buildMaterialIcon(
    name: String,
    vararg paths: PathBuilder.() -> Unit
): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = name.startsWith("AutoMirrored.")
    )
    for (block in paths) {
        builder.addPath(
            pathData = PathBuilder().apply(block).nodes,
            fill = SolidColor(Color.Black)
        )
    }
    return builder.build()
}
