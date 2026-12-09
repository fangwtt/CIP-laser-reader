package com.dsh.cipreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import com.dsh.cipreader.R

@Composable
actual fun laserDiagramPainter(): Painter? =
    painterResource(R.drawable.laser_diagram)

@Composable
actual fun poleDiagramPainter(): Painter? =
    painterResource(R.drawable.pole_diagram)
