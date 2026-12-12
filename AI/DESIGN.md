# 까비 밈짤 디자인 시스템 (DESIGN)

실제 코드(`ui/Theme.kt`, `ui/Components.kt`, `image/MemeImageRenderer.kt`)에서 확인된 토큰과 규칙만 기록합니다.

---

## 1. 테마와 색상 (`ui/Theme.kt`)

Material 3 `lightColorScheme` / `darkColorScheme` 두 벌. 시스템 다크 모드를 따른다.

### 라이트 (크림 바탕 + 앰버 오렌지)
- `primary #F08C00` · `primaryContainer #FFE8A8` · `onPrimaryContainer #3B2A00`
- `secondary #6B4EFF` · `secondaryContainer #E7DEFF` · `onSecondaryContainer #1E0B4A`
- `background #FFFBF2` · `onBackground #221F17` · `onSurface #221F17`
- `surfaceVariant #F3EDE1` · `onSurfaceVariant #6C6559` · `outline #E2D9C6`

### 다크 (딥 브라운)
- `primary #FFB74D` · `onPrimary #3B2A00` · `primaryContainer #5A3E00` · `onPrimaryContainer #FFE8A8`
- `secondary #B9A6FF` · `secondaryContainer #3A2A70` · `onSecondaryContainer #E7DEFF`
- `background #14120E` · `onBackground #EDE7DA` · `surface #201D18` · `surfaceVariant #2C2822`

### 톤
- 따뜻한 크림·앰버가 기본, 보라(`secondary`)는 선택·강조에만. 짤 이미지 색이 화면을 압도하지 않게 배경은 낮은 채도.

---

## 2. 타이포그래피

- Material 3 기본 타이포그래피. 제목은 짧게, 분류 칩·메타는 작은 글자.
- 밈 자막은 화면 텍스트가 아니라 **이미지 안에 그려진다**(`MemeImageRenderer`). 한국 밈은 둥근 자막 띠 + 상황 칩, 해외 밈은 위·아래 검은 띠 + 흰 글씨.

---

## 3. 컴포넌트

- **밈 카드·그리드**(`ui/Components.kt`): 3열 그리드, 페이지네이션("더 불러오기"), 카드 길게 누르면 상세.
- **분류 칩**: 한국 13 · 해외 12 필터, 선택 상태는 `primaryContainer`.
- **추천 띠**: 가로 스크롤 카드 줄, 오버레이·키보드 패널 상단.
- **탭**: 하단 5탭(홈 · 검색 · 한국 · 해외 · 보관함) + 전체 화면 3개(키보드 패널 · 상세 · 설정).
- **밈 PNG**: 512×512, 표정(emoji)·팔레트·자막 조합으로 그리며 캐시한다. 외부 저작권 이미지를 쓰지 않는다.
- **인터넷 짤**: 카드에 🌐 뱃지, 상세에 출처·작가·라이선스·원본 링크.

---

## 4. 레이아웃 · 반응형

- 세로 폰 1열·3열 그리드 기준. 키보드 패널은 키보드 높이에 맞춰지고, 탭 가로 스크롤과 오버레이 펼침 시 화면 밖 넘침이 없어야 한다(390px 기준 확인).
- 오버레이 패널은 드래그로 위치를 옮기고, 위치는 `MemePrefs`에 저장.

---

## 5. 모션

- 과한 모션 없음. 패널 열림/닫힘·탭 전환 정도의 짧은 전환만. 로딩 중·실패 시 앱이 그린 그림으로 대체해 빈 칸을 남기지 않는다.
