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
import com.kkabi.kmeme.service.MemeOverlayService
import kotlinx.coroutines.delay

/**
 * 설정 화면.
 *
 * 한국/해외 우선 추천, 추천 자동 표시, 이미지 자동 로딩, 데이터 절약,
 * 최근 사용·즐겨찾기 비우기, 앱 버전, 그리고 오버레이·접근성 권한.
 */
@Composable
fun SettingsScreen(state: MemeAppState, onBack: () -> Unit) {
    val context = LocalContext.current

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
                    description = "입력창에 글을 쓰면 추천 띠를 자동으로 띄웁니다",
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
                    description = "썸네일을 작게 그리고 한 번에 적게 불러옵니다",
                    checked = state.dataSaver,
                    onCheckedChange = { state.updateDataSaver(it) },
                )
            }
        }

        item { SectionLabel("권한") }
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
                color = if (ready) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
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
                        if (overlayAllowed) {
                            state.prefs.overlaySuppressedUntil = 0L
                            MemeOverlayService.start(context)
                        } else {
                            openOverlayPermissionSettings(context)
                        }
                    },
                ) { Text("추천 띠 시작") }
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
                        text = "비밀번호 입력창은 읽지 않고, 읽은 문장은 그 자리에서 매칭에만 쓰고 버립니다. " +
                            "앱 밖으로 보내거나 서버에 남기지 않아요.",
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
