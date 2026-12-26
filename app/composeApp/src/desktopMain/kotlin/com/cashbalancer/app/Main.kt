package com.cashbalancer.app

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Cash Balancer",
        state = rememberWindowState(width = 398.dp, height = 844.dp),
        resizable = true,
    ) {
        App()
    }
}
