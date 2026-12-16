package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.ganj.PoetWithBooks
import com.example.ui.theme.GanjBackground
import com.example.ui.theme.GanjGold
import com.example.ui.theme.GanjGoldLight
import com.example.ui.theme.GanjInk
import com.example.ui.theme.GanjMuted
import com.example.ui.theme.GanjOutline
import com.example.ui.theme.GanjSurface
import com.example.ui.theme.GanjSurfaceElevated
import com.example.ui.theme.GanjVermilion
import com.example.ui.theme.LalezarDisplayFont

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GanjPoetPickerScreen(
    poetsWithBooks: List<PoetWithBooks>,
    selectedPoetId: Int?,
    selectedBookTitle: String?,
    onSelectAllPoets: () -> Unit,
    onSelectPoetScope: (poetId: Int, poetName: String, bookTitle: String?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }

    var searchQuery by remember { mutableStateOf("") }
    // -1 means "همه" (All centuries), otherwise matches centuryOrder
    var selectedCenturyOrder by remember { mutableIntStateOf(-1) }
    var activePoetForBooks by remember { mutableStateOf<PoetWithBooks?>(null) }

    val featuredPoets = remember(poetsWithBooks) {
        poetsWithBooks.filter { it.poet.isFeatured }
    }

    val centuries = remember(poetsWithBooks) {
        poetsWithBooks
            .map { it.poet.centuryOrder to it.poet.centuryLabel }
            .distinctBy { it.first }
            .sortedBy { it.first }
    }

    val filteredPoets = remember(poetsWithBooks, searchQuery, selectedCenturyOrder) {
        val query = searchQuery.trim()
        poetsWithBooks.filter { item ->
            val matchesCentury = if (query.isNotBlank() || selectedCenturyOrder == -1) {
                true
            } else {
                item.poet.centuryOrder == selectedCenturyOrder
            }
            val matchesQuery = if (query.isBlank()) {
                true
            } else {
                item.poet.name.contains(query, ignoreCase = true) ||
                    item.poet.fullName.contains(query, ignoreCase = true) ||
                    item.poet.centuryLabel.contains(query, ignoreCase = true) ||
                    item.books.any { book -> book.title.contains(query, ignoreCase = true) }
            }
            matchesCentury && matchesQuery
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GanjBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            // Top bar + Ganj calligraphic header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("ganj_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = GanjInk
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.ganj_title),
                        fontFamily = LalezarDisplayFont,
                        fontSize = 38.sp,
                        color = GanjVermilion,
                        lineHeight = 40.sp
                    )
                    Text(
                        text = stringResource(R.string.ganj_tribute),
                        style = MaterialTheme.typography.labelMedium,
                        color = GanjMuted
                    )
                }

                // Symmetry spacer / quick clear
                if (selectedPoetId != null) {
                    IconButton(
                        onClick = {
                            onSelectAllPoets()
                            onClose()
                        },
                        modifier = Modifier.testTag("ganj_reset_all_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AllInclusive,
                            contentDescription = stringResource(R.string.poet_scope_all),
                            tint = GanjGoldLight
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }

            // Rounded Ganj Search Field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("ganj_search_input"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.ganj_search_hint),
                        color = GanjMuted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = GanjMuted
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "پاک کردن جستجو",
                                tint = GanjMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = GanjInk,
                    unfocusedTextColor = GanjInk,
                    focusedContainerColor = GanjSurface,
                    unfocusedContainerColor = GanjSurface,
                    focusedBorderColor = GanjGold,
                    unfocusedBorderColor = GanjOutline,
                    cursorColor = GanjGold
                )
            )

            // Main scrollable Ganj catalog
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // "All Poets (Free Moshaereh)" Banner Option
                item(span = { GridItemSpan(3) }) {
                    val isAllSelected = selectedPoetId == null
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button) {
                                onSelectAllPoets()
                                onClose()
                            }
                            .testTag("ganj_all_poets_option"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isAllSelected) GanjSurfaceElevated else GanjSurface,
                        border = BorderStroke(
                            width = if (isAllSelected) 1.5.dp else 1.dp,
                            color = if (isAllSelected) GanjGold else GanjOutline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(GanjVermilion.copy(alpha = 0.2f))
                                        .border(1.dp, GanjGold, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AllInclusive,
                                        contentDescription = null,
                                        tint = GanjGoldLight,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.ganj_all_poets_banner),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = GanjInk
                                    )
                                    Text(
                                        text = "${poetsWithBooks.size} سخنور نامدار گنجور در دسترس است",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GanjMuted
                                    )
                                }
                            }
                            if (isAllSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "انتخاب شده",
                                    tint = GanjGoldLight,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Featured Masters Horizontal Strip (like screenshot top carousel)
                if (searchQuery.isBlank() && featuredPoets.isNotEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(featuredPoets, key = { "feat_${it.poet.id}" }) { item ->
                                FeaturedPoetMedallion(
                                    item = item,
                                    isSelected = selectedPoetId == item.poet.id,
                                    onClick = { activePoetForBooks = item }
                                )
                            }
                        }
                    }
                }

                // Century Tabs Strip (like screenshot's قرن سوم، قرن چهارم، ...)
                if (searchQuery.isBlank() && centuries.isNotEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        Column {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item {
                                    CenturyTabItem(
                                        label = "همه قرن‌ها",
                                        selected = selectedCenturyOrder == -1,
                                        onClick = { selectedCenturyOrder = -1 }
                                    )
                                }
                                items(centuries, key = { it.first }) { (order, label) ->
                                    CenturyTabItem(
                                        label = label,
                                        selected = selectedCenturyOrder == order,
                                        onClick = { selectedCenturyOrder = order }
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = GanjOutline.copy(alpha = 0.5f),
                                thickness = 1.dp
                            )
                        }
                    }
                }

                // Empty search state
                if (filteredPoets.isEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LibraryBooks,
                                contentDescription = null,
                                tint = GanjMuted,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = stringResource(R.string.ganj_no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = GanjMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    items(filteredPoets, key = { it.poet.id }) { item ->
                        PoetGridMedallionCard(
                            item = item,
                            isSelected = selectedPoetId == item.poet.id,
                            onClick = { activePoetForBooks = item }
                        )
                    }
                }
            }
        }
    }

    // Book Picker ModalBottomSheet for tapped poet
    val selectedForSheet = activePoetForBooks
    if (selectedForSheet != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activePoetForBooks = null },
            sheetState = sheetState,
            containerColor = GanjSurface,
            contentColor = GanjInk
        ) {
            PoetBooksBottomSheetContent(
                poetWithBooks = selectedForSheet,
                currentlySelectedPoetId = selectedPoetId,
                currentlySelectedBookTitle = selectedBookTitle,
                onSelectBook = { bookTitle ->
                    onSelectPoetScope(
                        selectedForSheet.poet.id,
                        selectedForSheet.poet.name,
                        bookTitle
                    )
                    activePoetForBooks = null
                    onClose()
                }
            )
        }
    }
}

