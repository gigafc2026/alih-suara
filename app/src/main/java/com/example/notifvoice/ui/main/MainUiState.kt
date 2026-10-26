package com.example.notifvoice.ui.main

import androidx.compose.runtime.Immutable

@Immutable
data class AppListItem(
    val packageName: String,
    val label: String,
    val isEnabled: Boolean,
)

@Immutable
data class MainUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val onlyEnabled: Boolean = false,
    val apps: List<AppListItem> = emptyList(),
    val enabledCount: Int = 0,
    val totalCount: Int = 0,
)
