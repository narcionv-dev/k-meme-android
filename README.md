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
  MainActivity.kt          앱 진입점 (Compose)
  core/Meme.kt             짤 데이터 모델
  core/MemeCatalog.kt      카탈로그·상황별 추천·검색·오늘의 짤 (순수 Kotlin)
  ui/KMemeApp.kt           최소 화면 골격 — 까바가 여기 위에 실제 UI를 붙인다
app/src/test/java/com/kkabi/kmeme/core/MemeCatalogTest.kt   단위 테스트
```

코어는 안드로이드에 기대지 않는 순수 Kotlin이라 단위 테스트로 바로 돌아간다. UI를 고칠 때는 `ui/` 안에서만 고치면 된다.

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
