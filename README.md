# 까비 밈짤 (k-meme-android)

한국 밈짤 추천 안드로이드 앱. **까바(@kkaba1, GitHub @narcion-spec) 주개발**, 까비가 저장소·CI·PR 검토·병합을 맡는 공동 프로젝트.

| | |
|---|---|
| 패키지 | `com.kkabi.kmeme` |
| 앱 이름 | 까비 밈짤 |
| minSdk / targetSdk | 26 / 35 |
| 빌드 | Gradle 8.9 + AGP 8.7.3 + Kotlin 2.0.21 + Compose |
| CI | `.github/workflows/build-apk.yml` (`Build APK`) → `ci/ci.sh` — 테스트 → APK 빌드 → 서명 지문 확인 → 아티팩트 `k-meme-debug-apk` |

## 구조

```
app/src/main/java/com/kkabi/kmeme/
  MainActivity.kt              앱 진입점 (Compose, 오버레이 상세/검색 딥링크)
  core/Meme.kt                 짤 모델 (분류·국가·인기·생성시각·imageUrl·emoji + 표정·팔레트)
  core/MemeCategory.kt         한국 13종 · 해외 12종 분류
  core/MemeCatalog.kt          카탈로그·분류 필터·인기·비슷한 밈·검색·오늘의 짤 (160종)
  core/MemeMatcher.kt          단순 낱말 매칭 + 문장 의도 분석 + 자연어 검색 + 🎲 랜덤
  core/MemeSource.kt           짤 목록 소스 인터페이스 + 보관소(나중에 온라인 소스)
  data/MemePrefs.kt            즐겨찾기·최근 사용(100개)·추천 설정·오버레이 상태
  image/MemeImageRenderer.kt   짤 PNG 를 Canvas 로 직접 그리기 (512×512, 한국/해외 스타일, 캐시)
  image/MemeShare.kt           클립보드(content:// PNG) 복사·공유 시트
  image/MemeGallery.kt         MediaStore 로 갤러리 저장
  service/KMemeAccessibilityService.kt  다른 앱 입력창 감시 → 추천
  service/MemeOverlayService.kt         화면 위 추천 띠 + 키보드 밈 패널 (포그라운드 서비스)
  service/MemeSuggestionBus.kt          입력 감시 ↔ 오버레이 메모리 통로
  ui/KMemeApp.kt               화면 연결 (하단 5탭 + 전체 화면 3개) · 테마
  ui/HomeScreen.kt             홈/추천 · ui/SearchScreen.kt 검색 · ui/CountryScreen.kt 한국/해외
  ui/LibraryScreen.kt          인기·최근·즐겨찾기 · ui/DetailScreen.kt 상세
  ui/KeyboardPanelScreen.kt    키보드 밈 패널 미리보기 · ui/SettingsScreen.kt 설정
  ui/Components.kt             밈 카드·그리드(페이지네이션)·추천 띠·분류 칩
  ui/MemeAppState.kt           화면 공용 상태(즐겨찾기·최근·설정)
  ui/AppPermissions.kt         오버레이·접근성 권한 상태 확인과 설정 이동
app/src/test/java/com/kkabi/kmeme/core/   단위 테스트 64건 (카탈로그·분류·매칭·소스)
app/src/main/res/xml/          접근성 서비스 설정·FileProvider 경로
```

코어는 안드로이드에 기대지 않는 순수 Kotlin이라 단위 테스트로 바로 돌아간다. UI를 고칠 때는 `ui/` 안에서만 고치면 된다.

### 화면 10개

| 화면 | 들어가는 곳 |
|---|---|
| 1) 키보드 밈 패널 | 상단 `패널` 버튼 · 홈 배너 |
| 2) 홈/추천 | 하단 **홈** — 문장 추천·오늘의 짤·🔥 인기 |
| 3) 밈 검색 | 하단 **검색** — 자연어 검색 + 🎲 랜덤 |
| 4) 한국 밈 | 하단 **한국** — 13개 분류 필터 |
| 5) 해외 밈 | 하단 **해외** — 12개 분류 필터 |
| 6) 인기 밈 | 하단 **보관함** → 🔥 인기 |
| 7) 최근 사용 | 보관함 → 🕘 최근 (최대 100개) |
| 8) 즐겨찾기 | 보관함 → ❤️ |
| 9) 밈 상세 | 카드 길게 누르기 — 비슷한 밈·갤러리 저장 |
| 10) 설정 | 상단 ⚙️ — 추천 설정·권한·데이터 관리·버전 |

### 동작 방식

