# 까비 밈짤 기술 구조 (TECHNICAL)

저장소의 실제 코드·워크플로·`ci/ci.sh`에서 확인된 사양만 기록합니다.

---

## 1. 언어 · 빌드

- **Kotlin 2.0.21**, Jetpack Compose(Material 3), AGP 8.7.3, Gradle 8.9, JDK 17
- 패키지 `com.kkabi.kmeme` · 앱 이름 「까비 밈짤」 · `minSdk 26` · `targetSdk 35` · `compileSdk 35`
- `versionCode = CI run number`, `versionName = 1.0.<run>`
- 서버·DB 없음. 인터넷 검색은 API 키가 필요 없는 공개 소스 세 곳을 앱에서 직접 호출한다.

---

## 2. 구조

```text
app/src/main/java/com/kkabi/kmeme/
├── MainActivity.kt              Compose 진입점 (오버레이 상세/검색 딥링크)
├── core/                        순수 Kotlin (JVM 테스트 가능)
│   ├── Meme.kt                  짤 모델(분류·국가·인기·imageUrl·emoji·표정·팔레트)
│   ├── MemeCategory.kt          한국 13 · 해외 12 분류
│   ├── MemeCatalog.kt           160종 카탈로그·필터·인기·비슷한 밈·오늘의 짤
│   ├── MemeMatcher.kt           낱말 매칭 + 문장 의도 + 자연어 검색 + 랜덤
│   ├── MemeSource.kt            소스 인터페이스 + 보관소
│   ├── MiniJson.kt / MemeJson.kt  org.json 없이 쓰는 JSON 읽기·쓰기
│   ├── WebMemeParser.kt         인터넷 응답 → 짤 변환·성인물 필터·중복 정리
│   └── OnlinePolicies.kt        데이터 절약·Wi-Fi·검색어 길이 규칙
├── data/
│   ├── MemePrefs.kt             SharedPreferences "kmeme_prefs" — 즐겨찾기·최근(100)·설정·오버레이 위치
│   ├── WebMemeSource.kt         Imgflip · memegen.link · Openverse
│   ├── RemoteMemeStore.kt       인터넷 짤 정보 보관(최대 120)
│   └── NetStatus.kt             Wi-Fi·네트워크 상태
├── image/
│   ├── MemeImageRenderer.kt     512×512 PNG Canvas 렌더러(한국/해외 스타일, 캐시)
│   ├── RemoteMemeImageLoader.kt 인터넷 이미지 다운로드·512px 다운샘플·메모리 LRU·디스크 캐시
│   ├── MemeShare.kt             클립보드(content://)·공유 시트
│   └── MemeGallery.kt           MediaStore Pictures/까비밈짤
├── service/
│   ├── KMemeInputMethodService.kt  밈 키보드(InputMethodService) — 검색·탭·commitContent
│   ├── MemeOverlayService.kt       화면 위 플로팅 패널(포그라운드, specialUse)
│   └── MemeSuggestionBus.kt        추천 목록 메모리 통로
└── ui/                          10개 화면 + 공용 상태·권한·테마
```

---

## 3. 데이터 · 저장

| 위치 | 내용 |
| --- | --- |
| SharedPreferences `kmeme_prefs` | `favorites`(주소 키 집합)·`recents`(최대 100)·추천 설정·오버레이 위치·인터넷 짤 정보 참조 |
| `cacheDir/memes` | 앱이 그린 짤 PNG(공유·클립보드용) |
| `cacheDir/memes_remote` | 인터넷 짤 이미지 디스크 캐시(원본 6MB 상한, 512px 디코딩) |
| `Pictures/까비밈짤` | 갤러리 저장(Android 10+는 MediaStore, 9 이하는 저장소 권한) |
| `RemoteMemeStore` | 인터넷 짤 메타 최대 120개 |

- 짤 공유는 `FileProvider`(`${applicationId}.fileprovider`, `res/xml/file_paths.xml`)로 `content://` URI를 넘긴다.
- 키보드 정의는 `res/xml/method.xml`, 서비스는 `BIND_INPUT_METHOD` 권한으로 선언한다.

---

## 4. 권한

- `INTERNET`, `ACCESS_NETWORK_STATE` — 인터넷 검색·이미지, 데이터 절약 판단
- `SYSTEM_ALERT_WINDOW` — 플로팅 패널(사용자가 직접 허용)
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` — 오버레이 유지(조용한 최소 중요도 알림)
- `WRITE_EXTERNAL_STORAGE`(`maxSdkVersion 28`) — Android 9 이하 갤러리 저장만

**접근성 서비스(`BIND_ACCESSIBILITY_SERVICE`)는 의도적으로 없다.** 있으면 Play 프로텍트가 설치를 차단했고, 다른 앱 입력을 읽는 개인정보 문제도 있어 IME + 오버레이로 대체했다.

---

## 5. CI · 서명

- `.github/workflows/build-apk.yml`(`Build APK`): `main` 푸시·PR·수동 실행에서 `ci/ci.sh`의 하위 명령을 순서대로 호출한다.
- `ci/ci.sh`: `sdk`(플랫폼·빌드툴) · `prepare-signing`(시크릿 번들 복원) · `test`(`gradle testDebugUnitTest`) · `build`(`gradle assembleDebug`) · `verify <keystore>`(`apksigner` 지문 비교).
- 서명: 저장소 시크릿 `ANDROID_SIGNING_BUNDLE_BASE64`(keystore `k-meme-release.jks` + `signing.properties`를 tar.gz → base64). alias는 `kkabi`. 시크릿이 비면 임시 debug 키로 서명하며 업데이트 설치가 되지 않는다(경고).
- 워크플로 env `EXPECTED_SIGNING_SHA256`과 실제 지문이 다르면 **CI 실패**. 이 값을 바꾸려면 키 교체와 함께 사용자 확인을 받는다.
- 단위 테스트 102건(카탈로그·분류·매칭·JSON·인터넷 검색·정책) — `app/src/test/java/com/kkabi/kmeme/core/`.
- keystore·비밀번호는 저장소에 커밋하지 않는다. 서명 키 백업은 사용자 워크스페이스의 비공개 위치에 둔다(문서에 경로·비밀번호를 적지 않는다).

---

## 6. 제약과 주의

- `.github/workflows/*.yml`은 Pickle의 GitHub 연결에 `workflows` 권한이 없어 웹 편집기로만 커밋된다. 절차 변경은 `ci/ci.sh`에서 한 번에 한다.
- 인터넷 소스는 공개 API라 응답 형식이 바뀔 수 있다. 한 소스 실패가 전체 실패가 되지 않게 나머지 결과를 보여 주고 이유를 한 줄로 알린다.
- 오버레이·IME는 포그라운드 서비스 수명과 배터리에 영향을 준다. `startForeground` 실패 시 `stopSelf()` 등 정리를 유지한다.
- 빌드 후 RAM 누수 점검: 서비스 리스너·비트맵 캐시·코루틴 스코프·PNG 렌더링 임시 객체.
