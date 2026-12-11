# CLAUDE.md — 고요(가칭) 코골이 측정 앱

머리맡에 둔 폰이 코골이만 골라 기록하고 아침에 점수와 소리를 보여 주는 Android 앱입니다. 서버는 없고 모든 분석은 기기 안에서 합니다.

## 먼저 읽을 것

- `docs/PRD.md`: 기능, 화면 명세, 감지 설계, 점수 공식, 출시 체크리스트. 기준 문서
- `design/screenshots/*.png`: 화면 시안(2배 해상도). UI를 만들기 전에 해당 화면을 반드시 열어 볼 것
- `design/screens/*.html`: 같은 시안의 HTML. 간격·크기·색 값을 확인할 때
- `design/tokens.json`, `design/compose/Theme.kt`: 색·글꼴·간격 토큰과 Compose 테마 초안
- `app/src/main/res/font/*.otf`: Pretendard(SIL OFL, 라이선스는 `assets/fonts/OFL-LICENSE.txt`)

시안과 PRD가 다르면 PRD를 따릅니다.

## 스택

Kotlin, Jetpack Compose(Material 3 위에 커스텀 테마), MVVM, Coroutines·Flow, Hilt, Room, DataStore, AudioRecord, MediaPipe Audio Classifier + YAMNet, AdMob, Play Billing. 최소 SDK 26, 타깃 SDK 36. 패키지 이름은 `com.goyo.app`(가칭, 바뀔 수 있음).

## 모듈

- `audio`: 녹음, 링버퍼(15초), 클립 저장(m4a)
- `detector`: 소음 게이트, YAMNet 분류, 후보 병합, 상태 전환, 강도. **Android 의존성 없는 순수 Kotlin**으로 만들고 WAV 파일로 단위 테스트
- `service`: 마이크 포그라운드 서비스(IDLE → STANDBY → MEASURING → SNORING → FINISHED), 진행 중 알림, 기상 시각 종료
- `data`: Room(Session, Interruption(끊긴 구간), SnoreEvent, Clip, NightTag), DataStore(설정)
- `ui`: 화면별 Compose. 공통 컴포넌트(주 버튼, 칩, 작은 커버, 망점 그림, 표지판 경고, 하단 탭)
- `ads`: [측정 시작] 전면 광고(언제든), 리포트 카드 광고·종료 확인 창 광고(낮에만) 세 가지뿐, 광고 제거 결제
- `tools/train`: 사용자 라벨(학습 데이터 보내기 zip)로 코골이 분류기 학습. 지금 규칙보다 나을 때만 `assets/snore_model.txt`로

## 만드는 순서

각 단계가 끝나면 PRD의 수용 기준으로 확인하고 다음으로 넘어갑니다.

1. **밤샘 녹음 서비스**: 포그라운드 서비스 + 진행 중 알림 + 기상 시각 자동 종료. 8시간 연속 녹음이 끊기지 않는지 실기기로 확인할 수 있게 디버그 로그와 끊긴 시각 기록
2. **감지기**: `detector` 모듈과 WAV 테스트. 임계값은 상수 한 곳에 모으기(PRD 5장)
3. **예약과 상태표시줄**: 취침 알림(setWindow + setAndAllowWhileIdle 다가가기, 정확한 알람 권한 없이), 대기 화면, 측정 화면, 멈추기·다시 시작 알림, Android 16 Live Update
4. **리포트·기록**: 점수 계산(PRD 6장, 단위 테스트 필수: 72점 예시가 나와야 함), 커버 그림, 타임라인, 대표 소리 재생, 태그, 기록 그래프
5. **온보딩·설정**
6. **광고·결제**

## 디자인 규칙

- 다크 전용. 색은 라벤더 `#C4B0FF`와 블랙 두 가지, 보조 글자 `#8C8C8C`. 그라데이션·글로우·그림자 쓰지 않음(측정 화면 시계 뒤의 숨 쉬는 망점 원은 망점 그림이라 예외)
- 라벤더 블록은 화면의 주인공 영역에만(홈 상단, 리포트 커버, 소개, 결제 시트). 목록의 작은 커버는 어두운 면(#111) + 회색 몸통 + 라벤더 망점·번개
- 라벤더 글자는 들을 수 있는 시각·지금 상태·주인공 숫자에만. 요약 숫자(코골이 분, 비율 등)는 흰색
- 제목: 탭 첫 화면(설정·기록)은 크게, 뒤로 버튼이 있는 하위 화면은 한 단계 작게. 하위 화면 제목은 뒤로 버튼 아래 16dp에서 시작
- 둘 중 하나 고르기(7일·30일, 코골이 맞음·아님)는 SegmentedChoice 하나로. 큰 숫자 옆 단위는 같은 글자 밑선에 붙이기
- 확인 창: 라벤더는 권하는(안전한) 쪽에만. 지우기·끄기 등 되돌릴 수 없는 버튼은 회색 글자. 설정의 지우는 메뉴는 회색으로 맨 아래
- 글꼴은 Pretendard 하나. 제목·큰 숫자는 Black/ExtraBold에 자간을 좁게(tokens.json)
- 망점 그림: 검정 도형 위에 라벤더 점 패턴을 왼쪽 위가 밝은 원형 그라데이션으로 마스크. Compose Canvas로 그리고 이미지 파일을 쓰지 않음
- 커버 그림은 점수로 결정: 80 이상 달, 50~79 구름, 35~49 구름+번개 1개, 20~34 번개 2개, 19 이하 번개 3개
- 번호(1·2·3)는 순서·순위가 있을 때만. 경고는 마름모 표지판 모양
- 시간 범위는 `23:30~07:00`(물결표, 공백 없음, 24시간제). 영어는 폰 설정을 따라 `11:30 PM–7:00 AM`. 시각·날짜는 `util/Formats`, `ui/Labels`로만 만들기. 한글은 단어 단위 줄바꿈
- 터치 영역 48dp 이상, 글자 대비 4.5:1 이상, 아이콘 버튼에 contentDescription
- 이모지, 반짝이 아이콘 금지. "AI"는 하는 일과 묶어서만(스플래시 "AI가 기록하는 코골이"), "AI가 분석했어요"처럼 AI만 앞세우는 문구는 쓰지 않음

## 절대 하지 말 것

- 오디오를 서버나 광고 SDK로 보내지 않기. 밤 전체 녹음을 저장하지 않기(코골이 클립만)
- 말소리가 감지된 클립 저장 금지
- 정확한 알람 권한(SCHEDULE_EXACT_ALARM, USE_EXACT_ALARM) 선언 금지
- "무호흡", "치료", "진단" 같은 의료 표현을 앱 문구에 쓰지 않기
- 측정 화면이 떠 있는 동안 광고 띄우지 않기. 밤(21시~6시)에는 [측정 시작]을 누를 때 말고는 광고 없음

## 작업 방식

- 언어는 한국어(기본, `res/values`)와 영어(`res/values-en`, 앱 이름 Goyo). 화면 문구를 코드에 직접 쓰지 말고 두 strings.xml에 같은 키로 넣기(개발용 화면·로그는 예외). 숫자가 붙는 말은 plurals. 의료 표현 금지는 영어에도 적용(apnea, diagnose, treat 등)
- 큰 단계마다 짧은 계획을 먼저 보여 주고 시작
- 새 화면은 시안 PNG와 나란히 비교해 차이를 설명
- 임계값·점수 상수·문구를 바꾸면 PRD의 해당 줄도 같이 고치기
- 테스트: `./gradlew test`(감지기·점수·예약·광고 규칙). 화면은 `./gradlew :app:testDebugUnitTest --tests '*ScreenshotTest*'`로 `app/build/screenshots/`에 시안과 같은 크기(780px 너비)로 그려서 비교
- 버전은 자동: 버전 코드 = 저장소 커밋 수, 버전 이름 = `0.<VERSION_MINOR>.<커밋 수>`(app/build.gradle.kts). 커밋한 뒤에 빌드해야 APK 버전이 그 커밋과 맞음. 큰 변화가 있으면 VERSION_MINOR를 올리기
