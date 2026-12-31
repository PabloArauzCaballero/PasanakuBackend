# Carga sintética: N copias del envío real de nucleo-financiero, cada una como otro servicio, cada 30 s; lee :8889 cada 15 s.
import json,sys,time,threading,urllib.request,re
base=json.loads(max(open('out/metricas.json').read().splitlines(),key=len))
N,segundos=int(sys.argv[1]),int(sys.argv[2])
cuerpos=[]
for i in range(N):
    d=json.loads(json.dumps(base))
    for rm in d['resourceMetrics']:
        for a in rm['resource']['attributes']:
            if a['key']=='service.name': a['value']['stringValue']=f'sintetico-{i:02d}'
    cuerpos.append(json.dumps(d))
res={'ok':0,'503':0,'otro':0,'scrapes':0,'series':0,'bytes':0}
fin=time.time()+segundos
def enviar(i):
    time.sleep(i*30/N)
    while time.time()<fin:
        t=str(time.time_ns())
        b=re.sub(r'"timeUnixNano": "\d+"',f'"timeUnixNano": "{t}"',cuerpos[i]).encode()
        try: urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:14318/v1/metrics',b,{'Content-Type':'application/json'}),timeout=10).read(); res['ok']+=1
        except urllib.error.HTTPError as e: res['503' if e.code==503 else 'otro']+=1
        except Exception: res['otro']+=1
        time.sleep(30)
def leer():
    while time.time()<fin:
        time.sleep(15)
        try:
            x=urllib.request.urlopen('http://127.0.0.1:18889/metrics',timeout=10).read().decode()
            res['scrapes']+=1; l=[s for s in x.splitlines() if s and s[0]!='#']; res['series']=len(l); res['bytes']=len(x)
            open('ultimo.prom','w').write(x)
        except Exception: pass
hs=[threading.Thread(target=enviar,args=(i,)) for i in range(N)]+[threading.Thread(target=leer)]
[h.start() for h in hs]; [h.join() for h in hs]
print(json.dumps(res))
