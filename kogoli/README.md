# 고요(가칭) — Claude Code 시작 패키지

## 들어 있는 것

| 위치 | 내용 |
| --- | --- |
| `CLAUDE.md` | Claude Code가 매번 읽는 규칙: 스택, 모듈, 만드는 순서, 디자인 규칙, 금지 사항 |
| `docs/PRD.md` | 구현용 PRD: 기능, 화면 명세, AI 감지, 점수, 출시 체크리스트 |
| `design/screenshots/` | 화면 시안 14장(PNG, 2배) |
| `design/screens/` | 같은 시안의 HTML(브라우저로 열면 Pretendard로 보임) |
| `design/tokens.json` | 색·글꼴·간격 토큰 |
| `design/compose/Theme.kt` | Compose 테마 초안(색, 글꼴, 점수별 커버) |
| `assets/fonts/` | Pretendard(Android용 OTF 6종, 웹용 가변 폰트, OFL 라이선스) |

## 시작하는 법

1. 이 폴더를 새 프로젝트 폴더로 쓰거나, 이미 만든 Android 프로젝트의 최상위에 풀어 넣습니다.
2. 그 폴더에서 Claude Code를 엽니다.
3. 첫 메시지 예시:

```
CLAUDE.md와 docs/PRD.md를 읽고, 이 폴더에 Android 프로젝트를 만들어줘.
Pretendard 폰트와 design/compose/Theme.kt를 넣고, '만드는 순서' 1단계(밤샘 녹음 서비스)부터 계획을 보여줘.
```

## 원본

- 원본 PRD(시장 조사·검토 포함): https://claude.ai/artifact/CtWxXzuRj9M8BX27kJJu6n
- 화면 시안 캔버스: https://claude.ai/artifact/2LYSuDjU2RzcAGyJDYJCe1
