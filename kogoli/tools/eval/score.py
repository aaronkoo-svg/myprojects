import glob, os, json, numpy as np, soundfile as sf
from scipy.signal import resample_poly
from ai_edge_litert.interpreter import Interpreter
MODEL=os.path.join(os.path.dirname(os.path.abspath(__file__)),"../../app/src/main/assets/yamnet.tflite")
it=Interpreter(model_path=MODEL); it.allocate_tensors()
inp=it.get_input_details(); out=it.get_output_details()
print("input",[(d['shape'],d['dtype']) for d in inp]); print("output",[(d['name'],d['shape']) for d in out])
WIN,HOP=15600,7680
def load16k(p):
    x,sr=sf.read(p,dtype='float32',always_2d=True); x=x.mean(1)
    if sr!=16000: x=resample_poly(x,16000,sr).astype(np.float32)
    return x
def windows(x):
    s=0
    while s+WIN<=len(x):
        yield s,x[s:s+WIN]; s+=HOP
def classify(w):
    it.set_tensor(inp[0]['index'],w.reshape(inp[0]['shape']).astype(np.float32)); it.invoke()
    o=it.get_tensor(out[0]['index']).reshape(-1,521).max(0)
    return float(o[38]),float(o[0])
if __name__=="__main__":
    res={}
    for p in sorted(glob.glob("real/audio/*/*.wav")):
        x=load16k(p); cat=p.split('/')[-2]
        sc=[classify(w) for _,w in windows(x)]
        res[p]={"cat":cat,"snore":[a for a,b in sc],"speech":[b for a,b in sc]}
    json.dump(res,open("real/clip_scores.json","w"))
    import collections
    by=collections.defaultdict(list)
    for p,r in res.items(): by[r["cat"]].append(max(r["snore"]))
    print("\n카테고리별 클립 최대 Snoring 점수 (0.3 이상인 클립 비율)")
    for c,v in sorted(by.items()):
        v=np.array(v); print(f"{c:16s} n={len(v):2d}  ≥0.3: {np.mean(v>=0.3)*100:5.1f}%   중앙값 {np.median(v):.2f}")
