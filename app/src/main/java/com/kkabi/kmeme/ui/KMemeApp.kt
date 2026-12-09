package com.kkabi.kmeme.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeMatcher
import com.kkabi.kmeme.data.MemePrefs
import com.kkabi.kmeme.image.MemeImageRenderer
import com.kkabi.kmeme.image.MemeShare
import com.kkabi.kmeme.service.MemeOverlayService
import com.kkabi.kmeme.service.MemeSuggestionBus
import kotlinx.coroutines.delay
import java.time.LocalDate

private val KMemeColors = lightColorScheme(
    primary = Color(0xFFF08C00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE8A8),
    onPrimaryContainer = Color(0xFF3B2A00),
    secondary = Color(0xFF6B4EFF),
    secondaryContainer = Color(0xFFE7DEFF),
    onSecondaryContainer = Color(0xFF1E0B4A),
    background = Color(0xFFFFFBF2),
    onBackground = Color(0xFF221F17),
    surface = Color.White,
    onSurface = Color(0xFF221F17),
    surfaceVariant = Color(0xFFF3EDE1),
    onSurfaceVariant = Color(0xFF6C6559),
)

/**
 * 앱 화면.
 *
 * 1) 짤 찾기 — 검색·상황별 추천·오늘의 짤, 카드에서 바로 복사/공유/즐겨찾기
 * 2) 보관함 — 즐겨찾기와 최근 사용
 * 3) 오버레이 — 권한 상태·켜기·테스트 상자
 */
