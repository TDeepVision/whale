package com.whale.app.ui.components

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf

/**
 * Lets a screen hide the floating bottom bar, for example while it shows its own selection bar.
 * The root provides the real state; the default is a throwaway so previews and tests still work.
 */
val LocalBottomBarHidden = compositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }
