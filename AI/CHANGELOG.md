# 변경 이력 (CHANGELOG)

모든 AI(까바 · 까비 · ChatGPT · Muse · Kling)와 작업자는 코드를 수정한 뒤 아래 형식으로 이력을 남 깁니다.

### 기록 형식
- **날짜**: YYYY-MM-DD
- **작업 내용**: 무엇을 추가·수정·삭제했는지
- **변경 파일**: 수정/추가된 파일 경로
- **변경 이유**: 어떤 요청·문제를 해결했는지
- **테스트 결과**: 단위 테스트·CI·실기기 확인
- **주의사항**: 서명·버전·남은 이슈

---

## 2026-12-13 (AI 협업 문서 구축)
- **날짜**: 2026-12-13
- **작업 내용**: `AI/` 협업 문서 6종 신설 — 실제 README·코드·`ci/ci.sh`를 근거로 작성
- **변경 파일**: `AI/MASTER.md`, `AI/CURRENT_TASK.md`, `AI/DESIGN.md`, `AI/UX.md`, `AI/TECHNICAL.md`, `AI/CHANGELOG.md`
- **변경 이유**: 까바(주개발)·까비(검토·병합)와 다른 AI가 같은 맥락·보호 규칙을 공유하기 위해
- **테스트 결과**: 문서만 추가 — 앱 코드·리소스·`.github/workflows` 무수정(빌드 영향 없음)
- **주의사항**: 시크릿(keystore·비밀번호·서명 번들)은 문서에 기재하지 않음

---

## 2026-12-10 (PR #2 — 1.0.9)
- **날짜**: 2026-12-10
- **작업 내용**: 접근성 서비스 완전 제거 → Play 프로텍트 차단 해소, `SYSTEM_ALERT_WINDOW` 오버레이 + `InputMethodService` 밈 키보드(`commitContent`), 인터넷 밈 검색(Imgflip·memegen.link·Openverse), 원격 이미지 로더(512px·LRU·디스크 캐시), 데이터 절약 모드, 출처·라이선스 표시
- **변경 파일**: `service/KMemeInputMethodService.kt`, `service/MemeOverlayService.kt`, `data/WebMemeSource.kt`, `data/RemoteMemeStore.kt`, `core/WebMemeParser.kt`, `image/RemoteMemeImageLoader.kt`, `ui/*`, `res/xml/method.xml`, `AndroidManifest.xml`
- **변경 이유**: 실기기에서 Play 프로텍트가 `BIND_ACCESSIBILITY_SERVICE` 때문에 설치를 막았고, 사용자가 "접근성 빼고 차단 안 되는 버전"을 선택
- **테스트 결과**: 단위 테스트 102건, CI `Build APK` 서명 지문 일치 통과, 병합 `181181e`
- **주의사항**: APK는 까바 측이 전달. 실기기 설치·카톡 삽입 확인 대기

## 2026-12-10 (PR #1 — 1.0.7)
- **날짜**: 2026-12-10
- **작업 내용**: 한국 13 · 해외 12 분류 160종 카탈로그, 문장 의도 28종 추천, 플로팅 추천 띠·패널, 복사·공유·갤러리 저장, 키보드 패널 탭 가로 스크롤·오버레이 넘침 수정
- **변경 파일**: `core/*`, `service/*`, `image/*`, `ui/*`
- **변경 이유**: 첫 기능 완성 — "키보드 치면 옆에 이모티콘 추천처럼 뜨게"
- **테스트 결과**: 단위 테스트 통과, 병합 `9dbce3d`, 까비가 `까비밈짤_v1.0.7.apk` 전달
- **주의사항**: 당시 접근성 서비스 포함 → 실기기 Play 프로텍트 차단 확인, PR #2에서 제거

## 2026-12-10 (CI 골격)
- **날짜**: 2026-12-10
- **작업 내용**: 저장소 생성, `ci/ci.sh`(sdk/prepare-signing/test/build/verify), 고정 서명 CI와 지문 검증 워크플로
- **변경 파일**: `ci/ci.sh`, `.github/workflows/build-apk.yml`, `app/build.gradle.kts`
- **변경 이유**: 만화 뷰어와 같은 빌드·서명 구조로 업데이트 설치가 되게
- **테스트 결과**: CI run에서 서명 지문 일치 통과
- **주의사항**: `.github/workflows`는 웹 편집기로만 커밋 가능
