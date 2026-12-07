# 실제 녹음으로 감지기 평가

PRD 3장 수용 기준(30초 구간 정밀도·재현율 각 85% 이상)을 실제 소리로 확인하는 도구입니다.
앱과 같은 `yamnet.tflite`로 창마다 점수를 내고, 앱의 감지 코드(`detector` 모듈)에 그대로 넣어 채점합니다.

```
python3 -m venv venv && ./venv/bin/pip install ai-edge-litert numpy scipy soundfile
mkdir -p real && curl -o real/esc50.csv https://raw.githubusercontent.com/karolpiczak/ESC-50/master/meta/esc50.csv
curl -o real/yamnet_class_map.csv https://raw.githubusercontent.com/tensorflow/models/master/research/audioset/yamnet/yamnet_class_map.csv
./venv/bin/python dl.py                 # real/audio/에 소리 내려받기(카테고리마다 40개)
for s in 7 11 23; do ./venv/bin/python night.py $s && mkdir -p real/all/n$s && mv real/night* real/all/n$s/; done
# 숨소리 거르기 값을 고를 때 쓰지 않은 녹음(ESC-50 fold 4·5)으로만 만든 밤
for s in 101 202 303; do FOLDS=4,5 ./venv/bin/python night.py $s && mkdir -p real/held/h$s && mv real/night* real/held/h$s/; done
cd ../.. && GOYO_EVAL_DIR=tools/eval/real/held GOYO_EVAL_SWEEP=1 ./gradlew :detector:test --tests '*RealNightEvalTest*'
```

- `night.py`: 60분짜리 밤을 만듭니다. 배경 소음(-62dBFS) 위에 실제 코골이 구간(5분 3번, 1분 2번)과 숨소리·기침·웃음 등을 섞고, 30초 칸마다 정답을 남깁니다.
- 결과는 `real/report.txt`, 임계값 비교는 `real/sweep.txt`에 남습니다.
- 실제 머리맡 녹음이 생기면 같은 형식(`night.wav`, `night_scores.csv`, `night_truth.csv`)으로 넣어 평가하세요.
- 소리 파일(`real/`)은 저장소에 넣지 않습니다(ESC-50은 비상업 라이선스).
