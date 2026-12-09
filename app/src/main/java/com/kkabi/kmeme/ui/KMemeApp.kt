package com.kkabi.kmeme.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog

/**
 * 최소 화면 골격: 오늘의 짤 + 상황별 추천 목록.
 * 이미지·저장·공유 같은 실제 밈짤 기능은 까바 파트에서 이 화면 위에 붙인다.
 */
@Composable
fun KMemeApp() {
    MaterialTheme {
        var selectedSituation by remember { mutableStateOf<String?>(null) }
        var todaySeed by remember { mutableIntStateOf(0) }

        val today: Meme = remember(todaySeed) { MemeCatalog.pickOfTheDay(todaySeed) }
        val shown: List<Meme> = remember(selectedSituation) {
            MemeCatalog.bySituation(selectedSituation)
        }

        Scaffold { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "까비 밈짤",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "오늘의 짤과 상황별 추천",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(16.dp))
                MemeCard(meme = today, badge = "오늘의 짤")
                Spacer(Modifier.height(8.dp))
                Button(onClick = { todaySeed += 1 }) {
                    Text("다른 짤 보기")
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = "상황으로 찾기",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedSituation == null,
                            onClick = { selectedSituation = null },
                            label = { Text("전체") },
                        )
                    }
                    items(MemeCatalog.situations) { situation ->
                        FilterChip(
                            selected = selectedSituation == situation,
                            onClick = { selectedSituation = situation },
                            label = { Text(situation) },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(shown, key = { it.id }) { meme ->
                        MemeCard(meme = meme, badge = meme.situation)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemeCard(meme: Meme, badge: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = meme.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = meme.caption,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
