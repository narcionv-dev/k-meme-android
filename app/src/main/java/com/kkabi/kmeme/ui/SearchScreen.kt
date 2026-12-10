@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.kkabi.kmeme.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeMatcher
import com.kkabi.kmeme.core.OnlinePolicies
import com.kkabi.kmeme.core.WebMemeParser
import kotlinx.coroutines.delay

/** 자연어 검색 예시(계획안의 검색 문장들). */
private val SEARCH_EXAMPLES = listOf(
    "어이없는 표정", "퇴근", "실수했을 때", "친구가 거짓말할 때",
    "웃긴 외국인 반응", "충격받은 표정", "화났을 때", "게임에서 졌을 때",
)

/** 검색 범위: 앱 안 160종 + 인터넷을 함께 / 앱 안만 / 인터넷만. */
enum class SearchSource(val label: String) {
    ALL("전체"),
    BUILTIN("내장 밈"),
    ONLINE("🌐 인터넷"),
}

/**
 * 밈 검색 화면.
 *
 * 자연어로 문장을 넣으면 유사 의미·분류·국가까지 보고 관련도 순으로 준다.
 * 여기에 더해 공개 API(Imgflip·memegen.link·Openverse)로 **인터넷 밈**도 함께 찾아,
 * 내장 밈과 구분해서(🌐 인터넷 뱃지) 보여 준다. 오른쪽 위 🎲 는 지금 검색어에 맞는 랜덤 밈을 연다.
 *
 * 설정의 `데이터 절약 모드`가 켜져 있으면 Wi-Fi 일 때만 자동으로 찾고, 그 밖에는
 * [🌐 인터넷에서 찾기]를 눌러야 찾는다(데이터 사용을 사용자가 정하게).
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
    var source by remember { mutableStateOf(SearchSource.ALL) }

    val analysis = remember(query, country, state.favorites, state.recents, state.preferredCountry) {
        MemeMatcher.search(
            query = query,
            country = country,
            recentIds = state.recents,
            favoriteIds = state.favorites,
            preferredCountry = state.preferredCountry,
        )
    }
    val localResults = remember(analysis) { analysis.map { it.meme } }

    // 검색어가 바뀌면 살짝 기다렸다가 인터넷에서도 찾는다(타자마다 요청하지 않게).
    LaunchedEffect(query, source, state.dataSaver, state.wifiAvailable) {
        state.refreshConnectivity()
        if (source == SearchSource.BUILTIN) return@LaunchedEffect
        if (query.trim().isEmpty()) {
            // 🌐 탭에 처음 들어오면 인기 템플릿으로 채워 둔다.
            if (source == SearchSource.ONLINE && state.online.memes.isEmpty() && !state.online.loading) {
                state.loadOnlinePopular()
            }
            return@LaunchedEffect
        }
        if (query.trim().length < OnlinePolicies.MIN_AUTO_QUERY_LENGTH) return@LaunchedEffect
        delay(500)
        state.searchOnline(query)
    }

    val onlineMemes = state.online.memes
    val display = remember(query, country, source, localResults, onlineMemes) {
        when (source) {
            SearchSource.BUILTIN ->
                if (query.isBlank()) MemeCatalog.byCountry(country ?: MemeCountry.KOREA) else localResults

            SearchSource.ONLINE -> onlineMemes

            SearchSource.ALL -> when {
                query.isBlank() -> MemeCatalog.byCountry(country ?: MemeCountry.KOREA)
                else -> WebMemeParser.merge(localResults, onlineMemes)
            }
        }
    }

    fun openRandom() {
        val pool = if (source == SearchSource.ONLINE) onlineMemes else MemeCatalog.memes
        val meme = MemeMatcher.randomMeme(
            query = query,
            country = country,
            recentIds = state.recents,
            favoriteIds = state.favorites,
            preferredCountry = state.preferredCountry,
        ) ?: pool.randomOrNull()
        if (meme != null) onOpenMeme(meme) else state.toast("랜덤으로 고를 짤이 없어요")
    }

    MemeGrid(
        memes = display,
        state = state,
        onCopy = onCopy,
        onOpen = onOpenMeme,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
        emptyMessage = when {
            source == SearchSource.ONLINE && state.online.loading ->
                "인터넷에서 찾는 중이에요…"

            source == SearchSource.ONLINE && query.isBlank() ->
                "인터넷 인기 템플릿을 불러오는 중이거나 받지 못했어요.\n검색어를 넣거나 [🌐 인터넷에서 찾기]를 눌러 보세요."

            source == SearchSource.ONLINE ->
                "인터넷에서 찾은 짤이 없어요.\n다른 낱말로 찾아보거나 [내장 밈]을 함께 보세요."

            else -> "조건에 맞는 짤이 없어요. 다른 분류나 검색어로 찾아보세요."
        },
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "밈 검색",
                    subtitle = "내장 밈 160종 + 인터넷 검색 (예: 친구가 거짓말할 때)",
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

                // 검색 범위: 전체 / 내장 / 인터넷
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SearchSource.entries.forEach { item ->
                        FilterChip(
                            selected = source == item,
                            onClick = { source = item },
                            label = { Text(item.label) },
                        )
                    }
                }

                if (source != SearchSource.ONLINE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = country == null,
                            onClick = { country = null },
                            label = { Text("한국+해외") },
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
                }

                if (source != SearchSource.BUILTIN) {
                    OnlineStatusRow(
                        state = state,
                        query = query,
                        onSearchNow = { state.searchOnline(query, force = true) },
                    )
                }

                if (query.isNotBlank() && analysis.isNotEmpty() && source != SearchSource.ONLINE) {
                    val intents = remember(query) { MemeMatcher.analyze(query, limit = 1).intents }
                    if (intents.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                    val onlineCount = onlineMemes.size
                    SectionLabel(
                        title = "검색 결과",
                        trailing = if (source == SearchSource.ONLINE) {
                            "${display.size}개"
                        } else {
                            "내장 ${localResults.size} · 🌐 인터넷 $onlineCount"
                        },
                    )
                }
            }
        },
    )
}

/**
 * 인터넷 검색 상태 줄: 진행 중 / 건너뜀(데이터 절약) / 실패·안내 / 결과 개수.
 * 실패해도 앱 안 결과는 그대로 보이므로, 여기서는 이유만 조용히 알려 준다.
 */
@Composable
private fun OnlineStatusRow(
    state: MemeAppState,
    query: String,
    onSearchNow: () -> Unit,
) {
    val online = state.online
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (online.loading) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "인터넷에서 찾는 중…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (online.memes.isNotEmpty()) {
                Text(
                    text = "🌐 인터넷에서 ${online.memes.size}개 찾음" + if (online.fromCache) " (저장해 둔 목록)" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onSearchNow) { Text("다시 찾기") }
            } else {
                Text(
                    text = OnlinePolicies.onlineHint(state.dataSaver, state.wifiAvailable),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onSearchNow,
                    shape = RoundedCornerShape(50),
                ) { Text("🌐 인터넷에서 찾기") }
            }
        }

        online.skipped?.let { message ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "📶 $message",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSearchNow, enabled = query.isNotBlank()) { Text("그래도 찾기") }
            }
        }

        // 실패·빈 결과 안내(한 줄씩, 눈에 띄지 않게)
        online.notices.take(3).forEach { notice ->
            Text(
                text = "· $notice",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (state.dataSaver && online.memes.isNotEmpty()) {
            Text(
                text = "데이터 절약 모드: 인터넷 짤 그림은 눌러야 받아요",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
