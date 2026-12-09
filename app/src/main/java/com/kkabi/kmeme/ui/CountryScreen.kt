package com.kkabi.kmeme.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCategories
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeMatcher

/**
 * 한국 밈(13개 분류) / 해외 밈(12개 분류) 화면.
 *
 * 분류 칩을 누르면 그 분류만, 다시 누르면 전체로 돌아온다. 오른쪽 위 🎲 는 이 분류 안의 랜덤 밈.
 */
@Composable
fun CountryScreen(
    country: MemeCountry,
    state: MemeAppState,
    initialCategory: String?,
    onOpenMeme: (Meme) -> Unit,
    onCopy: (Meme) -> Unit,
) {
    var selected by remember(country, initialCategory) {
        mutableStateOf(initialCategory?.takeIf { MemeCategories.isCategory(it) })
    }
    val categories = remember(country) { MemeCatalog.categoriesWithMemes(country) }
    val memes = remember(country, selected) { MemeCatalog.byCategory(selected, country) }
    val title = if (country == MemeCountry.KOREA) "한국 밈" else "해외 밈"
    val subtitle = if (country == MemeCountry.KOREA) {
        "한국 인터넷·예능·드라마·직장인까지 13개 분류"
    } else {
        "Reaction·Funny·Gaming까지 12개 분류"
    }

    MemeGrid(
        memes = memes,
        state = state,
        onCopy = onCopy,
        onOpen = onOpenMeme,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "${country.flag} $title",
                    subtitle = subtitle,
                    trailing = {
                        TextButton(
                            onClick = {
                                val meme = MemeMatcher.randomMeme(
                                    country = country,
                                    category = selected,
                                    recentIds = state.recents,
                                    favoriteIds = state.favorites,
                                    preferredCountry = state.preferredCountry,
                                )
                                if (meme != null) onOpenMeme(meme) else state.toast("랜덤으로 고를 짤이 없어요")
                            },
                        ) { Text("🎲 랜덤", fontWeight = FontWeight.Bold) }
                    },
                )
                CategoryChips(
                    categories = categories,
                    selected = selected,
                    onSelect = { selected = it },
                    showAll = true,
                )
                Text(
                    text = if (selected == null) "${memes.size}개 전체" else "$selected · ${memes.size}개",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        },
    )
}
