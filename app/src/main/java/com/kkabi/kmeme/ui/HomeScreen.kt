@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.kkabi.kmeme.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCategories
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeMatcher
import com.kkabi.kmeme.service.MemeOverlayService
import java.time.LocalDate

/** "지금 쓰는 문장" 상자에 넣어 둔 예시 문장. 눌러서 바로 추천을 볼 수 있다. */
private val SENTENCE_EXAMPLES = listOf(
    "아 진짜 어이없네", "ㅋㅋㅋㅋ", "미안해", "뭐라고?",
    "퇴근하고 싶다", "대박", "진짜?",
)

/**
 * 홈 / 추천 화면.
 *
 * 1) 지금 쓰는 문장 → 문장 분석 추천(3~6개)
 * 2) 오늘의 짤
 * 3) 🔥 지금 많이 쓰는 밈
 * 4) 분류 바로가기
 */
@Composable
fun HomeScreen(
    state: MemeAppState,
    onOpenSearch: (String) -> Unit,
    onOpenMeme: (Meme) -> Unit,
    onCopy: (Meme) -> Unit,
    onOpenCountry: (MemeCountry, String?) -> Unit,
    onOpenKeyboard: () -> Unit,
) : Unit {
    var sentence by remember { mutableStateOf("") }
    var todaySeed by remember { mutableIntStateOf(0) }

    val today = remember(todaySeed) {
        MemeCatalog.pickOfTheDay(LocalDate.now().toEpochDay().toInt() + todaySeed)
    }
    val analysis = remember(sentence, state.favorites, state.recents, state.preferredCountry) {
        if (sentence.isBlank()) null
        else MemeMatcher.analyze(
            input = sentence,
            recentIds = state.recents,
            favoriteIds = state.favorites,
            preferredCountry = state.preferredCountry,
        )
    }
    val popular = remember { MemeCatalog.popular(12) }
    val hotKorean = remember { MemeCatalog.popular(60).filter { it.country == MemeCountry.KOREA }.take(10) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(
                title = "까비 밈짤",
                subtitle = "쓰던 말 그대로, 바로 보낼 짤",
            )
        }

        item {
            SentenceCard(
                sentence = sentence,
                onSentenceChange = { sentence = it },
                analysisLabel = analysis?.label.orEmpty(),
                analysisEmoji = analysis?.emoji.orEmpty(),
                suggestions = analysis?.suggestions.orEmpty(),
                state = state,
                onCopy = onCopy,
                onOpenMeme = onOpenMeme,
                onOpenSearch = onOpenSearch,
            )
        }

        item { SectionLabel("오늘의 짤", "매일 바뀜") }
        item {
            TodayCard(
                meme = today,
                state = state,
                onCopy = onCopy,
                onOpenMeme = onOpenMeme,
                onNext = { todaySeed += 1 },
            )
        }

        item {
            SectionLabel("🔥 지금 많이 쓰는 밈", "${popular.size}개")
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(popular, key = { "popular-${it.id}" }) { meme ->
                    MiniMemeCard(
                        meme = meme,
                        state = state,
                        onClick = { onCopy(meme) },
                        onLongClick = { onOpenMeme(meme) },
                    )
                }
            }
        }

        item { SectionLabel("한국 밈", "13개 분류") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MemeCategories.korean, key = { "k-${it.label}" }) { category ->
                    SmallCategoryChip(category.chipLabel) { onOpenCountry(MemeCountry.KOREA, category.label) }
                }
            }
        }

        item { SectionLabel("해외 밈", "12개 분류") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MemeCategories.global, key = { "g-${it.label}" }) { category ->
                    SmallCategoryChip(category.chipLabel) { onOpenCountry(MemeCountry.GLOBAL, category.label) }
                }
            }
        }

        item { SectionLabel("직장인 인기", "퇴근·야근·회사") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(hotKorean, key = { "hot-${it.id}" }) { meme ->
                    MiniMemeCard(
                        meme = meme,
                        state = state,
                        onClick = { onCopy(meme) },
                        onLongClick = { onOpenMeme(meme) },
                    )
                }
            }
        }

        item {
            KeyboardPanelBanner(onOpen = onOpenKeyboard, onOpenSearch = { onOpenSearch("") })
        }    }
}