@Composable
private fun FeaturedPoetMedallion(
    item: PoetWithBooks,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(90.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("featured_poet_${item.poet.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PoetPortraitMedallion(
            poetId = item.poet.id,
            poetName = item.poet.name,
            imageUrl = item.poet.imageUrl,
            isFeatured = true,
            isSelected = isSelected,
            size = 82.dp
        )
        Text(
            text = item.poet.name,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isSelected) GanjGoldLight else GanjInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = item.poet.lifespan,
            style = MaterialTheme.typography.labelSmall,
            color = GanjMuted,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CenturyTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) GanjInk else GanjMuted
        )
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) GanjGold else Color.Transparent)
        )
    }
}

@Composable
private fun PoetGridMedallionCard(
    item: PoetWithBooks,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) GanjSurfaceElevated.copy(alpha = 0.8f) else Color.Transparent
            )
            .border(
                width = if (isSelected) 1.dp else 0.dp,
                color = if (isSelected) GanjGold else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag("poet_card_${item.poet.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PoetPortraitMedallion(
            poetId = item.poet.id,
            poetName = item.poet.name,
            imageUrl = item.poet.imageUrl,
            isFeatured = item.poet.isFeatured,
            isSelected = isSelected,
            size = 84.dp
        )
        Text(
            text = item.poet.name,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = if (isSelected) GanjGoldLight else GanjInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = item.poet.lifespan,
            style = MaterialTheme.typography.labelSmall,
            color = GanjMuted,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PoetPortraitMedallion(
    poetId: Int,
    poetName: String,
    imageUrl: String,
    isFeatured: Boolean,
    isSelected: Boolean,
    size: Dp
) {
    val ringColor = if (isSelected) GanjGoldLight else GanjGold
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .border(width = if (isSelected) 2.5.dp else 2.dp, color = ringColor, shape = CircleShape)
            .padding(3.dp)
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (imageUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = remember(imageUrl) {
                    ImageRequest.Builder(context)
                        .data(imageUrl)
                        .crossfade(true)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build()
                },
                contentDescription = poetName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    PoetSilhouetteArtwork(
                        poetId = poetId,
                        isFeatured = isFeatured,
                        modifier = Modifier.fillMaxSize()
                    )
                },
                error = {
                    PoetSilhouetteArtwork(
                        poetId = poetId,
                        isFeatured = isFeatured,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            )
        } else {
            PoetSilhouetteArtwork(
                poetId = poetId,
                isFeatured = isFeatured,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PoetSilhouetteArtwork(
    poetId: Int,
    isFeatured: Boolean,
    modifier: Modifier = Modifier
) {
    // Rich warm miniature tones for featured masters, classic parchment/silhouette contrast for all others
    val paletteIndex = poetId % 4
    val bgBrush = if (isFeatured) {
        when (paletteIndex) {
            0 -> Brush.radialGradient(listOf(Color(0xFFF3E2C3), Color(0xFF8C5332)))
            1 -> Brush.radialGradient(listOf(Color(0xFFEBD7B0), Color(0xFF4F6B5D)))
            2 -> Brush.radialGradient(listOf(Color(0xFFF2DEC0), Color(0xFF5D466E)))
            else -> Brush.radialGradient(listOf(Color(0xFFF4E4C8), Color(0xFF28586B)))
        }
    } else {
        Brush.radialGradient(listOf(Color(0xFFF3EFE8), Color(0xFFBDB6AC)))
    }

    Canvas(modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val radius = minOf(w, h) / 2f
        val center = Offset(w / 2f, h / 2f)

        drawCircle(
            brush = bgBrush,
            radius = radius,
            center = center
        )

        val silhouetteColor = if (isFeatured) Color(0xFF241B15) else Color(0xFF0E0D0C)
        val robeHighlight = if (isFeatured) Color(0xFF473324) else Color(0xFF2C2926)

        val robePath = Path().apply {
            moveTo(center.x - radius * 0.65f, center.y + radius * 0.85f)
            cubicTo(
                center.x - radius * 0.60f, center.y + radius * 0.36f,
                center.x - radius * 0.28f, center.y + radius * 0.24f,
                center.x, center.y + radius * 0.24f
            )
            cubicTo(
                center.x + radius * 0.28f, center.y + radius * 0.24f,
                center.x + radius * 0.60f, center.y + radius * 0.36f,
                center.x + radius * 0.65f, center.y + radius * 0.85f
            )
            close()
        }
        drawPath(path = robePath, color = silhouetteColor)

        drawArc(
            color = robeHighlight,
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.22f, center.y + radius * 0.18f),
            size = Size(radius * 0.44f, radius * 0.26f),
            style = Stroke(width = radius * 0.045f)
        )

        drawOval(
            color = silhouetteColor,
            topLeft = Offset(center.x - radius * 0.26f, center.y - radius * 0.26f),
            size = Size(radius * 0.52f, radius * 0.56f)
        )

        drawOval(
            color = silhouetteColor,
            topLeft = Offset(center.x - radius * 0.40f, center.y - radius * 0.58f),
            size = Size(radius * 0.80f, radius * 0.50f)
        )
        drawArc(
            color = robeHighlight,
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.35f, center.y - radius * 0.50f),
            size = Size(radius * 0.70f, radius * 0.32f),
            style = Stroke(width = radius * 0.045f)
        )
        drawArc(
            color = robeHighlight,
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.29f, center.y - radius * 0.42f),
            size = Size(radius * 0.58f, radius * 0.24f),
            style = Stroke(width = radius * 0.035f)
        )
    }
}

@Composable
private fun PoetBooksBottomSheetContent(
    poetWithBooks: PoetWithBooks,
    currentlySelectedPoetId: Int?,
    currentlySelectedBookTitle: String?,
    onSelectBook: (bookTitle: String?) -> Unit
) {
    val poet = poetWithBooks.poet
    val isThisPoetSelected = currentlySelectedPoetId == poet.id

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PoetPortraitMedallion(
                poetId = poet.id,
                poetName = poet.name,
                imageUrl = poet.imageUrl,
                isFeatured = poet.isFeatured,
                isSelected = isThisPoetSelected,
                size = 64.dp
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = poet.fullName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = GanjInk
                )
                Text(
                    text = "${poet.centuryLabel} • ${poet.lifespan}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GanjGoldLight
                )
            }
        }

        HorizontalDivider(color = GanjOutline.copy(alpha = 0.6f))

        Text(
            text = "${stringResource(R.string.ganj_books_sheet_title)} ${poet.name}",
            style = MaterialTheme.typography.labelLarge,
            color = GanjMuted
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height((minOf(poetWithBooks.books.size + 1, 7) * 58).dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item {
                val allBooksSelected = isThisPoetSelected && currentlySelectedBookTitle == null
                BookOptionRow(
                    title = stringResource(R.string.ganj_all_books_of_poet),
                    selected = allBooksSelected,
                    isAllBooks = true,
                    onClick = { onSelectBook(null) },
                    modifier = Modifier.testTag("select_all_books_${poet.id}")
                )
            }
            items(poetWithBooks.books, key = { it.id }) { book ->
                val bookSelected = isThisPoetSelected && currentlySelectedBookTitle == book.title
                BookOptionRow(
                    title = book.title,
                    selected = bookSelected,
                    isAllBooks = false,
                    onClick = { onSelectBook(book.title) },
                    modifier = Modifier.testTag("select_book_${book.id}")
                )
            }
        }
    }
}

@Composable
private fun BookOptionRow(
    title: String,
    selected: Boolean,
    isAllBooks: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) GanjSurfaceElevated else GanjBackground,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) GanjGold else GanjOutline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isAllBooks) Icons.Filled.LibraryBooks else Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = if (selected || isAllBooks) GanjGoldLight else GanjMuted,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (selected || isAllBooks) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = GanjInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "انتخاب شده",
                    tint = GanjGoldLight,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
