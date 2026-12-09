@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.kkabi.kmeme.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCategories
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeMatcher

/** 자연어 검색 예시(계획안의 검색 문장들). */
private val SEARCH_EXAMPLES = listOf(
    "어이없는 표정", "퇴근", "실수했을 때", "친구가 거짓말할 때",
    "웃긴 외국인 반응", "충격받은 표정", "화났을 때", "게임에서 졌을 때",
)

/**
 * 밈 검색 화면.
 *
 * 자연어로 문장을 넣으면 유사 의미·분류·국가까지 보고 관련도 순으로 준다.
 * 오른쪽 위 🎲 는 지금 검색어에 맞는 랜덤 밈을 연다.
 */
@Composable
fun SearchScreen(
    state: MemeAppState,
    initialQuery: String,
    onOpenMeme: (Meme) -> Unit,
    onCopy: (Meme) -> Unit,
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var country by remember { mutableStateOf<MemeCountry?>(null) }

    val analysis = remember(query, country, state.favorites, state.recents, state.preferredCountry) {
        MemeMatcher.search(
            query = query,
            country = country,
            recentIds = state.recents,
            favoriteIds = state.favorites,
            preferredCountry = state.preferredCountry,
        )
    }
    val results = remember(analysis) { analysis.map { it.meme } }

    fun openRandom() {
        val meme = MemeMatcher.randomMeme(
            query = query,
            country = country,
            recentIds = state.recents,
            favoriteIds = state.favorites,
            preferredCountry = state.preferredCountry,
        )
        if (meme != null) onOpenMeme(meme) else state.toast("랜덤으로 고를 짤이 없어요")
    }

    MemeGrid(
        memes = if (query.isBlank()) MemeCatalog.byCountry(country ?: MemeCountry.KOREA) else results,
        state = state,
        onCopy = onCopy,
        onOpen = onOpenMeme,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "밈 검색",
                    subtitle = "문장으로 찾아도 됩니다 (예: 친구가 거짓말할 때)",
                    trailing = {
                        TextButton(onClick = { openRandom() }) {
                            Text("🎲 랜덤", fontWeight = FontWeight.Bold)
                        }
                    },
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = { Text("🔍", modifier = Modifier.padding(start = 10.dp)) },
                    placeholder = { Text("밈 검색... (낱말·초성·문장)") },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            TextButton(onClick = { query = "" }) { Text("지우기") }
                        }
                    },
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = country == null,
                        onClick = { country = null },
                        label = { Text("전체") },
                    )
                    FilterChip(
                        selected = country == MemeCountry.KOREA,
                        onClick = { country = if (country == MemeCountry.KOREA) null else MemeCountry.KOREA },
                        label = { Text("한국🇰🇷") },
                    )
                    FilterChip(
                        selected = country == MemeCountry.GLOBAL,
                        onClick = { country = if (country == MemeCountry.GLOBAL) null else MemeCountry.GLOBAL },
                        label = { Text("해외🌎") },
                    )
                }

                if (query.isNotBlank() && analysis.isNotEmpty()) {
                    val intents = remember(query) { MemeMatcher.analyze(query, limit = 1).intents }
                    if (intents.isNotEmpty()) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(
                                text = "문장 분석",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = intents.take(2).joinToString(" · ") { "${it.emoji} ${it.label}" },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (query.isBlank()) {
                    Text(
                        text = "이렇게 찾아보세요",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SEARCH_EXAMPLES, key = { "se-$it" }) { example ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clip(RoundedCornerShape(50))
                                    .combinedClickable(onClick = { query = example }),
                            ) {
                                Text(
                                    text = example,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                } else {
                    SectionLabel("검색 결과", "${results.size}개")
                }
            }
        },
    )
}
