@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.kkabi.kmeme.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCategory
import com.kkabi.kmeme.core.MemeSuggestion
import com.kkabi.kmeme.image.MemeImageRenderer
import com.kkabi.kmeme.image.RemoteMemeImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ─────────────────────────────────────────────────────────────── 제목·안내

@Composable
fun SectionHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SectionLabel(title: String, trailing: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun EmptyHint(message: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = modifier) {
        Text(
            text = message,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 작은 태그 알약(분류·상황·태그). */
@Composable
fun TagPill(text: String, emphasized: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

// ─────────────────────────────────────────────────────────────── 이미지

/**
 * 짤 이미지.
 *
 * 앱이 직접 그리므로 파일이 없어도 되지만, 그리는 일은 화면 밖 스레드에서 해 목록이 끊기지 않게 한다.
 * 설정의 "이미지 자동 로딩"을 끄면 눌러야 그린다(데이터·배터리 절약).
 *
 * 인터넷에서 찾은 짤([Meme.imageUrl])은 [RemoteMemeImageLoader] 가 백그라운드에서 받아 캐시하고,
 * 아직 못 받았거나 실패하면 앱이 그린 그림으로 대신 보여 준다.
 */
@Composable
fun MemeThumb(
    meme: Meme,
    px: Int = 192,
    autoLoad: Boolean = true,
    allowNetwork: Boolean = true,
    modifier: Modifier = Modifier,
    corner: Dp = 14.dp,
) {
    var revealed by remember(meme.id) { mutableStateOf(false) }
    val shouldDraw = autoLoad || revealed
    val context = LocalContext.current
    val targetPx = if (meme.isOnline) minOf(px, RemoteMemeImageLoader.MAX_PX) else px
    val bitmap by produceState<android.graphics.Bitmap?>(null, meme.id, targetPx, shouldDraw, allowNetwork) {
        value = when {
            !shouldDraw -> null
            meme.isOnline -> withContext(Dispatchers.IO) {
                RemoteMemeImageLoader.load(context, meme, targetPx, allowNetwork = allowNetwork || revealed)
            } ?: withContext(Dispatchers.Default) { MemeImageRenderer.bitmap(meme, targetPx) }

            else -> withContext(Dispatchers.Default) { MemeImageRenderer.bitmap(meme, targetPx) }
        }
    }

    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(meme.palette.top),
                        Color(meme.palette.bottom),
                    ),
                ),
            )
            .then(if (!shouldDraw) Modifier.clip(shape).combinedClickable(onClick = { revealed = true }) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val drawn = bitmap
        if (drawn != null) {
            Image(
                bitmap = drawn.asImageBitmap(),
                contentDescription = meme.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(text = meme.emoji.ifBlank { "🎴" }, style = MaterialTheme.typography.headlineMedium)
        }
    }
}

// ─────────────────────────────────────────────────────────────── 밈 카드

/**
 * 밈 카드: 큼직한 이미지 + 이름 + 한국/해외 태그 + 분류 태그 + ❤️ + 공유.
 *
 * - 한 번 탭: 클립보드 복사(바로 붙여넣기)
 * - 길게 누르기: 상세 화면
 */
@Composable
fun MemeCard(
    meme: Meme,
    state: MemeAppState,
    onCopy: (Meme) -> Unit,
    onOpen: (Meme) -> Unit,
    modifier: Modifier = Modifier,
    showEmojiBadge: Boolean = true,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column {
            Box {
                MemeThumb(
                    meme = meme,
                    px = if (state.dataSaver) 128 else 256,
                    autoLoad = state.shouldAutoLoadImage(meme),
                    allowNetwork = state.shouldAutoLoadImage(meme),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .combinedClickable(
                            onClick = { onCopy(meme) },
                            onLongClick = { onOpen(meme) },
                        ),
                    corner = 0.dp,
                )
                // 이미지 위 왼쪽: 한국/해외 표시(인터넷에서 찾은 짤은 🌐 로 구분한다)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.42f),
                    modifier = Modifier
                        .padding(6.dp)
                        .align(Alignment.TopStart),
                ) {
                    Text(
                        text = if (meme.isOnline) "🌐 인터넷" else meme.countryLabel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
                if (showEmojiBadge) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.32f),
                        modifier = Modifier
                            .padding(6.dp)
                            .align(Alignment.TopEnd),
                    ) {
                        Text(
                            text = meme.emoji.ifBlank { "🎴" },
                            modifier = Modifier.padding(4.dp),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 4.dp)) {
                Text(
                    text = meme.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.combinedClickable(
                        onClick = { onOpen(meme) },
                        onLongClick = { onOpen(meme) },
                    ),
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TagPill(text = meme.categoryLabel, emphasized = true)
                    TagPill(text = meme.situation)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onCopy(meme) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) { Text("복사", style = MaterialTheme.typography.labelSmall) }
                    TextButton(
                        onClick = { state.share(meme) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) { Text("공유", style = MaterialTheme.typography.labelSmall) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { state.toggleFavorite(meme) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (state.isFavorite(meme)) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (state.isFavorite(meme)) "즐겨찾기 해제" else "즐겨찾기",
                            tint = if (state.isFavorite(meme)) Color(0xFFE64980) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────── 목록 그리드

/**
 * 밈 그리드(2~3열). 한 번에 [pageSize] 개만 그리고, 끝까지 내리면 이어서 더 그린다(페이지네이션).
 * 화면을 떠날 때 그려 둔 메모리 캐시를 조금 돌려준다.
 */
@Composable
fun MemeGrid(
    memes: List<Meme>,
    state: MemeAppState,
    onCopy: (Meme) -> Unit,
    onOpen: (Meme) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 2,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    emptyMessage: String = "조건에 맞는 짤이 없어요. 다른 분류나 검색어로 찾아보세요.",
) {
    val gridState = rememberLazyGridState()
    var visibleCount by remember(memes) { mutableIntStateOf(minOf(state.pageSize, memes.size)) }
    val firstId = memes.firstOrNull()?.id

    // 목록이 통째로 바뀌었을 때만 맨 위로 올린다(인터넷 결과가 뒤에 붙을 때 화면이 튀지 않게).
    LaunchedEffect(firstId) {
        visibleCount = minOf(state.pageSize, memes.size)
        if (firstId != null) gridState.scrollToItem(0)
    }
    LaunchedEffect(memes.size) {
        if (visibleCount > memes.size) visibleCount = memes.size
    }
    LaunchedEffect(gridState, memes, state.pageSize) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastIndex ->
                if (lastIndex >= visibleCount - 4 && visibleCount < memes.size) {
                    visibleCount = minOf(visibleCount + state.pageSize, memes.size)
                }
            }
    }

    if (memes.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            header?.invoke()
            EmptyHint(emptyMessage, modifier = Modifier.padding(top = 12.dp))
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (header != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { header() }
        }
        items(memes.take(visibleCount), key = { it.id }) { meme ->
            MemeCard(
                meme = meme,
                state = state,
                onCopy = onCopy,
                onOpen = onOpen,
                modifier = Modifier.animateItem(),
            )
        }
        if (footer != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { footer() }
        }
    }
}

// ─────────────────────────────────────────────────────────────── 가로 추천 띠

/** 문장 분석 추천 띠(3~6개). 카드를 살짝 옆으로 넘겨 고른다. */
@Composable
fun RecommendationStrip(
    suggestions: List<MemeSuggestion>,
    state: MemeAppState,
    onCopy: (Meme) -> Unit,
    onOpen: (Meme) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (suggestions.isEmpty()) return
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        items(suggestions, key = { it.meme.id }) { suggestion ->
            MiniMemeCard(
                meme = suggestion.meme,
                state = state,
                onClick = { onCopy(suggestion.meme) },
                onLongClick = { onOpen(suggestion.meme) },
            )
        }
    }
}

@Composable
fun MiniMemeCard(
    meme: Meme,
    state: MemeAppState,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MemeThumb(
            meme = meme,
            px = if (state.dataSaver) 96 else 192,
            autoLoad = state.shouldAutoLoadImage(meme),
            allowNetwork = state.shouldAutoLoadImage(meme),
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            corner = 14.dp,
        )
        Text(
            text = meme.title,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
        Text(
            text = if (meme.isOnline) "🌐 인터넷" else meme.countryLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

// ─────────────────────────────────────────────────────────────── 분류 칩

@Composable
fun CategoryChips(
    categories: List<MemeCategory>,
    selected: String?,
    onSelect: (String?) -> Unit,
    showAll: Boolean = true,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showAll) {
            item {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text("전체") },
                )
            }
        }
        items(categories, key = { it.label }) { category ->
            FilterChip(
                selected = selected == category.label,
                onClick = { onSelect(if (selected == category.label) null else category.label) },
                label = { Text(category.chipLabel) },
            )
        }
    }
}
