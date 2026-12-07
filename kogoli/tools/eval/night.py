# 실행 위치: tools/eval (real/ 폴더에 esc50.csv, yamnet_class_map.csv, audio/)
"""60분짜리 가상의 밤: 조용한 배경 + 실제 코골이 구간 + 숨소리·기침 등 다른 소리. 30초 칸마다 정답을 남깁니다."""
import glob, random, numpy as np, soundfile as sf, csv, sys
from score import load16k, windows, it, inp, out
import os
NAMES=["Speech","Whispering","Laughter","Crying, sobbing","Baby cry, infant cry","Sigh","Groan","Grunt","Wheeze","Gasp","Pant","Cough","Throat clearing","Sneeze","Sniff","Hiccup","Dog","Rain","Knock","Vacuum cleaner","Typing","Tick-tock","Walk, footsteps","Music","Television","Radio"]
cmap={r[2]:int(r[0]) for r in list(csv.reader(open("real/yamnet_class_map.csv")))[1:]}
OTHER=[cmap[n] for n in NAMES]
def scores4(w):
    it.set_tensor(inp[0]['index'],w.astype(np.float32)); it.invoke()
    o=it.get_tensor(out[0]['index']).reshape(-1,521).max(0)
    return o[38],o[0],o[36],max(o[i] for i in OTHER)
random.seed(int(sys.argv[1]) if len(sys.argv)>1 else 7); np.random.seed(int(sys.argv[1]) if len(sys.argv)>1 else 7)
SR=16000; SEG=30*SR; NSEG=120
clips={}
FOLDS=set(int(x) for x in os.environ.get("FOLDS","1,2,3,4,5").split(","))
fold={r["filename"]:int(r["fold"]) for r in csv.DictReader(open("real/esc50.csv"))}
for p in glob.glob("real/audio/*/*.wav"):
    if fold[p.split('/')[-1]] in FOLDS: clips.setdefault(p.split('/')[-2],[]).append(p)
cache={}
def get(p):
    if p not in cache: cache[p]=load16k(p)
    return cache[p]
def rms_db(x): return 20*np.log10(np.sqrt(np.mean(x**2))+1e-9)
def at_level(x,db):
    return x*(10**((db-rms_db(x))/20))
night=(np.random.randn(NSEG*SEG)*10**(-62/20)).astype(np.float32)   # 배경 약 -62dBFS
label=["quiet"]*NSEG
# 코골이 구간: 5분 3번, 1분 2번
for start,length in [(10,10),(40,10),(75,10),(100,2),(112,2)]:
    level=random.uniform(-36,-22)
    for s in range(start,start+length):
        label[s]="snoring"
        for k in range(6):
            x=at_level(get(random.choice(clips["snoring"])),level+random.uniform(-4,4))
            o=s*SEG+k*5*SR; night[o:o+len(x)]+=x[:SEG-k*5*SR]
# 숨소리 10칸(코골이 없는 칸에)
free=[i for i in range(NSEG) if label[i]=="quiet"]
for s in random.sample(free,10):
    label[s]="breathing"
    for k in range(0,30,10):
        x=at_level(get(random.choice(clips["breathing"])),random.uniform(-38,-26))
        o=s*SEG+k*SR; night[o:o+len(x)]+=x
free=[i for i in range(NSEG) if label[i]=="quiet"]
others=["coughing","sneezing","laughing","crying_baby","clock_tick","door_wood_knock","keyboard_typing","dog","footsteps","washing_machine","vacuum_cleaner","rain"]
for s in random.sample(free,18):
    c=random.choice(others); label[s]=c
    x=at_level(get(random.choice(clips[c])),random.uniform(-34,-20))
    o=s*SEG+random.randint(0,20)*SR; night[o:o+len(x)]+=x
night=np.clip(night,-1,1)
pcm=(night*32767).astype(np.int16)
sf.write("real/night.wav",pcm,SR,subtype="PCM_16")
# 앱과 같은 창(15600샘플, 7680 간격)으로 점수. 창의 앞 24샘플로 열쇠를 만듭니다.
f=pcm.astype(np.float32)/32768
with open("real/night_scores.csv","w") as fo:
    for s,w in windows(f):
        a,b,c,d=scores4(w)
        fo.write(" ".join(str(v) for v in pcm[s:s+24])+f",{a:.5f},{b:.5f},{c:.5f},{d:.5f}\n")
with open("real/night_truth.csv","w") as fo:
    for i,l in enumerate(label): fo.write(f"{i},{l}\n")
from collections import Counter; print(Counter(label))