@Composable
private fun SmallCategoryChip(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.clip(RoundedCornerShape(50)).combinedClickable(onClick = onClick),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun SentenceCard(
    sentence: String,
    onSentenceChange: (String) -> Unit,
    analysisLabel: String,
    analysisEmoji: String,
    suggestions: List<com.kkabi.kmeme.core.MemeSuggestion>,
    state: MemeAppState,
    onCopy: (Meme) -> Unit,
    onOpenMeme: (Meme) -> Unit,
    onOpenSearch: (String) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "지금 쓰는 문장",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = sentence,
                onValueChange = onSentenceChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text("예: 아 진짜 어이없네") },
                trailingIcon = {
                    TextButton(onClick = { onOpenSearch(sentence) }) { Text("검색") }
                },
            )

            if (suggestions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$analysisEmoji $analysisLabel",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${suggestions.size}개 추천",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                RecommendationStrip(
                    suggestions = suggestions,
                    state = state,
                    onCopy = onCopy,
                    onOpen = onOpenMeme,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "카드를 누르면 복사, 길게 누르면 상세",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (sentence.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                EmptyHint("이 문장에 맞는 짤이 아직 없어요. 다른 낱말로 해 보세요.")
            } else {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SENTENCE_EXAMPLES, key = { "ex-$it" }) { example ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(50)).combinedClickable(
                                onClick = { onSentenceChange(example) },
                            ),
                        ) {
                            Text(
                                text = example,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayCard(
    meme: Meme,
    state: MemeAppState,
    onCopy: (Meme) -> Unit,
    onOpenMeme: (Meme) -> Unit,
    onNext: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column {
            Box {
                MemeThumb(
                    meme = meme,
                    px = 512,
                    autoLoad = state.imageAutoLoad,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.15f)
                        .combinedClickable(onClick = { onCopy(meme) }, onLongClick = { onOpenMeme(meme) }),
                    corner = 0.dp,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(10.dp)
                        .align(Alignment.TopStart),
                ) {
                    Text(
                        text = "오늘의 짤",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = meme.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "\"${meme.caption}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TagPill(meme.countryLabel)
                    TagPill(meme.categoryLabel, emphasized = true)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { onCopy(meme) }) { Text("복사") }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = { state.share(meme) }) { Text("공유") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onNext) { Text("다른 짤") }
                }
            }
        }
    }
}

@Composable
private fun KeyboardPanelBanner(onOpen: () -> Unit, onOpenSearch: () -> Unit) {
    val context = LocalContext.current
    var keyboardEnabled by remember { mutableStateOf(isMemeKeyboardEnabled(context)) }
    var overlayAllowed by remember { mutableStateOf(canDrawOverlays(context)) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "⌨️ 밈 키보드 · 플로팅 패널",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = "키보드를 [까비 밈짤 키보드]로 바꾸면 카톡·문자·DM 어디서든 밈을 바로 넣을 수 있어요. " +
                    "키보드 없이 화면 위 패널로 복사·공유만 해도 됩니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (keyboardEnabled) showKeyboardPicker(context) else openKeyboardSettings(context)
                        keyboardEnabled = isMemeKeyboardEnabled(context)
                    },
                ) { Text(if (keyboardEnabled) "키보드 전환" else "키보드 켜기") }
                OutlinedButton(
                    onClick = {
                        if (overlayAllowed) {
                            MemeOverlayService.start(context, openBoard = true)
                        } else {
                            openOverlayPermissionSettings(context)
                        }
                        overlayAllowed = canDrawOverlays(context)
                    },
                ) { Text(if (overlayAllowed) "플로팅 패널" else "패널 권한") }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpen) { Text("키보드 미리보기") }
                OutlinedButton(onClick = onOpenSearch) { Text("밈 검색") }
            }
        }
    }
}
