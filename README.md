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
  MainActivity.kt              앱 진입점 (Compose)
  core/Meme.kt                 짤 데이터 모델 (표정·팔레트 포함)
  core/MemeCatalog.kt          카탈로그·상황별 추천·검색·오늘의 짤 (순수 Kotlin, 70종)
  core/MemeMatcher.kt          입력 문장 → 짤 추천 점수 엔진 (끝 낱말 가중치·조사·초성)
  core/MemeSource.kt           짤 목록 소스 인터페이스 + 보관소(나중에 온라인 소스)
  data/MemePrefs.kt            즐겨찾기·최근 사용·오버레이 위치 저장
  image/MemeImageRenderer.kt   짤 PNG 를 Canvas 로 직접 그리기 (512×512, 캐시)
  image/MemeShare.kt           클립보드(content:// PNG) 복사·공유 시트
  service/KMemeAccessibilityService.kt  다른 앱 입력창 감시 → 추천
  service/MemeOverlayService.kt         화면 위 추천 띠 (포그라운드 서비스)
  service/MemeSuggestionBus.kt          입력 감시 ↔ 오버레이 메모리 통로
  ui/KMemeApp.kt               화면 (짤 찾기·보관함·오버레이 설정)
  ui/AppPermissions.kt         오버레이·접근성 권한 상태 확인과 설정 이동
app/src/test/java/com/kkabi/kmeme/core/   단위 테스트 (카탈로그·매칭·소스)
app/src/main/res/xml/          접근성 서비스 설정·FileProvider 경로
```

코어는 안드로이드에 기대지 않는 순수 Kotlin이라 단위 테스트로 바로 돌아간다. UI를 고칠 때는 `ui/` 안에서만 고치면 된다.

### 동작 방식

1. 다른 앱(카카오톡 등) 입력창에 2글자부터 입력하면 `KMemeAccessibilityService`가 그 문장을 읽어 `MemeMatcher`로 매칭한다.
2. 추천이 있으면 `MemeOverlayService`가 화면 위에 가로 추천 띠를 띄운다. 짤을 **한 번 탭하면 클립보드에 PNG 복사**, 길게 누르면 공유 시트가 열린다.
3. 짤 이미지는 미리 넣은 파일 없이 `MemeImageRenderer`가 표정·팔레트·자막으로 그린다(인터넷 불필요).

### 권한

- **다른 앱 위에 표시**(`SYSTEM_ALERT_WINDOW`): 추천 띠를 띄우는 데 필요. 앱의 [오버레이] 탭에서 바로 설정 화면으로 간다.
- **접근성 서비스**: 입력창 문장을 읽는 데 필요. 비밀번호 입력창(`isPassword`)은 읽지 않고, 읽은 문장은 매칭에만 쓰고 버린다(저장·전송 없음).
- 짤 PNG 는 `cacheDir/memes` 에만 만들고 `FileProvider`(`content://`)로 넘긴다.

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
