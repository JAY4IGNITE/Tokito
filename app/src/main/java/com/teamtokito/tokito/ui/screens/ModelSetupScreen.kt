package com.teamtokito.tokito.ui.screens

import androidx.compose.runtime.Composable

/** Legacy entry point routes to supported downloads only. */
@Composable
fun ModelSetupScreen(onFinished: () -> Unit) = ModelManagerScreen(onBack = onFinished)
