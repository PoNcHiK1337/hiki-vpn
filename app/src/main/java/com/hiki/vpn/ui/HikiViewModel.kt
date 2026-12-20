package com.hiki.vpn.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

data class ViewModelFeedback(val message: String, val isError: Boolean = false)

/**
 * Создание ViewModel с ручной фабрикой (без Hilt/Koin).
 * [key] нужен, если экран открывается с разными аргументами (например, id профиля).
 */
@Composable
inline fun <reified VM : ViewModel> hikiViewModel(
    key: String? = null,
    crossinline create: () -> VM,
): VM = viewModel(
    key = key,
    factory = viewModelFactory {
        initializer { create() }
    },
)
