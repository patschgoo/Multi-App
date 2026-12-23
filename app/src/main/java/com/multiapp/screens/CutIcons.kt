package com.multiapp.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Hexagon
import androidx.compose.material.icons.rounded.Pentagon
import androidx.compose.material.icons.rounded.Square
import androidx.compose.material.icons.rounded.Star

/** The filled symbols of the shapes in one place. */
internal object CutIcons {
    val Circle get() = Icons.Rounded.Circle
    val Square get() = Icons.Rounded.Square
    val Heart get() = Icons.Rounded.Favorite
    val Star get() = Icons.Rounded.Star
    val Hexagon get() = Icons.Rounded.Hexagon
    val Pentagon get() = Icons.Rounded.Pentagon
    val None get() = Icons.Rounded.Block
}