@Composable
fun KMemeApp() {
    val context = LocalContext.current
    val prefs = remember { MemePrefs.of(context) }

    var favorites by remember { mutableStateOf(prefs.favorites) }
    var recents by remember { mutableStateOf(prefs.recents) }
    var tab by remember { mutableIntStateOf(0) }

    val onCopy: (Meme) -> Unit = { meme ->
        MemeShare.copyToClipboard(context, meme)
        recents = prefs.recents
    }
    val onShare: (Meme) -> Unit = { meme ->
        MemeShare.share(context, meme)
        recents = prefs.recents
    }
    val onToggleFavorite: (Meme) -> Unit = { meme ->
        prefs.toggleFavorite(meme.id)
        favorites = prefs.favorites
    }

    MaterialTheme(colorScheme = KMemeColors) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        label = { Text("짤 찾기") },
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Filled.Favorite, contentDescription = null) },
                        label = { Text("보관함") },
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text("오버레이") },
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (tab) {
                    0 -> FindTab(
                        favorites = favorites,
                        recents = recents,
                        onCopy = onCopy,
                        onShare = onShare,
                        onToggleFavorite = onToggleFavorite,
                    )

                    1 -> LibraryTab(
                        favorites = favorites,
                        recents = recents,
                        onCopy = onCopy,
                        onShare = onShare,
                        onToggleFavorite = onToggleFavorite,
                    )

                    else -> OverlayTab()
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────── 짤 찾기

@Composable
private fun FindTab(
    favorites: Set<String>,
    recents: List<String>,
    onCopy: (Meme) -> Unit,
    onShare: (Meme) -> Unit,
    onToggleFavorite: (Meme) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var situation by remember { mutableStateOf<String?>(null) }
    var todaySeed by remember { mutableIntStateOf(0) }

    val today = remember(todaySeed) {
        MemeCatalog.pickOfTheDay(LocalDate.now().toEpochDay().toInt() + todaySeed)
    }
    val suggestions = remember(query, recents, favorites) {
        if (query.isBlank()) emptyList()
        else MemeMatcher.suggest(query, recents, favorites, limit = 8)
    }
    val shown = remember(situation) { MemeCatalog.bySituation(situation) }
    val recentMemes = remember(recents) { MemeCatalog.byIds(recents).take(10) }
    val favoriteMemes = remember(favorites) {
        MemeCatalog.memes.filter { it.id in favorites }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionHeader(
                title = "까비 밈짤",
                subtitle = "입력창에 쓰던 말 그대로, 바로 보낼 짤",
            )
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("낱말·초성 검색 (퇴근, ㅌㄱ, 치킨)") },
            )
        }

        if (suggestions.isNotEmpty()) {
            item { SectionLabel("추천", "${suggestions.size}개") }
            items(suggestions, key = { "sugg-${it.meme.id}" }) { suggestion ->
                MemeRow(
                    meme = suggestion.meme,
                    badge = suggestion.matchedKeywords.firstOrNull(),
                    isFavorite = suggestion.meme.id in favorites,
                    onCopy = onCopy,
                    onShare = onShare,
                    onToggleFavorite = onToggleFavorite,
                )
            }
        } else if (query.isNotBlank()) {
            item {
                val letterCount = query.count { it.isLetterOrDigit() }
                if (letterCount < MemeMatcher.MIN_INPUT_LENGTH) {
                    EmptyHint("두 글자부터 추천해요. 한 글자로는 아무 짤이나 걸리기 쉬워요.")
                } else {
                    EmptyHint("‘$query’에 맞는 짤을 못 찾았어요.\n다른 낱말이나 초성으로 해 보세요.")
                }
            }
        } else {
            item { SectionLabel("오늘의 짤") }
            item {
                MemeRow(
                    meme = today,
                    badge = "오늘의 짤",
                    isFavorite = today.id in favorites,
                    onCopy = onCopy,
                    onShare = onShare,
                    onToggleFavorite = onToggleFavorite,
                    large = true,
                )
            }
            item {
                OutlinedButton(onClick = { todaySeed += 1 }) { Text("다른 짤 보기") }
            }

            if (recentMemes.isNotEmpty()) {
                item { SectionLabel("최근 사용") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(recentMemes, key = { "recent-${it.id}" }) { meme ->
                            MiniMemeCard(meme = meme, onClick = { onCopy(meme) })
                        }
                    }
                }
            }

            if (favoriteMemes.isNotEmpty()) {
                item { SectionLabel("즐겨찾기", "${favoriteMemes.size}개") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(favoriteMemes, key = { "fav-${it.id}" }) { meme ->
                            MiniMemeCard(meme = meme, onClick = { onCopy(meme) })
                        }
                    }
                }
            }

            item { SectionLabel("상황으로 찾기") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = situation == null,
                            onClick = { situation = null },
                            label = { Text("전체") },
                        )
                    }
                    items(MemeCatalog.situations) { name ->
                        FilterChip(
                            selected = situation == name,
                            onClick = { situation = if (situation == name) null else name },
                            label = { Text(name) },
                        )
                    }
                }
            }

            items(shown, key = { "all-${it.id}" }) { meme ->
                MemeRow(
                    meme = meme,
                    badge = meme.situation,
                    isFavorite = meme.id in favorites,
                    onCopy = onCopy,
                    onShare = onShare,
                    onToggleFavorite = onToggleFavorite,
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────── 보관함

@Composable
private fun LibraryTab(
    favorites: Set<String>,
    recents: List<String>,
    onCopy: (Meme) -> Unit,
    onShare: (Meme) -> Unit,
    onToggleFavorite: (Meme) -> Unit,
) {
    val favoriteMemes = remember(favorites) { MemeCatalog.memes.filter { it.id in favorites } }
    val recentMemes = remember(recents) { MemeCatalog.byIds(recents) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionHeader(title = "보관함", subtitle = "즐겨찾기와 최근 사용한 짤") }

        item { SectionLabel("즐겨찾기", "${favoriteMemes.size}개") }
        if (favoriteMemes.isEmpty()) {
            item { EmptyHint("아직 즐겨찾기한 짤이 없어요.\n짤 카드의 하트를 눌러 담아 두세요.") }
        } else {
            items(favoriteMemes, key = { "fav-${it.id}" }) { meme ->
                MemeRow(
                    meme = meme,
                    badge = meme.situation,
                    isFavorite = true,
                    onCopy = onCopy,
                    onShare = onShare,
                    onToggleFavorite = onToggleFavorite,
                )
            }
        }

        item { HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp)) }
        item { SectionLabel("최근 사용", "${recentMemes.size}개") }
        if (recentMemes.isEmpty()) {
            item { EmptyHint("복사하거나 공유한 짤이 여기에 쌓여요.") }
        } else {
            items(recentMemes, key = { "recent-${it.id}" }) { meme ->
                MemeRow(
                    meme = meme,
                    badge = "최근",
                    isFavorite = meme.id in favorites,
                    onCopy = onCopy,
                    onShare = onShare,
                    onToggleFavorite = onToggleFavorite,
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────── 오버레이

@Composable
private fun OverlayTab() {
    val context = LocalContext.current
    val prefs = remember { MemePrefs.of(context) }

    var overlayAllowed by remember { mutableStateOf(canDrawOverlays(context)) }
    var accessibilityOn by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    var overlayShowing by remember { mutableStateOf(MemeOverlayService.isShowing) }

    // 설정 화면에 다녀오면 값이 바뀌므로 화면이 떠 있는 동안 계속 확인한다.
    LaunchedEffect(Unit) {
        while (true) {
            overlayAllowed = canDrawOverlays(context)
            accessibilityOn = isAccessibilityServiceEnabled(context)
            overlayShowing = MemeOverlayService.isShowing
            delay(700)
        }
    }

    var testText by remember { mutableStateOf("") }
    val testSuggestions = remember(testText) {
        MemeMatcher.suggest(testText, prefs.recents, prefs.favorites, limit = 6)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionHeader(
                title = "오버레이 설정",
                subtitle = "카톡 입력창에 쓰는 순간, 짤 추천 띠가 뜹니다",
            )
        }

        item {
            PermissionCard(
                title = "다른 앱 위에 표시",
                granted = overlayAllowed,
                grantLabel = "권한 설정 열기",
                onGrant = { openOverlayPermissionSettings(context) },
            )
        }
        item {
            PermissionCard(
                title = "접근성 서비스",
                granted = accessibilityOn,
                grantLabel = "접근성 설정 열기",
                onGrant = { openAccessibilitySettings(context) },
                description = "설정 → 접근성 → 설치된 앱 → 까비 밈짤 추천 순서로 켜 주세요.",
            )
        }

        item {
            val ready = overlayAllowed && accessibilityOn
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (ready) Color(0xFFE8F8EE) else Color(0xFFFFF3D6),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = if (ready) "준비 완료!" else "권한 두 개만 켜면 바로 쓸 수 있어요",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            ready && overlayShowing -> "지금 추천 띠가 켜져 있어요. 다른 앱 입력창에 2글자부터 쳐 보세요."
                            ready -> "다른 앱 입력창에 2글자부터 치면 추천 띠가 자동으로 떠요."
                            else -> "위 두 항목을 켜 주세요. 켠 뒤 앱으로 돌아오면 자동으로 확인합니다."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        prefs.overlaySuppressedUntil = 0L
                        if (overlayAllowed) {
                            MemeOverlayService.start(context)
                        }
                    },
                    enabled = overlayAllowed,
                ) { Text("추천 띠 시작") }
                OutlinedButton(
                    onClick = { MemeOverlayService.stop(context) },
                    enabled = overlayShowing,
                ) { Text("끄기") }
            }
        }

        item { SectionLabel("테스트 상자") }
        item {
            Column {
                Text(
                    text = "앱 안에서 바로 시험해 볼 수 있어요. 입력하면 아래에 추천이 붙고,",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "‘띄워 보기’를 누르면 실제 오버레이 띠가 화면에 떠요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = testText,
                    onValueChange = { testText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("예: 오늘도 야근… 퇴근은 다음 생에") },
                )
            }
        }
        if (testSuggestions.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(testSuggestions, key = { "test-${it.meme.id}" }) { suggestion ->
                        MiniMemeCard(meme = suggestion.meme, onClick = { MemeShare.copyToClipboard(context, suggestion.meme) })
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        if (!overlayAllowed) {
                            openOverlayPermissionSettings(context)
                            return@Button
                        }
                        prefs.overlaySuppressedUntil = 0L
                        MemeOverlayService.start(context)
                        MemeSuggestionBus.publish(MemeSuggestionBus.Update(testSuggestions))
                    },
                ) { Text("띄워 보기") }
            }
        } else if (testText.isNotBlank()) {
            item { EmptyHint("이 문장에 맞는 짤이 아직 없어요. 다른 낱말로 해 보세요.") }
        }

        item {
            Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFF4F1EA)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("입력한 글은 저장하지 않습니다", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "비밀번호 입력창은 읽지 않고, 읽은 문장은 그 자리에서 매칭에만 쓰고 버립니다. " +
                            "앱 밖으로 보내거나 서버에 남기지 않아요. 오버레이 띠를 닫으면 2분간 다시 뜨지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────── 조각들

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionLabel(title: String, trailing: String? = null) {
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
private fun EmptyHint(message: String) {
    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF4F1EA)) {
        Text(
            text = message,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MemeThumb(meme: Meme, size: androidx.compose.ui.unit.Dp) {
    val bitmap = remember(meme.id, size) { MemeImageRenderer.bitmap(meme, 192) }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = meme.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp)),
    )
}

@Composable
private fun MemeRow(
    meme: Meme,
    badge: String?,
    isFavorite: Boolean,
    onCopy: (Meme) -> Unit,
    onShare: (Meme) -> Unit,
    onToggleFavorite: (Meme) -> Unit,
    large: Boolean = false,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MemeThumb(meme = meme, size = if (large) 108.dp else 84.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (badge != null) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = meme.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = meme.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onCopy(meme) }) { Text("복사") }
                    TextButton(onClick = { onShare(meme) }) { Text("공유") }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { onToggleFavorite(meme) }) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "즐겨찾기 해제" else "즐겨찾기",
                            tint = if (isFavorite) Color(0xFFE64980) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMemeCard(meme: Meme, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MemeThumb(meme = meme, size = 96.dp)
        Text(
            text = meme.title,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
        )
        TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) {
            Text("복사", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionCard(
    title: String,
    granted: Boolean,
    grantLabel: String,
    onGrant: () -> Unit,
    description: String? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                AssistChip(
                    onClick = { },
                    label = { Text(if (granted) "켜짐" else "꺼짐") },
                )
            }
            if (description != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onGrant) { Text(grantLabel) }
        }
    }
}