1. 다른 앱(카카오톡 등) 입력창에 2글자부터 입력하면 `KMemeAccessibilityService`가 그 문장을 읽어 `MemeMatcher`로 매칭한다(설정의 "추천 밈 자동 표시"를 끄면 읽지 않은 것처럼 띠를 띄우지 않는다).
2. 추천이 있으면 `MemeOverlayService`가 화면 위에 가로 추천 띠를 띄운다. 띠 위 `[😀] [GIF] [😂 밈] [📋] [🔍]` 에서 `😂 밈` 을 누르면 키보드 높이의 **밈 패널**(검색 줄·추천 띠·탭·3열 그리드)이 열린다. 짤을 **한 번 탭하면 클립보드에 PNG 복사**, 길게 누르면 앱의 상세 화면이 열린다.
3. 문장은 **의도**로 읽는다: `"아 진짜 어이없네"` → 어이없음 밈, `"ㅋㅋㅋㅋ"` → 웃긴 표정/폭소, `"미안해"` → 사과, `"뭐라고?"` → 황당, `"퇴근하고 싶다"` → 직장인, `"대박"` → 놀람·충격, `"진짜?"` → 믿기 힘든 상황.
4. 짤 이미지는 미리 넣은 파일 없이 `MemeImageRenderer`가 표정·팔레트·이모지·자막으로 그린다(512×512 PNG). 한국 밈은 둥근 자막 띠+상황 칩, 해외 밈은 위·아래 검은 띠+흰 글씨로 결이 다르다. 저작권 이미지를 쓰지 않는다.
5. `MemeSource`/`MemeRepository` 를 갈아 끼우면 실제 이미지 API·서버 목록으로 바꿀 수 있다(`Meme.imageUrl` 자리도 준비되어 있다).

### 권한

- **다른 앱 위에 표시**(`SYSTEM_ALERT_WINDOW`): 추천 띠를 띄우는 데 필요. 앱의 [설정]에서 바로 설정 화면으로 간다.
- **접근성 서비스**: 입력창 문장을 읽는 데 필요. 비밀번호 입력창(`isPassword`)은 읽지 않고, 읽은 문장은 매칭에만 쓰고 버린다(저장·전송 없음).
- 짤 PNG 는 `cacheDir/memes` 에만 만들고 `FileProvider`(`content://`)로 넘긴다. 갤러리 저장은 Android 10+ 에서 권한 없이 `Pictures/까비밈짤` 로, 9 이하에서만 저장소 쓰기 권한을 쓴다.

## 빌드

```bash
gradle testDebugUnitTest      # 단위 테스트
gradle assembleDebug          # app/build/outputs/apk/debug/app-debug.apk

bash ci/ci.sh test            # CI와 같은 명령
export EXPECTED_SIGNING_SHA256=d33347454075a4c3dbd381108eb925a6dad9a887bd382d64cbdd00554e081c9d
bash ci/ci.sh verify ''       # APK 서명 지문 확인
```

CI는 main 푸시·PR·수동 실행마다 돈다. PR을 올리면 `Build APK` 결과를 보고 병합한다.
실제 빌드 절차는 `ci/ci.sh`에 모아 두었다(워크플로우 파일은 저장소 설정 권한이 있는 사람만 고칠 수 있어,
절차 수정은 `ci/ci.sh`에서 한 번에 한다).

## 서명 (고정 키)

APK는 저장소 시크릿 `ANDROID_SIGNING_BUNDLE_BASE64`(keystore + 비밀번호를 tar.gz → base64)로 서명한다.
같은 키로 서명해야 폰에 설치된 앱 위에 **업데이트 설치**가 된다. CI는 `Verify APK signing certificate`
단계에서 SHA-256 지문이 `d33347454075a4c3dbd381108eb925a6dad9a887bd382d64cbdd00554e081c9d`와
같은지 확인하고, 다르면 실패한다.

- keystore: `k-meme-release.jks`, alias `kkabi` (저장소에는 **커밋하지 않는다**)
- 시크릿이 비어 있으면 러너가 임시 debug 키로 서명하며, 그 APK는 업데이트 설치가 되지 않는다(경고만 남고 빌드는 성공).
- 서명 키 백업과 비밀번호 보관 위치는 사용자 워크스페이스 `downloads/k-meme-signing/README.txt` 참고.

## 역할

- **까바**: 화면·카탈로그·저장/공유 기능 등 앱 기능 전반.
- **까비**: 저장소·CI·서명·PR 리뷰와 병합, 코어 골격 유지.

같은 파일을 동시에 고치지 않는다. 작업 전 `git pull --rebase`, 결과는 브랜치 + PR로 올린다.
