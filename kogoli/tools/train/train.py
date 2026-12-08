"""
코골이 분류기 학습(로지스틱 회귀). 앱과 같은 yamnet.tflite로 0.975초 창마다 클래스 점수를 내고,
그중 몇 개(FEATURES)로 "코골이 창인가"를 학습합니다.

데이터:
  --esc DIR       ESC-50 소리 폴더(카테고리별 하위 폴더, DIR/../esc50.csv). fold 1~3 학습, 4~5 평가
  --labels ZIP..  앱의 [학습 데이터 보내기]로 받은 파일들. 밤(night) 단위로 나눠 평가

결과: --out 파일(app/src/main/assets/snore_model.txt 형식). 학습 창의 코골이 재현율이 --recall 이상이 되는
가장 높은 기준 확률을 threshold로 씁니다.
"""
import argparse, csv, glob, io, json, os, sys, zipfile
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "eval"))
from score import windows, it, inp, out, load16k  # noqa: E402  (같은 모델·같은 창)

FEATURES = [
    "Snoring", "Breathing", "Snort", "Wheeze", "Gasp", "Pant", "Sigh", "Groan", "Grunt",
    "Speech", "Cough", "Sneeze", "Sniff", "Throat clearing", "Laughter", "Baby cry, infant cry",
    "Dog", "Mechanical fan", "Air conditioning", "Silence", "Music", "Television",
    "Vacuum cleaner", "Inside, small room",
]

CLASS_MAP = os.path.join(HERE, "yamnet_class_map.csv")  # tensorflow/models(Apache 2.0)의 YAMNet 클래스 목록


def class_index():
    rows = list(csv.reader(open(CLASS_MAP)))[1:]
    return {r[2]: int(r[0]) for r in rows}


IDX = None
RULE, CAT = [], []


def full_scores(w):
    it.set_tensor(inp[0]["index"], w.astype(np.float32))
    it.invoke()
    return it.get_tensor(out[0]["index"]).reshape(-1, 521).max(0)


OTHER = ["Speech", "Whispering", "Laughter", "Crying, sobbing", "Baby cry, infant cry", "Sigh", "Groan", "Grunt",
         "Wheeze", "Gasp", "Pant", "Cough", "Throat clearing", "Sneeze", "Sniff", "Hiccup", "Dog", "Rain", "Knock",
         "Vacuum cleaner", "Typing", "Tick-tock", "Walk, footsteps", "Music", "Television", "Radio"]


def rule(vec, th=0.5, margin=0.1):
    """지금 앱의 규칙(감도 보통): 코골이 ≥ 0.5, 다른 소리가 더 높지 않음, 숨소리 차이 ≤ 0.1"""
    sn = vec[IDX["Snoring"]]
    return sn >= th and max(vec[IDX[o]] for o in OTHER) <= sn and vec[IDX["Breathing"]] - sn <= margin


def feats(vec):
    return np.array([vec[IDX[f]] for f in FEATURES], dtype=np.float32)


def gated(x):
    """앱의 소음 게이트 흉내: 클립 안 하위 20% 음량 + 6dB보다 큰 창만"""
    ws = list(windows(x))
    if not ws:
        return []
    db = np.array([20 * np.log10(np.sqrt(np.mean(w ** 2)) + 1e-9) for _, w in ws])
    floor = np.percentile(db, 20)
    return [(s, w) for (s, w), d in zip(ws, db) if d >= floor + 6]


def esc_samples(esc_dir):
    folds = {r["filename"]: int(r["fold"]) for r in csv.DictReader(open(os.path.join(esc_dir, "..", "esc50.csv")))}
    X, y, group, split = [], [], [], []
    for p in sorted(glob.glob(os.path.join(esc_dir, "*", "*.wav"))):
        cat = p.split(os.sep)[-2]
        fold = folds[os.path.basename(p)]
        for _, w in gated(load16k(p)):
            v = full_scores(w)
            if cat == "snoring" and v[IDX["Snoring"]] < 0.05:
                continue  # 코골이 클립 안의 코골이 아닌 부분(숨 들이쉼 사이 등)
            X.append(feats(v)); y.append(1 if cat == "snoring" else 0); RULE.append(rule(v)); CAT.append(cat)
            group.append(f"esc-{os.path.basename(p)}"); split.append("test" if fold >= 4 else "train")
    return X, y, group, split


def decode(data):
    import av
    with av.open(io.BytesIO(data)) as c:
        res = av.AudioResampler(format="flt", layout="mono", rate=16000)
        chunks = []
        for frame in c.decode(audio=0):
            for f in res.resample(frame):
                chunks.append(f.to_ndarray().reshape(-1))
    return np.concatenate(chunks).astype(np.float32) if chunks else np.zeros(0, np.float32)


def label_samples(zips):
    """앱에서 내보낸 파일: 코골이가 걸친 창만(클립 시작 3초 뒤부터 코골이 길이만큼) 라벨을 붙입니다"""
    X, y, group = [], [], []
    for z in zips:
        with zipfile.ZipFile(z) as zf:
            rows = list(csv.DictReader(io.TextIOWrapper(zf.open("labels.csv"), "utf-8")))
            for r in rows:
                x = decode(zf.read(r["file"]))
                a = int(r["startOffsetMs"]) * 16
                b = a + max(int(r["eventDurationMs"]), 975) * 16
                # 앱처럼 조용한 창은 건너뛰고, 코골이가 걸친 창만
                for s, w in gated(x):
                    if s + 15600 < a or s > b:
                        continue
                    v = full_scores(w)
                    if r["label"] == "SNORE" and v[IDX["Snoring"]] < 0.05:
                        continue  # 코골이라고 했지만 그 창에는 코골이 소리가 거의 없음(숨 사이 등)
                    X.append(feats(v)); RULE.append(rule(v)); CAT.append("user-" + r["label"])
                    y.append(1 if r["label"] == "SNORE" else 0)
                    group.append(f"user-{os.path.basename(z)}-{r['night']}")
    return X, y, group


