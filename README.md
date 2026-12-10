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
  core/MemeSource.kt           짤 목록 소스 인터페이스 + 보관소(로컬/인터넷 소스 교체)
  core/MiniJson.kt             org.json 없이 쓰는 작은 JSON 읽기·쓰기(JVM 테스트 가능)
  core/WebMemeParser.kt        인터넷 응답→짤 변환·성인물 필터·중복 정리·한국어→영어 힌트
  core/MemeJson.kt             인터넷 짤 정보 저장/복원(즐겨찾기·최근 사용)
  core/OnlinePolicies.kt       데이터 절약·Wi-Fi·검색어 길이에 따른 자동 검색/이미지 로딩 규칙
  data/MemePrefs.kt            즐겨찾기·최근 사용(100개)·추천 설정·오버레이 위치·인터넷 짤 정보
  data/WebMemeSource.kt        인터넷 밈 검색(Imgflip·memegen.link·Openverse, 키 불필요)
  data/RemoteMemeStore.kt      인터넷 짤 정보 보관(최대 120개)
  data/NetStatus.kt            Wi-Fi·네트워크 상태
  image/MemeImageRenderer.kt   짤 PNG 를 Canvas 로 직접 그리기 (512×512, 한국/해외 스타일, 캐시)
  image/RemoteMemeImageLoader.kt  인터넷 짤 그림 다운로드·512px 다운샘플·메모리 LRU·디스크 캐시
  image/MemeShare.kt           클립보드(content:// PNG) 복사·공유 시트(인터넷 짤은 먼저 받기)
  image/MemeGallery.kt         MediaStore 로 갤러리 저장
  service/KMemeInputMethodService.kt  밈 전용 키보드(IME) — 검색·탭·commitContent 삽입
  service/MemeOverlayService.kt       화면 위 플로팅 패널(검색·그리드·복사·공유, 포그라운드 서비스)
  service/MemeSuggestionBus.kt        추천 목록 메모리 통로
  ui/KMemeApp.kt               화면 연결 (하단 5탭 + 전체 화면 3개) · 테마
  ui/HomeScreen.kt             홈/추천 · ui/SearchScreen.kt 검색(내장+인터넷) · ui/CountryScreen.kt 한국/해외
  ui/LibraryScreen.kt          인기·최근·즐겨찾기 · ui/DetailScreen.kt 상세(출처·라이선스)
  ui/KeyboardPanelScreen.kt    키보드 패널 미리보기 · ui/SettingsScreen.kt 설정
  ui/Components.kt             밈 카드·그리드(페이지네이션)·추천 띠·분류 칩
  ui/MemeAppState.kt           화면 공용 상태(즐겨찾기·최근·설정·인터넷 검색)
  ui/AppPermissions.kt         오버레이·밈 키보드 상태 확인과 설정 이동
app/src/test/java/com/kkabi/kmeme/   단위 테스트 102건 (카탈로그·분류·매칭·JSON·인터넷 검색·정책)
app/src/main/res/xml/          키보드 정의(method.xml)·FileProvider 경로
```

코어는 안드로이드에 기대지 않는 순수 Kotlin이라 단위 테스트로 바로 돌아간다. UI를 고칠 때는 `ui/` 안에서만 고치면 된다.

### 화면 10개

| 화면 | 들어가는 곳 |
|---|---|
| 1) 키보드 밈 패널 | 상단 `패널` 버튼 · 홈 배너 |
| 2) 홈/추천 | 하단 **홈** — 문장 추천·오늘의 짤·🔥 인기 |
| 3) 밈 검색 | 하단 **검색** — 자연어 검색 + 🌐 인터넷 검색 + 🎲 랜덤 |
| 4) 한국 밈 | 하단 **한국** — 13개 분류 필터 |
| 5) 해외 밈 | 하단 **해외** — 12개 분류 필터 |
| 6) 인기 밈 | 하단 **보관함** → 🔥 인기 |
| 7) 최근 사용 | 보관함 → 🕘 최근 (최대 100개) |
| 8) 즐겨찾기 | 보관함 → ❤️ |
| 9) 밈 상세 | 카드 길게 누르기 — 비슷한 밈·갤러리 저장 |
| 10) 설정 | 상단 ⚙️ — 추천 설정·권한·데이터 관리·버전 |

### 동작 방식

1. **밈 키보드**([`KMemeInputMethodService`](app/src/main/java/com/kkabi/kmeme/service/KMemeInputMethodService.kt))를 켜고 키보드를 바꾸면, 어떤 앱에서든 키보드 자리에 밈 패널이 열린다(검색·추천·한국·해외·인기·즐겨찾기·🌐 인터넷). 짤을 한 번 탭하면 `InputConnection.commitContent` 로 **이미지가 바로 입력**되고(카카오톡·문자·디스코드·인스타 DM 등), 지원하지 않는 앱이면 클립보드에 복사해 "길게 눌러 붙여넣기"를 안내한다. 길게 누르면 복사만 한다. **다른 앱의 입력 내용을 읽지 않는다(접근성 서비스 없음).**
2. **플로팅 패널**([`MemeOverlayService`](app/src/main/java/com/kkabi/kmeme/service/MemeOverlayService.kt))은 `SYSTEM_ALERT_WINDOW` 만으로 언제든 띄울 수 있다. 키보드 높이의 밈 패널(검색 줄·추천 띠·탭·3열 그리드)에서 짤을 탭하면 복사, 길게 누르면 복사·공유·갤러리 저장·상세 메뉴가 뜬다.
3. **인터넷 밈 검색**([`WebMemeSource`](app/src/main/java/com/kkabi/kmeme/data/WebMemeSource.kt))은 API 키 없이 쓰는 공개 소스 세 곳을 함께 쓴다 — Imgflip(템플릿 100종), memegen.link(템플릿 200여 종), Openverse(CC 라이선스 이미지 검색, 한국어 검색어 지원). 한 소스가 실패해도 나머지 결과는 보여 주고 실패 이유를 한 줄로 알린다. 성인물 표시가 있거나 위험한 낱말이 든 결과는 버린다. 결과는 내장 160종과 구분해 🌐 뱃지를 달고, 상세 화면에 출처·작가·라이선스·원본 링크를 표시한다.
4. 인터넷 짤도 카드·상세·즐겨찾기·최근 사용·1탭 복사·공유·갤러리 저장이 그대로 동작한다. 그림은 [`RemoteMemeImageLoader`](app/src/main/java/com/kkabi/kmeme/image/RemoteMemeImageLoader.kt)가 `Dispatchers.IO` 에서 받아 최대 512px 로 줄이고 메모리 LRU + `cacheDir/memes_remote` 디스크 캐시에 담는다. 실패·로딩 중·자동 로딩 꺼짐일 때는 앱이 그린 그림으로 대신 보여 준다.
5. 설정의 `데이터 절약 모드`가 실제로 반영된다: 데이터 절약 중에는 Wi-Fi 일 때만 자동 검색하고(그 밖에는 [🌐 인터넷에서 찾기] 버튼), 인터넷 이미지도 눌러야 받는다.
6. 문장은 **의도**로 읽는다: `"아 진짜 어이없네"` → 어이없음 밈, `"ㅋㅋㅋㅋ"` → 웃긴 표정/폭소, `"미안해"` → 사과, `"뭐라고?"` → 황당, `"퇴근하고 싶다"` → 직장인, `"대박"` → 놀람·충격, `"진짜?"` → 믿기 힘든 상황.
7. 내장 짤 이미지는 미리 넣은 파일 없이 `MemeImageRenderer`가 표정·팔레트·이모지·자막으로 그린다(512×512 PNG). 한국 밈은 둥근 자막 띠+상황 칩, 해외 밈은 위·아래 검은 띠+흰 글씨로 결이 다르다. 저작권 이미지를 쓰지 않는다.
8. `MemeSource`/`MemeRepository` 를 갈아 끼우면 다른 소스로 바꿀 수 있다(`WebMemeSource` 가 그 예).

### 권한

- **인터넷**(`INTERNET`): 인터넷 밈 검색·이미지 다운로드. 내장 160종은 인터넷 없이도 동작한다.
- **네트워크 상태**(`ACCESS_NETWORK_STATE`): 데이터 절약 모드에서 Wi-Fi 인지 확인(승인 창 없음).
- **다른 앱 위에 표시**(`SYSTEM_ALERT_WINDOW`): 플로팅 패널. 앱의 [설정]에서 바로 설정 화면으로 간다.
- **밈 키보드**(`BIND_INPUT_METHOD`): 사용자가 설정에서 키보드를 켰을 때만 동작하는 `InputMethodService`. 접근성 권한은 쓰지 않는다(다른 앱 입력 내용을 읽지 않음). 비밀번호 입력칸에서는 밈 목록을 숨긴다.
- 짤 PNG 는 `cacheDir/memes`(내장)·`cacheDir/memes_remote`(인터넷)에 만들고 `FileProvider`(`content://`)로 넘긴다. 갤러리 저장은 Android 10+ 에서 권한 없이 `Pictures/까비밈짤` 로, 9 이하에서만 저장소 쓰기 권한을 쓴다.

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
