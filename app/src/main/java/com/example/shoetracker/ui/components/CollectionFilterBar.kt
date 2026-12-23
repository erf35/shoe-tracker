package com.example.shoetracker.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.data.model.ShoeSorter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionFilterBar(
    categories: List<String>,
    selectedCategory: String?,
    sortOrder: String,
    shoeCount: Int,
    onCategorySelected: (String?) -> Unit,
    onSortOrderSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val sortOptions = listOf(
        ShoeSorter.SORT_MANUAL,
        ShoeSorter.SORT_NAME_ASC,
        ShoeSorter.SORT_STEPS_DESC,
        ShoeSorter.SORT_DISTANCE_DESC,
        ShoeSorter.SORT_WEAR_DESC,
        ShoeSorter.SORT_RECENT
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("My Collection", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "$shoeCount ${if (shoeCount == 1) "pair" else "pairs"}" +
                        if (sortOrder != ShoeSorter.SORT_MANUAL || selectedCategory != null) " • drag disabled" else "",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                OutlinedButton(onClick = { sortMenuExpanded = true }) {
                    Text("Sort: ${ShoeSorter.sortLabel(sortOrder)}", fontSize = 12.sp)
                }
                DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                    sortOptions.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    ShoeSorter.sortLabel(option),
                                    fontWeight = if (option == sortOrder) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSortOrderSelected(option)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        if (categories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onCategorySelected(null) },
                    label = { Text("All") }
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory.equals(cat, ignoreCase = true),
                        onClick = { onCategorySelected(if (selectedCategory.equals(cat, ignoreCase = true)) null else cat) },
                        label = { Text(cat) }
                    )
                }
            }
        }
    }
}