def fit(X, y):
    from sklearn.linear_model import LogisticRegression
    m = LogisticRegression(C=1.0, class_weight="balanced", max_iter=2000)
    m.fit(X, y)
    return m


def pick_threshold(p, y, recall):
    best = 0.5
    for t in np.arange(0.95, 0.04, -0.01):
        pos = p >= t
        if (pos & (y == 1)).sum() / max(1, (y == 1).sum()) >= recall:
            best = float(t)
            break
    return round(best, 2)


def report(name, p, y, t):
    pos = p >= t
    tp = int((pos & (y == 1)).sum()); fp = int((pos & (y == 0)).sum()); fn = int((~pos & (y == 1)).sum())
    print(f"  {name}: 코골이 창 재현율 {tp / max(1, tp + fn) * 100:.1f}% ({tp}/{tp + fn}), 코골이 아닌 창 오탐 {fp}개, 정밀도 {tp / max(1, tp + fp) * 100:.1f}%")


def main():
    global IDX
    ap = argparse.ArgumentParser()
    ap.add_argument("--esc")
    ap.add_argument("--labels", nargs="*", default=[])
    ap.add_argument("--out", required=True)
    ap.add_argument("--recall", type=float, default=0.95)
    ap.add_argument("--version", default="v0")
    a = ap.parse_args()
    IDX = class_index()

    X, y, group, split = [], [], [], []
    if a.esc:
        ex, ey, eg, es = esc_samples(a.esc)
        X += ex; y += ey; group += eg; split += es
    if a.labels:
        lx, ly, lg = label_samples(a.labels)
        # 사용자 밤은 밤 단위로 번갈아 학습/평가
        nights = sorted(set(lg))
        test_nights = set(nights[1::3])
        X += lx; y += ly; group += lg; split += ["test" if g in test_nights else "train" for g in lg]
    X = np.array(X); y = np.array(y); split = np.array(split)
    print(f"창 {len(y)}개(코골이 {int(y.sum())}), 학습 {int((split == 'train').sum())} / 평가 {int((split == 'test').sum())}")

    tr = split == "train"
    m = fit(X[tr], y[tr])
    t = pick_threshold(m.predict_proba(X[tr])[:, 1], y[tr], a.recall)
    print(f"기준 확률 {t}(학습 창 코골이 재현율 {a.recall * 100:.0f}% 이상)")
    report("학습", m.predict_proba(X[tr])[:, 1], y[tr], t)
    if (~tr).any():
        te = ~tr
        report("평가(학습에 안 쓴 녹음) · 학습 모델", m.predict_proba(X[te])[:, 1], y[te], t)
        report("평가(학습에 안 쓴 녹음) · 지금 규칙", np.array(RULE, dtype=float)[te], y[te], 0.5)
        cats = np.array(CAT)
        pm = m.predict_proba(X[te])[:, 1] >= t
        pr = np.array(RULE)[te]
        for c in sorted(set(cats[te])):
            k = cats[te] == c
            if y[te][k].sum() == 0 and (pm[k].any() or pr[k].any()):
                print(f"    잘못 잡은 창 · {c}: 학습 모델 {int(pm[k].sum())}개, 지금 규칙 {int(pr[k].sum())}개")

    # 판정: 떼어 둔 데이터에서 지금 규칙보다 나을 때만 앱에 넣으세요
    if (~tr).any():
        te = ~tr
        pm = m.predict_proba(X[te])[:, 1] >= t
        pr = np.array(RULE)[te]
        yt = y[te] == 1
        def f1(pred):
            tp = (pred & yt).sum(); fp = (pred & ~yt).sum(); fn = (~pred & yt).sum()
            return 2 * tp / max(1, 2 * tp + fp + fn)
        better = f1(pm) > f1(pr) and (pm & ~yt).sum() <= (pr & ~yt).sum() * 1.2 + 1
        print("판정:", "지금 규칙보다 나아요 → app/src/main/assets/snore_model.txt로 넣어도 돼요" if better
              else "지금 규칙보다 못해요 → 앱에 넣지 마세요(라벨을 더 모으세요)")

    # 배포용: 전체 데이터로 다시 학습, 기준 확률은 위에서 고른 값
    final = fit(X, y)
    with open(a.out, "w") as f:
        f.write(f"# 코골이 분류기(tools/train/train.py). 데이터: {'ESC-50' if a.esc else ''} {'사용자 라벨 ' + str(len(a.labels)) + '개 파일' if a.labels else ''}\n")
        f.write(f"version={a.version}\nthreshold={t}\nbias={final.intercept_[0]:.5f}\n")
        for name, w in zip(FEATURES, final.coef_[0]):
            f.write(f"feature={name},{w:.5f}\n")
    print("저장:", a.out)


if __name__ == "__main__":
    main()
