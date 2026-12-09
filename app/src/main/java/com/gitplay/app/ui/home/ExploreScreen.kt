@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.ExploreViewModel
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenTitle
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SectionLabel
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.repoRows

private val languages = listOf("Kotlin", "TypeScript", "Python", "Rust", "Go", "Swift", "Java")

@Composable
fun ExploreScreen(
    vm: ExploreViewModel,
    favorites: List<String>,
    padding: PaddingValues,
    onOpenRepo: (GhRepo) -> Unit,
    onToggleFavorite: (GhRepo) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()

    LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "title") { ScreenTitle("Explore", "Search every public repository on GitHub") }
        item(key = "search") { SearchField(state.query, vm::setQuery, "Search repositories") }
        item(key = "chips") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.language == null,
                        onClick = { vm.setLanguage(null) },
                        label = { Text("Any language") },
                    )
                }
                items(languages, key = { it }) { lang ->
                    FilterChip(
                        selected = state.language == lang,
                        onClick = { vm.setLanguage(if (state.language == lang) null else lang) },
                        label = { Text(lang) },
                    )
                }
            }
        }
        item(key = "label") { SectionLabel(if (state.query.isBlank()) "Trending this week" else "Results") }

        when (val r = state.results) {
            UiState.Loading -> item(key = "loading") { SkeletonList() }
            is UiState.Error -> item(key = "error") { ErrorState(r.message, vm::retry) }
            is UiState.Success -> {
                if (r.data.isEmpty()) {
                    item(key = "empty") {
                        MessageState(
                            icon = rememberVectorPainter(Icons.Default.Search),
                            title = "No results",
                            message = "Nothing matched that search. Try fewer words or another language.",
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                } else {
                    repoRows(r.data, favorites, "exp", onOpenRepo, onToggleFavorite, showOwner = true)
                }
            }
        }
    }
}
