"""Tandas de ingresos simultaneos con credenciales buenas: ingresos.py <NOMBRE=base64 de las cuentas> <cuantos>... Contenedor: idreal."""
import base64,hmac,json,struct,subprocess,sys,time,threading,urllib.request,urllib.error
sys.argv=[sys.argv[0],0,0,0,sys.argv[1]]+sys.argv[2:]
def sh(*a): return subprocess.run(a,capture_output=True,text=True).stdout.strip()
C={}
for l in open(sys.argv[4]):
    k,v=l.strip().split("=",1); n,c=k.split("_SERVICIO_"); C.setdefault(n,{})[c]=base64.b64decode(v).decode()
def totp(s):
    h=hmac.new(base64.b32decode(s+"="*(-len(s)%8)),struct.pack(">Q",int(time.time())//30),"sha1").digest(); i=h[-1]&15
    return "%06d"%((struct.unpack(">I",h[i:i+4])[0]&0x7fffffff)%1000000)
def entrar(n,c,r):
    t=time.time()
    try:
        q=urllib.request.Request(f"http://{ip}:8080/sesiones",json.dumps({"telefonoE164":c["TELEFONO"],"credencial":c["CLAVE"],"huellaDispositivo":"medida-"+n.lower(),"plataforma":"WEB","factor":{"tipo":"TOTP","valor":totp(c["TOTP_SEMILLA"])}}).encode(),{"Content-Type":"application/json"})
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(q,timeout=60) as x: e="ok" if json.load(x).get("tokenAcceso") else "sin token"
    except urllib.error.HTTPError as x: e=json.load(x).get("codigo")
    except Exception as x: e=type(x).__name__
    r.append((time.time()-t,n,e))
def once(titulo):
    time.sleep(31-time.time()%30); r=[]; h=[threading.Thread(target=entrar,args=(n,c,r)) for n,c in list(C.items())[:cuantos]]
    [x.start() for x in h]; [x.join() for x in h]; r.sort()
    print(f"{titulo}: mas rapido {r[0][0]:.1f}s, mitad {r[len(r)//2][0]:.1f}s, mas lento {r[-1][0]:.1f}s; pasan de 3 s: {sum(x[0]>3 for x in r)} de {len(r)}; pasan de 10 s: {sum(x[0]>10 for x in r)}; resultado: {sorted({x[2] for x in r})}",flush=True)

ip=sh("docker","inspect","-f","{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}","idreal").split()[0]
for cuantos in map(int,sys.argv[5:]): once(f"{cuantos} ingresos buenos a la vez")
