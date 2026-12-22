package com.example.ui.screens.limits

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.rememberHapticDispatcher
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.InstalledAppInfo
import com.example.data.model.WellbeingAppCategory
import com.example.ui.components.FocusAppIcon
import com.example.ui.theme.LocalAppLanguage

/**
 * Samsung Digital Wellbeing-inspired App Selection screen:
 * - Top bar: circular "All" toggle, "N selected", "Done", and Search icon.
 * - "Selected apps" horizontal white card with minus (-) quick remove badges.
 * - "All apps" single white rounded card with collapsible animated categories.
 */
@Composable
fun AppSelectionView(
    installedApps: List<InstalledAppInfo>,
    initialSelectedPackages: Set<String>,
    initialSelectedCategories: Set<WellbeingAppCategory>,
    onCancel: () -> Unit,
    onDone: (selectedPackages: Set<String>, selectedCategories: Set<WellbeingAppCategory>) -> Unit,
    modifier: Modifier = Modifier
) {
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val dispatchHaptic = rememberHapticDispatcher()

    val selectedPackages = remember {
        mutableStateListOf<String>().apply { addAll(initialSelectedPackages) }
    }
    val selectedCategories = remember {
        mutableStateListOf<WellbeingAppCategory>().apply { addAll(initialSelectedCategories) }
    }
    val expandedState = remember {
        mutableStateMapOf<WellbeingAppCategory, Boolean>().apply {
            // Default: expand Audio, Social, Games, Communication first so the screen looks alive immediately
            WellbeingAppCategory.entries.forEach { cat ->
                put(cat, cat in setOf(
                    WellbeingAppCategory.SOCIAL,
                    WellbeingAppCategory.COMMUNICATION,
                    WellbeingAppCategory.AUDIO,
                    WellbeingAppCategory.GAMES,
                    WellbeingAppCategory.VIDEO
                ))
            }
        }
    }

    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredApps = remember(installedApps, searchQuery) {
        if (searchQuery.isBlank()) installedApps
        else installedApps.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                it.packageId.contains(searchQuery, ignoreCase = true)
        }
    }

    val groupedApps = remember(filteredApps) {
        WellbeingAppCategory.entries
            .mapNotNull { cat ->
                val list = filteredApps.filter { it.displayCategory == cat }.sortedBy { it.label.lowercase() }
                if (list.isEmpty()) null else cat to list
            }
    }

    val appByPkg = remember(installedApps) { installedApps.associateBy { it.packageId } }
    val allPackages = remember(installedApps) { installedApps.map { it.packageId }.toSet() }
    val selectedSet = selectedPackages.toSet()
    val allSelected = allPackages.isNotEmpty() && selectedSet.size >= allPackages.size && selectedSet.containsAll(allPackages)
    val selectedCount = remember(selectedSet, selectedCategories.size, groupedApps) {
        selectedSet.size + selectedCategories.count { cat ->
            groupedApps.firstOrNull { it.first == cat }?.second?.none { it.packageId in selectedSet } ?: true
        }
    }

    val selectedAppModels = remember(appByPkg, selectedPackages.size, selectedSet) {
        selectedPackages.mapNotNull { pkg -> appByPkg[pkg] }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
    ) {
        // Minimal Top Bar matching screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(com.example.ui.theme.FocusRadius.sm))
                    .clickable {
                        dispatchHaptic(HapticEvent.SELECTION, null)
                        if (allSelected) {
                            selectedPackages.clear()
                            selectedCategories.clear()
                        } else {
                            selectedPackages.clear()
                            selectedPackages.addAll(allPackages)
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("app_select_all_button")
            ) {
                CircularCheckIndicator(checked = allSelected, size = 22.dp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isFa) "همه" else "All",
                    fontSize = 11.sp,
                    color = WellbeingPalette.primaryText(),
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = if (isFa) "$selectedCount انتخاب‌شده" else "$selectedCount selected",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = WellbeingPalette.primaryText(),
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = {
                    onDone(selectedPackages.toSet(), selectedCategories.toSet())
                },
                modifier = Modifier.testTag("app_selection_done_button")
            ) {
                Text(
                    text = if (isFa) "تأیید" else "Done",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WellbeingPalette.primaryText()
                )
            }

            IconButton(
                onClick = {
                    searchActive = !searchActive
                    if (!searchActive) searchQuery = ""
                },
                modifier = Modifier.testTag("app_selection_search_toggle")
            ) {
                Icon(
                    imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (isFa) "جستجو" else "Search",
                    tint = WellbeingPalette.primaryText()
                )
            }
        }

        // Expandable Search Field
        AnimatedVisibility(
            visible = searchActive,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(if (isFa) "جستجوی نام برنامه..." else "Search installed apps...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = WellbeingPalette.cardSurface(),
                    unfocusedContainerColor = WellbeingPalette.cardSurface(),
                    focusedBorderColor = WellbeingPalette.accent(),
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
                    .testTag("app_selection_search_input")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Selected apps section card (matching reference screenshot!)
            item {
                AnimatedVisibility(
                    visible = selectedAppModels.isNotEmpty() || selectedCategories.isNotEmpty(),
                    enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isFa) "برنامه‌های انتخاب‌شده" else "Selected apps",
                            style = MaterialTheme.typography.labelLarge,
                            color = WellbeingPalette.secondaryText(),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.xl),
                            color = WellbeingPalette.cardSurface(),
                            tonalElevation = 0.dp,
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(
                                    items = selectedCategories.toList(),
                                    key = { "sel_cat_${it.name}" },
                                    contentType = { "selected_cat" }
                                ) { cat ->
                                    SelectedChipTile(
                                        label = if (isFa) cat.labelFa else cat.labelEn,
                                        onRemove = {
                                            dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                            selectedCategories.remove(cat)
                                        },
                                        icon = { WellbeingCategoryIcon(category = cat, size = 44.dp) }
                                    )
                                }
                                items(
                                    items = selectedAppModels,
                                    key = { "sel_app_${it.packageId}" },
                                    contentType = { "selected_app" }
                                ) { app ->
                                    SelectedChipTile(
                                        label = app.label,
                                        onRemove = {
                                            dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                            selectedPackages.remove(app.packageId)
                                        },
                                        icon = { FocusAppIcon(packageId = app.packageId, label = app.label, size = 44.dp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // All apps section header
            item {
                Text(
                    text = if (isFa) "تمام برنامه‌ها" else "All apps",
                    style = MaterialTheme.typography.labelLarge,
                    color = WellbeingPalette.secondaryText(),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            // Single crisp white rounded card containing collapsible categories
            item {
                if (groupedApps.isEmpty()) {
                    WellbeingCard {
                        Text(
                            text = if (isFa) "برنامه‌ای با این جستجو پیدا نشد."
                            else "No installed apps match your search.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WellbeingPalette.secondaryText(),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.xl),
                        color = WellbeingPalette.cardSurface(),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            groupedApps.forEachIndexed { catIndex, (category, appsInCat) ->
                                val isExpanded = searchQuery.isNotBlank() || (expandedState[category] ?: false)
                                val catPackageIds = appsInCat.map { it.packageId }
                                val allCatSelected = category in selectedCategories ||
                                    (catPackageIds.isNotEmpty() && catPackageIds.all { it in selectedPackages })
                                val chevronRotation by animateFloatAsState(
                                    targetValue = if (isExpanded) 0f else 180f,
                                    animationSpec = tween(220),
                                    label = "cat_chevron_rotation"
                                )

                                // Category header row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedState[category] = !isExpanded
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("category_header_${category.name}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                dispatchHaptic(HapticEvent.SELECTION, null)
                                                if (allCatSelected) {
                                                    selectedCategories.remove(category)
                                                    selectedPackages.removeAll(catPackageIds)
                                                } else {
                                                    catPackageIds.forEach { pkg ->
                                                        if (pkg !in selectedPackages) selectedPackages.add(pkg)
                                                    }
                                                }
                                            }
                                            .testTag("category_checkbox_${category.name}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularCheckIndicator(checked = allCatSelected, size = 22.dp)
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    WellbeingCategoryIcon(category = category, size = 34.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = if (isFa) category.labelFa else category.labelEn,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = WellbeingPalette.primaryText(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = appsInCat.size.toString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WellbeingPalette.secondaryText(),
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = null,
                                        tint = WellbeingPalette.secondaryText(),
                                        modifier = Modifier
                                            .size(22.dp)
                                            .rotate(chevronRotation)
                                    )
                                }

                                // Animated collapsible children
                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = expandVertically(tween(240)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HorizontalDivider(
                                            color = WellbeingPalette.hairlineDivider(),
                                            modifier = Modifier.padding(start = 62.dp, end = 16.dp)
                                        )
                                        appsInCat.forEachIndexed { idx, app ->
                                            val isSelected = app.packageId in selectedPackages || category in selectedCategories
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        dispatchHaptic(HapticEvent.SELECTION, null)
                                                        if (category in selectedCategories) {
                                                            // Expand category into individual selections minus tapped app
                                                            selectedCategories.remove(category)
                                                            catPackageIds.filter { it != app.packageId }.forEach { pkg ->
                                                                if (pkg !in selectedPackages) selectedPackages.add(pkg)
                                                            }
                                                        } else if (isSelected) {
                                                            selectedPackages.remove(app.packageId)
                                                        } else {
                                                            selectedPackages.add(app.packageId)
                                                        }
                                                    }
                                                    .padding(start = 36.dp, end = 16.dp, top = 11.dp, bottom = 11.dp)
                                                    .testTag("app_select_row_${app.packageId}"),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                CircularCheckIndicator(checked = isSelected, size = 22.dp)
                                                Spacer(modifier = Modifier.width(14.dp))
                                                FocusAppIcon(
                                                    packageId = app.packageId,
                                                    label = app.label,
                                                    size = 38.dp
                                                )
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Text(
                                                    text = app.label,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = WellbeingPalette.primaryText(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (idx < appsInCat.lastIndex) {
                                                HorizontalDivider(
                                                    color = WellbeingPalette.hairlineDivider(),
                                                    modifier = Modifier.padding(start = 122.dp, end = 16.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (catIndex < groupedApps.lastIndex) {
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }
}

@Composable
private fun CircularCheckIndicator(
    checked: Boolean,
    size: androidx.compose.ui.unit.Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (checked) WellbeingPalette.accent() else Color.Transparent)
            .border(
                width = if (checked) 0.dp else 1.5.dp,
                color = if (checked) Color.Transparent else WellbeingPalette.secondaryText().copy(alpha = 0.55f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = WellbeingPalette.onAccent(),
                modifier = Modifier.size(size * 0.68f)
            )
        }
    }
}

@Composable
private fun SelectedChipTile(
    label: String,
    onRemove: () -> Unit,
    icon: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clickable(onClick = onRemove)
    ) {
        Box {
            icon()
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-4).dp, y = (-4).dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(WellbeingPalette.subtleSurface())
                    .border(1.5.dp, WellbeingPalette.cardSurface(), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Remove",
                    tint = WellbeingPalette.secondaryText(),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            color = WellbeingPalette.primaryText(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
