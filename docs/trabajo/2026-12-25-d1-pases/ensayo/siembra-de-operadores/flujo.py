import json,re,html,hmac,struct,base64,time,uuid,urllib.request,urllib.error,sys
B='http://127.0.0.1:18080';op=urllib.request.build_opener(urllib.request.ProxyHandler({}))
def api(m,p,b=None,t=None):
    h={'Content-Type':'application/json','Idempotency-Key':str(uuid.uuid4()),'X-Correlation-Id':str(uuid.uuid4())}
    if t:h['Authorization']='Bearer '+t
    try:
        with op.open(urllib.request.Request(B+p,json.dumps(b).encode() if b is not None else None,h,method=m),timeout=60) as r: s=r.read();return r.status,(json.loads(s) if s else None)
    except urllib.error.HTTPError as e:
        s=e.read()
        try:return e.code,json.loads(s)
        except Exception:return e.code,s[:200]
def totp(s,d=0):
    h=hmac.new(base64.b32decode(s+'='*(-len(s)%8)),struct.pack('>Q',int(time.time())//30+d),'sha1').digest();i=h[-1]&15
    return '%06d'%((struct.unpack('>I',h[i:i+4])[0]&0x7fffffff)%1000000)
ult={}
def cod(s):
    w=int(time.time())//30
    while ult.get(s)==w: time.sleep(1);w=int(time.time())//30
    ult[s]=w;return totp(s)
def correos(para): return [json.loads(l) for l in open('correos.jsonl') if json.loads(l)['para']==para]
def ver(n,r):
    x=r[1];
    if isinstance(x,dict): x={k:(v if k not in('token','tokenAcceso','tokenRefresco','semilla','uriOtpauth','evidencia','codigosDeRespaldo') else '<oculto>') for k,v in x.items() if k not in('permisosEfectivos',)}
    print(f'{n}: {r[0]}',json.dumps(x,ensure_ascii=False,default=str)[:420]);return r
def activar(correo,clave):
    t=html.unescape(correos(correo)[-1]['texto']);u=re.search(r'https://[^\s"<>]+',t).group(0);tok=re.split(r'[#=/]',u)[-1]
    ver('invitacion '+correo,api('POST','/cuenta/invitacion/consultar',{'token':tok}))
    f=api('POST','/cuenta/invitacion/factor',{'token':tok});sem=f[1]['semilla']
    ver('completar',api('POST','/cuenta/invitacion/completar',{'token':tok,'claveNueva':clave,'factorId':f[1]['factorId'],'codigo':cod(sem)}));return sem
def entrar(correo,clave,sem,extra=None):
    b={'correo':correo,'credencial':clave,'huellaDispositivo':'ensayo-'+correo,'plataforma':'WEB','factor':{'tipo':'TOTP','valor':cod(sem)}};b.update(extra or {});return api('POST','/sesiones',b)
def evid(t,sem,acto,rec):
    b={'proposito':'ADMIN'}
    if acto: b.update({'audiencia':'aportaya-identidad','acto':acto})
    if rec:b['recurso']=rec
    d=api('POST','/sesiones/desafios',b,t)
    if d[0]!=201: ver('desafio '+acto,d);return None
    v=api('POST',f"/sesiones/desafios/{d[1]['desafioId']}/verificacion",{'factor':{'tipo':'TOTP','valor':cod(sem)}},t)
    if v[0]!=200: ver('verificacion',v);return None
    return v[1]['evidencia']
