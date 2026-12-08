# 코골이 분류기 학습(사용자 라벨)

앱에서 사용자가 "코골이 맞아요 / 아니에요"로 표시한 소리로 작은 분류기(로지스틱 회귀)를 학습합니다.
서버는 없습니다. 학습 데이터는 사용자가 **설정 → 학습 데이터 보내기**에서 동의하고 직접 보낸 zip만 씁니다.

## 흐름

1. 앱: 리포트 → "저장된 소리 n개 모두 듣기"에서 표시(대표 소리를 길게 눌러 "코골이 아님"도 라벨로 저장)
2. 앱: 설정 → 학습 데이터 보내기 → `goyo-labels-날짜.zip`(clips/*.m4a + labels.csv)
3. 여기서 학습:

```
python3 -m venv venv && ./venv/bin/pip install ai-edge-litert numpy scipy soundfile av scikit-learn
./venv/bin/python train.py --labels 받은파일들/*.zip --esc ../eval/real/audio --out snore_model.txt --version 2026-12-xx
```

- `--esc`는 선택(공개 데이터 ESC-50, 받는 법은 `tools/eval/README.md`). 숨소리·기침 같은 "코골이 아님" 예가 늘어납니다.
- 창마다 앱과 같은 `yamnet.tflite`로 점수를 내고, 앱처럼 조용한 창은 건너뜁니다. 클립에서는 코골이가 걸친 창만 씁니다.
- 평가는 학습에 쓰지 않은 녹음으로 합니다. 사용자 데이터는 **밤 단위**, ESC-50은 fold 4·5(PRD 5장: 사람·방 단위로 나누기).
- 마지막 **판정**이 "지금 규칙보다 나아요"일 때만 `app/src/main/assets/snore_model.txt`로 넣으세요. 파일이 없으면 앱은 규칙(감도별 기준값)을 씁니다.

## labels.csv

| 열 | 뜻 |
|---|---|
| file | zip 안 클립 경로(10초 m4a, 16kHz 모노 AAC) |
| label | SNORE / NOT_SNORE |
| night | 밤을 묶는 익명 값(무작위 설치 값과 기록 번호의 해시). 날짜·시각 없음 |
| startOffsetMs, eventDurationMs | 클립 안 코골이 위치(보통 3000ms부터)와 길이 |
| intensity, peakDb, backgroundDb | 감지했을 때의 강도와 음량 |
| sensitivity, device, appVersion | 감도 설정, 폰 모델, 앱 버전 |

## 지금까지 결과(2026-12-08)

- ESC-50만으로 학습한 첫 판: 떼어 둔 창에서 숨소리 오탐 6개(지금 규칙 0개) → **넣지 않음**. 공개 데이터의 숨소리 예가 적어 "숨소리 점수가 높으면 코골이"로 배움
- 실제 머리맡 라벨이 쌓여야 규칙을 넘을 수 있습니다. 특히 "코골이 아니에요"로 표시한 숨소리가 중요합니다.
- `yamnet_class_map.csv`: tensorflow/models의 YAMNet 클래스 목록(Apache 2.0)
