package com.kkabi.kmeme.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.image.RemoteMemeImageLoader
import com.kkabi.kmeme.service.MemeOverlayService
import kotlinx.coroutines.delay

/**
 * 설정 화면.
 *
 * 한국/해외 우선 추천, 추천 자동 표시, 이미지 자동 로딩, 데이터 절약,
 * 최근 사용·즐겨찾기 비우기, 앱 버전, 그리고 밈 키보드·플로팅 패널 설정.
 */
@Composable
fun SettingsScreen(state: MemeAppState, onBack: () -> Unit) {
    val context = LocalContext.current

    var overlayAllowed by remember { mutableStateOf(canDrawOverlays(context)) }
    var keyboardEnabled by remember { mutableStateOf(isMemeKeyboardEnabled(context)) }
    var keyboardSelected by remember { mutableStateOf(isMemeKeyboardSelected(context)) }
    var overlayShowing by remember { mutableStateOf(MemeOverlayService.isShowing) }
    var cacheInfo by remember { mutableStateOf(RemoteMemeImageLoader.cacheStats(context)) }

    // 설정 화면에 다녀오면 값이 바뀌므로 화면이 떠 있는 동안 계속 확인한다.
    LaunchedEffect(Unit) {
        while (true) {
            overlayAllowed = canDrawOverlays(context)
            keyboardEnabled = isMemeKeyboardEnabled(context)
            keyboardSelected = isMemeKeyboardSelected(context)
            overlayShowing = MemeOverlayService.isShowing
            state.refreshConnectivity()
            delay(700)
        }
    }

    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("← 뒤로", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "v$versionName",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionHeader(title = "설정", subtitle = "추천 방식과 표시 방법을 바꿉니다")
        }

        item { SectionLabel("추천") }
        item {
            SettingsCard {
                SwitchRow(
                    title = "한국 밈 우선 추천",
                    description = "같은 문장이면 한국 밈을 먼저 보여 줍니다",
                    checked = state.preferKorean,
                    onCheckedChange = { state.updatePreferKorean(it) },
                )
                HorizontalDivider()
                SwitchRow(
                    title = "해외 밈 우선 추천",
                    description = "Reaction·Gaming 같은 해외 밈을 먼저 보여 줍니다",
                    checked = state.preferGlobal,
                    onCheckedChange = { state.updatePreferGlobal(it) },
                )
                HorizontalDivider()
                SwitchRow(
                    title = "추천 밈 자동 표시",
                    description = "검색어가 문장과 비슷하면 밈 키보드·플로팅 패널 위에 추천 띠를 함께 보여 줍니다",
                    checked = state.autoSuggest,
                    onCheckedChange = { state.updateAutoSuggest(it) },
                )
            }
        }

        item { SectionLabel("화면·데이터") }
        item {
            SettingsCard {
                SwitchRow(
                    title = "이미지 자동 로딩",
                    description = "끄면 짤을 눌러야 그림을 그립니다(메모리·배터리 절약)",
                    checked = state.imageAutoLoad,
                    onCheckedChange = { state.updateImageAutoLoad(it) },
                )
                HorizontalDivider()
                SwitchRow(
                    title = "데이터 절약 모드",
                    description = "썸네일을 작게 그리고 한 번에 적게 불러옵니다. 인터넷 검색은 Wi-Fi일 때만 자동으로 합니다",
                    checked = state.dataSaver,
                    onCheckedChange = { state.updateDataSaver(it) },
                )
            }
        }

        item { SectionLabel("인터넷 검색") }
        item {
            SettingsCard {
                Column(modifier = Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("지금 연결", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = when {
                            !state.networkAvailable -> "오프라인 · 저장해 둔 인터넷 짤만 보여 줍니다"
                            state.wifiAvailable -> "Wi-Fi 에 연결됨 · 데이터 절약 모드에서도 자동으로 찾습니다"
                            else -> "모바일 데이터 · 데이터 절약 모드에서는 [인터넷에서 찾기]를 눌러야 합니다"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
                Text(
                    text = "인터넷 검색은 API 키 없이 쓸 수 있는 공개 API(Imgflip · memegen.link · Openverse)를 씁니다. " +
                        "내장 밈 160종은 인터넷 없이도 그대로 동작하고, 검색어는 매칭에만 쓰고 서버에 남기지 않습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("인터넷 짤 이미지 캐시", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${cacheInfo.first}장 · ${"%.1f".format(cacheInfo.second / 1024f / 1024f)}MB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            state.clearOnlineImageCache()
                            cacheInfo = RemoteMemeImageLoader.cacheStats(context)
                        },
                        shape = RoundedCornerShape(50),
                    ) { Text("비우기") }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("인터넷 짤 정보", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${state.remoteStore.all().size}개 저장됨(즐겨찾기·최근 사용에서 다시 열 수 있게)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            state.remoteStore.clear()
                            state.toast("저장한 인터넷 짤 정보를 지웠어요")
                        },
                        shape = RoundedCornerShape(50),
                    ) { Text("지우기") }
                }
            }
        }

        item { SectionLabel("밈 키보드 · 플로팅 패널") }
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "다른 앱 입력창을 읽지 않습니다",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "접근성 권한 대신, 사용자가 키보드를 [까비 밈짤 키보드]로 바꾸면 그 앱에서 밈을 바로 넣을 수 있어요. " +
                            "키보드를 쓰기 싫으면 플로팅 패널만 띄워 밈을 복사해도 됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            PermissionCard(
                title = "까비 밈짤 키보드",
                granted = keyboardEnabled,
                grantLabel = if (keyboardEnabled) "키보드 전환" else "키보드 켜기",
                onGrant = {
                    if (keyboardEnabled) showKeyboardPicker(context) else openKeyboardSettings(context)
                },
                description = when {
                    keyboardSelected -> "지금 이 키보드를 쓰고 있어요. 어떤 앱에서든 밈을 바로 넣을 수 있습니다."
                    keyboardEnabled -> "켜져 있어요. [키보드 전환]을 눌러 [까비 밈짤 키보드]를 고르세요."
                    else -> "설정 → 언어 및 입력 → 키보드 목록에서 [까비 밈짤 키보드]를 켜 주세요."
                },
            )
        }
        item {
            PermissionCard(
                title = "플로팅 패널 (다른 앱 위에 표시)",
                granted = overlayAllowed,
                grantLabel = "권한 설정 열기",
                onGrant = { openOverlayPermissionSettings(context) },
                description = "키보드를 바꾸지 않아도 화면 위에 뜨는 작은 패널에서 밈을 검색·복사·공유할 수 있어요.",
            )
        }
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (overlayAllowed) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = if (overlayAllowed) "플로팅 패널을 띄울 수 있어요" else "권한 하나만 켜면 바로 쓸 수 있어요",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            keyboardSelected -> "지금 밈 키보드로 쓰는 중입니다. 다른 앱 입력창에서 [😂 밈] 영역을 그대로 쓰세요."
                            overlayShowing -> "지금 플로팅 패널이 떠 있어요. 다른 앱 위에서 밈을 고르고 복사할 수 있습니다."
                            overlayAllowed -> "[플로팅 패널 띄우기]를 누르면 다른 앱 위에 패널이 뜹니다."
                            else -> "키보드를 켜거나, 위의 플로팅 패널 권한을 허용해 주세요."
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
                        if (overlayAllowed) {
                            state.prefs.overlaySuppressedUntil = 0L
                            MemeOverlayService.start(context, openBoard = true)
                        } else {
                            openOverlayPermissionSettings(context)
                        }
                    },
                ) { Text("플로팅 패널 띄우기") }
                OutlinedButton(
                    onClick = { MemeOverlayService.stop(context) },
                    enabled = overlayShowing,
                ) { Text("끄기") }
            }
        }

        item { SectionLabel("데이터 관리") }
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("최근 사용 기록 삭제", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${state.recents.size}개 저장됨(최대 100개)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { state.clearRecents() },
                        enabled = state.recents.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                    ) { Text("삭제") }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("즐겨찾기 초기화", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${state.favorites.size}개 담김",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { state.clearFavorites() },
                        enabled = state.favorites.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                    ) { Text("초기화") }
                }
            }
        }

        item {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "입력한 글은 저장하지 않습니다",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "앱 안 검색창·밈 키보드 검색줄에 쓴 문장은 그 자리에서 짤을 고르는 데만 쓰고 버립니다. " +
                            "읽은 글을 서버에 남기지 않고, 다른 앱의 입력 내용을 몰래 읽지도 않아요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Text(
                text = "까비 밈짤 · 앱 버전 v$versionName",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
