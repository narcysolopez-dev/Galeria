package com.galeria.plus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember

// Conservar el último resultado mientras se calcula el nuevo. LaunchedEffect
// cancela los cálculos obsoletos cuando cambian sus claves.
@Composable
internal fun <T> rememberComputedState(initial:T,vararg keys:Any?,compute:suspend ()->T):State<T> {
    val state=remember{mutableStateOf(initial)}
    LaunchedEffect(*keys) { state.value=compute() }
    return state
}
