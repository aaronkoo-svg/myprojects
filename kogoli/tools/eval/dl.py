# ESC-50(CC BY-NC 3.0)에서 코골이와 헷갈릴 만한 소리를 내려받습니다. 소리 파일은 저장소에 넣지 않습니다.
import urllib.request
import csv, os, sys, urllib.request, concurrent.futures as cf
base="https://raw.githubusercontent.com/karolpiczak/ESC-50/master/audio/"
rows=list(csv.DictReader(open("real/esc50.csv")))
neg=["breathing","coughing","sneezing","laughing","crying_baby","clock_tick","door_wood_knock","keyboard_typing","vacuum_cleaner","washing_machine","rain","dog","footsteps","snoring"]
want=[]
for c in neg:
    r=[x for x in rows if x["category"]==c]
    want+= r if c=="snoring" else r[:12]
def get(x):
    d=f"real/audio/{x['category']}"; os.makedirs(d,exist_ok=True); p=f"{d}/{x['filename']}"
    if not os.path.exists(p): urllib.request.urlretrieve(base+x["filename"],p)
    return p
with cf.ThreadPoolExecutor(6) as ex: n=len(list(ex.map(get,want)))
print("downloaded",n)
