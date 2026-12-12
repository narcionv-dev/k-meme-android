# 현재 작업 지시서 (CURRENT_TASK)

작업은 **ChatGPT(기획/지시) → Muse(디자인) → 까바(구현·APK) → 까비(PR 검토·CI·병합) → 테스트 → 최종 검수** 순서로 이 문서를 기준으로 전달하고 결과를 기록합니다.

---

## Task
- (대기 중 — 다음 작업 요청 시 작성)

## Goal
- (이 작업으로 달성하려는 사용자 목표)

## Requirements
- (구체적 요구사항 1)
- (구체적 요구사항 2)

## Do Not
- 접근성 서비스 재도입, 위험 권한 확대 금지
- 성인물·위험 낱말 필터 약화 금지
- keystore·비밀번호·서명 번들·PAT·API 키 기재 금지
- 서명 지문 검사·워크플로 권한 약화 금지
- 요청 범위 밖 대규모 리팩터링·새 라이브러리 도입 금지

## Files to modify
- `예: app/src/main/java/com/kkabi/kmeme/core/...`
- `예: app/src/main/java/com/kkabi/kmeme/ui/...`
- `예: ci/ci.sh` (절차 변경 시)
- `AI/CHANGELOG.md`

## Acceptance Criteria
- [ ] `gradle testDebugUnitTest` 통과
- [ ] `build` → `verify`(서명 지문) 통과, CI `Build APK` 초록
- [ ] 내장 160종·키보드·오버레이·복사/공유 기존 흐름 회귀 없음
- [ ] Play 프로텍트가 설치를 막지 않는 권한 구성 유지
- [ ] RAM 누수 점검 결과 기록

## Test Result
- (까비가 PR에서 CI 실행 번호·테스트 건수·지문 일치 여부를, 까바가 실기기 확인 내용을 기록)

## Final Result
- (최종 커밋 해시, 병합 PR, 전달한 APK 파일명과 버전, 남은 주의사항)

---

## 마지막 완료 작업 (2026-12-10)

- **Task**: 접근성 제거 후 Play 프로텍트 차단 해소 + 인터넷 밈 검색
- **커밋**: PR #2 `0d13bd0` → 병합 `181181e` (`main`, 1.0.9)
- **내용**: 접근성 서비스 완전 제거, `SYSTEM_ALERT_WINDOW` 오버레이 + `InputMethodService` 밈 키보드, Imgflip·memegen.link·Openverse 인터넷 검색, 원격 이미지 로더(512px·LRU·디스크 캐시), 데이터 절약 모드
- **Test Result**: 단위 테스트 102건, CI `Build APK` 서명 지문 일치 통과
- **남은 것**: 까바가 전달할 1.0.9 APK의 실기기 설치·카톡 삽입·오버레이 동작 피드백 대기
- **후속 요청(까바 측 전달됨)**: 설정 화면 검색어 전송 문구, `RemoteMemeImageLoader.load` 디코딩 예외·원본 해상도 상한, 오버레이 길게 누르기 인터넷 짤 폴백
