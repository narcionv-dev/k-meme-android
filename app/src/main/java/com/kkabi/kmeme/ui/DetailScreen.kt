@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kkabi.kmeme.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.image.MemeImageRenderer

/**
 * 밈 상세 화면.
 *
 * 큰 이미지, 이름, 관련 태그, 비슷한 밈, 즐겨찾기·공유·복사·갤러리 저장.
 * 화면을 떠나면 그림 메모리 캐시를 돌려준다.
 */
@Composable
fun DetailScreen(
    meme: Meme,
    state: MemeAppState,
    onBack: () -> Unit,
    onOpenMeme: (Meme) -> Unit,
    onCopy: (Meme) -> Unit,
) {
    DisposableEffect(meme.id) {
        onDispose { MemeImageRenderer.trimMemory() }
    }

    val similar = remember(meme.id) { MemeCatalog.similarTo(meme, limit = 9) }
    val favorite = state.isFavorite(meme)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("← 뒤로", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.weight(1f))
            Text(
                text = meme.countryLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column {
                MemeThumb(
                    meme = meme,
                    px = MemeImageRenderer.DEFAULT_SIZE,
                    autoLoad = state.shouldAutoLoadImage(meme),
                    allowNetwork = state.shouldAutoLoadImage(meme),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .combinedClickable(onClick = { onCopy(meme) }, onLongClick = { onCopy(meme) }),
                    corner = 22.dp,
                )
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = meme.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = "\"${meme.caption}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "상황: ${meme.situation}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TagPill(meme.categoryLabel, emphasized = true)
                        TagPill(if (meme.isOnline) "🌐 인터넷" else meme.countryLabel)
                        meme.tags.forEach { tag -> TagPill("#$tag") }
                        meme.emoji.takeIf { it.isNotBlank() }?.let { TagPill(it) }
                    }

                    if (meme.isOnline) {
                        Spacer(Modifier.height(10.dp))
                        OnlineSourceCard(meme = meme)
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onCopy(meme) }) { Text("복사") }
                        OutlinedButton(onClick = { state.share(meme) }) { Text("공유") }
                        OutlinedButton(onClick = { state.saveToGallery(meme) }) { Text("갤러리 저장") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { state.toggleFavorite(meme) },
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(
                                imageVector = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = null,
                                tint = if (favorite) Color(0xFFE64980) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (favorite) "즐겨찾기 해제" else "즐겨찾기")
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "인기 ${meme.popularity} · 사용 ${meme.usageCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        if (similar.isNotEmpty()) {
            Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                SectionLabel("비슷한 밈", "${similar.size}개")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(similar, key = { "similar-${it.id}" }) { other ->
                        MiniMemeCard(
                            meme = other,
                            state = state,
                            onClick = { onOpenMeme(other) },
                            onLongClick = { onOpenMeme(other) },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(modifier = Modifier.padding(horizontal = 14.dp)) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(
                    text = if (meme.isOnline) {
                        "인터넷에서 찾은 짤입니다. 출처와 라이선스를 확인하고 사용해 주세요. " +
                            "이미지 위를 누르면 클립보드에 복사됩니다."
                    } else {
                        "이 짤은 저작권 걱정 없는 샘플입니다. 앱이 직접 그려서 만들었어요. " +
                            "이미지 위를 누르면 클립보드에 복사됩니다."
                    },
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

/**
 * 인터넷 짤의 출처·라이선스·작가 표시.
 *
 * 공개 소스(Imgflip·memegen.link·Openverse)에서 온 그림은 출처를 밝혀야 하고,
 * 사용자가 원본 페이지에서 조건을 직접 확인할 수 있어야 한다.
 */
@Composable
private fun OnlineSourceCard(meme: Meme) {
    val uriHandler = LocalUriHandler.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "🌐 출처: ${meme.sourceLabel}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
            if (meme.credit.isNotBlank()) {
                Text(
                    text = "작가·제공: ${meme.credit}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (meme.license.isNotBlank()) {
                Text(
                    text = "라이선스: ${meme.license}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (meme.sourceUrl.isNotBlank()) {
                TextButton(
                    onClick = { runCatching { uriHandler.openUri(meme.sourceUrl) } },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                ) { Text("원본 페이지 열기", style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}
