"""Tandas mezcladas: las once cuentas de servicio con clave y TOTP buenos, y personas (telefonos sinteticos que no existen: pagan el mismo calculo)."""
import base64,hmac,json,struct,subprocess,sys,time,threading,urllib.request,urllib.error,collections
N=sys.argv[1]
def sh(*a): return subprocess.run(a,capture_output=True,text=True).stdout.strip()
C={}
for l in open(sys.argv[2]):
    k,v=l.strip().split("=",1); n,c=k.split("_SERVICIO_"); C.setdefault(n,{})[c]=base64.b64decode(v).decode()
def totp(s):
    h=hmac.new(base64.b32decode(s+"="*(-len(s)%8)),struct.pack(">Q",int(time.time())//30),"sha1").digest(); i=h[-1]&15
    return "%06d"%((struct.unpack(">I",h[i:i+4])[0]&0x7fffffff)%1000000)
ini=lambda: sh("docker","inspect","-f","{{.State.StartedAt}}",N)
for _ in range(90):
    if subprocess.run(["docker","exec",N,"wget","-q","-O","/dev/null","http://127.0.0.1:8080/actuator/health/readiness"],capture_output=True).returncode==0: break
    time.sleep(2)
ip=sh("docker","inspect","-f","{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}",N).split()[0]
def uno(g,c,r):
    t=time.time()
    try:
        q=urllib.request.Request(f"http://{ip}:8080/sesiones",json.dumps(c).encode(),{"Content-Type":"application/json"})
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(q,timeout=90) as x: e="token" if json.load(x).get("tokenAcceso") else "sin token"
    except urllib.error.HTTPError as x: e=f"{x.code} {json.load(x).get('codigo')}"
    except Exception as x: e="CORTADA"
    r.append((g,time.time()-t,e))
for n in map(int,sys.argv[3:]):
    time.sleep(31-time.time()%30); a=ini(); s=list(C.items())[:min(n,11)] if n!=40 and n!=100 else list(C.items())
    ped=[("servicio",{"telefonoE164":c["TELEFONO"],"credencial":c["CLAVE"],"huellaDispositivo":"ensayo-"+k,"plataforma":"WEB","factor":{"tipo":"TOTP","valor":totp(c["TOTP_SEMILLA"])}}) for k,c in s]
    ped+=[("persona",{"telefonoE164":"+5917998%04d"%i,"credencial":"clave-sintetica-de-ensayo","huellaDispositivo":"p","plataforma":"ANDROID"}) for i in range(n-len(ped))]
    r=[]; h=[threading.Thread(target=uno,args=(*p,r)) for p in ped]; [x.start() for x in h]; [x.join() for x in h]; time.sleep(2)
    for g in ("servicio","persona"):
        x=sorted(t for y,t,_ in r if y==g)
        if x: print(f"{n:3} a la vez · {g:8} {len(x):3}: mitad {x[len(x)//2]:.1f}s, el mas lento {x[-1]:.1f}s, pasan de 10 s {sum(t>10 for t in x)} · {dict(collections.Counter(e for y,_,e in r if y==g))}",flush=True)
    print("     identidad","SE REINICIO" if ini()!=a else "sigue arriba",sh("docker","exec",N,"sh","-c","grep VmHWM /proc/1/status"),flush=True)
