"""Entra con un usuario por cargo (clave y segundo factor reales) y pregunta por cada operacion del catalogo."""
import sys,json,re,glob,subprocess,uuid,time,collections,urllib.request,urllib.error
from concurrent.futures import ThreadPoolExecutor
import os
# Antes: bash despliegue/ensayos/ciclo_central_stack.sh. Se corre desde la raiz del repositorio.
S=os.environ.get('SALIDA','/tmp/')+'/'; R=os.getcwd()+'/'
sys.path.insert(0,R+'scripts'); import pathlib, ciclo_central_recorrido as c
c.B=c.Bitacora(pathlib.Path(S+'cargos-http.txt')); c.B.linea=lambda t='': c.B.f.write(t+'\n')
cargos=[x[0] for x in c.sql("select codigo from identidad.rol where codigo not like 'SERVICIO%' and codigo not in ('PARTICIPANTE','ORGANIZADOR','ANUNCIANTE') order by 1")]
c.OPERADORES={r:(f"RC{i:03d}",f"+59100008{i:03d}",r) for i,r in enumerate(cargos)}
prep=c.preparar()
concesiones=collections.defaultdict(set)
for r,p in c.sql("select r.codigo,p.codigo from identidad.rol_permiso x join identidad.rol r on r.id=x.rol_id join identidad.permiso p on p.id=x.permiso_id"): concesiones[r].add(p)
# lo que el codigo pide en cada metodo
pide={}
K=collections.defaultdict(dict)
for f in glob.glob(R+'servicios/*/src/main/java/**/*.java',recursive=True):
    for a,b in re.findall(r'static final String (\w+)\s*=\s*"([A-Z_0-9]+)"',open(f).read()): K[f[len(R):].split('/')[1]][a]=b
for f in glob.glob(R+'servicios/*/src/main/java/**/*.java',recursive=True):
    sv=f[len(R):].split('/')[1]; t=open(f).read()
    if '@Permiso' not in t: continue
    for m in re.finditer(r'((?:@\w+(?:\((?:[^()]|\([^()]*\))*\))?\s+(?://[^\n]*\n\s*)*)+)public [^;{(]*?\b(\w+)\s*\(',t):
        a=m.group(1)
        if '@Permiso' in a or '@Publico' in a:
            pide[(sv,m.group(2))]=(lambda z:set(re.findall(r'"([A-Z_0-9]+)"',z))|{K[sv][w] for w in re.findall(r'\b[A-Z][A-Z_]+\b',re.sub(r'"[^"]*"','',z)) if w in K[sv]})(' '.join(re.findall(r'@Permiso(?:Alternativo)?\(([^)]*)\)',a))) if '@Publico' not in a else None
ops=[o for o in json.load(open(R+'servicios/auditoria/src/main/resources/catalogo/catalogo-operaciones.json')) if not o['ruta'].startswith('/sesiones') and (o['metodo'],o['ruta'])!=('DELETE','/sesion')]
ip={s:subprocess.run(['docker','inspect','-f','{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}','aportaya-'+s],capture_output=True,text=True).stdout.split()[0] for s in {o['servicio'] for o in ops}}
import yaml
ARCHIVO=set()
for y in glob.glob(R+'servicios/*/src/main/resources/openapi/*.yaml'):
    for ru,ms in yaml.safe_load(open(y))['paths'].items():
        for me,o in ms.items():
            if isinstance(o,dict) and 'multipart/form-data' in str((o.get('requestBody')or{}).get('content',{})): ARCHIVO.add(y.split('/')[-6]+'-'+o['operationId'])
print('con archivo',len(ARCHIVO))
INV=subprocess.run(['docker','exec','aportaya-identidad','printenv','INVITACIONES_CLAVE'],capture_output=True,text=True).stdout.strip().encode()
FIRMA=lambda u,cod:c.hmac.new(INV,f'desafio-factor:{u}:{cod}'.encode(),c.hashlib.sha256).hexdigest()
def super_admin():
    tel=prep['ops']['SUPER_ADMIN'][0]; cor='super.recorrido@ejemplo.invalid'; u=c.uno(f"select id from identidad.usuario where telefono_e164='{tel}'")
    P=c.PIMIENTA_LOCAL.encode(); H=lambda b:c.hmac.new(P,b,c.hashlib.sha256).hexdigest()
    c.sql(f"update identidad.usuario set correo='{cor}',correo_verificado_en=now() where id='{u}'; insert into identidad.token_verificacion (id,usuario_id,politica_id,tipo_token,proposito,hash_token,algoritmo_hash,canal_entrega,destino_enmascarado,estado,expira_en,max_intentos,reenvios,ip_origen,agente_usuario,correlation_id,clave_idempotencia,firma_hmac) select gen_random_uuid(),'{u}',p.id,'OTP','VERIFICACION_CORREO',gen_random_uuid()::text,'HMAC-SHA256','CORREO','***','CONSUMIDO',now()+interval '10 minutes',5,0,'127.0.0.1'::inet,'recorrido',gen_random_uuid(),'recorrido-'||gen_random_uuid(),'{H(b'destino'+bytes(1)+cor.encode())}' from identidad.politica_token p where p.proposito='VERIFICACION_CORREO' limit 1")
    base={'telefonoE164':tel,'credencial':prep['clave'],'huellaDispositivo':prep['huella'],'plataforma':'WEB'}
    r=c.http('POST','/sesiones',cuerpo=base); print('SUPER_ADMIN paso 1',r.estado,str({k:v for k,v in (r.cuerpo or {}).items() if k in('codigo','mensaje')})[:150])
    h=c.uno(f"select hash_token from identidad.token_verificacion where usuario_id='{u}' and proposito='SEGUNDO_FACTOR' order by emitido_en desc limit 1")
    cod=next((f'{n:06d}' for n in range(10**6) if FIRMA(u,f'{n:06d}')==h),None); print('codigo hallado',cod is not None)
    base['codigoCorreo']=cod; base['factor']={'tipo':'TOTP','valor':c.totp(prep['ops']['SUPER_ADMIN'][1])}
    r=c.http('POST','/sesiones',cuerpo=base); return r['tokenAcceso'],None
def pedir(o,tok):
    ruta=re.sub(r'\{[^}]+\}',lambda m:str(uuid.uuid4()),o['ruta'])
    h={'Authorization':'Bearer '+tok,'Accept':'*/*','Idempotency-Key':str(uuid.uuid4()),'X-Request-Id':str(uuid.uuid4())}
    d=None
    if o['metodo']!='GET':
        d=b'{}'; h['Content-Type']='application/json'
        if o['id'] in ARCHIVO: d=b'--x\r\nContent-Disposition: form-data; name="archivo"; filename="a.png"\r\nContent-Type: image/png\r\n\r\nx\r\n--x--\r\n'; h['Content-Type']='multipart/form-data; boundary=x'
    q=urllib.request.Request(f"http://{ip[o['servicio']]}:8080{ruta}",data=d,headers=h,method=o['metodo'])
    try:
        with urllib.request.urlopen(q,timeout=30) as r: return r.status
    except urllib.error.HTTPError as e: e.read(); return e.code
    except Exception as e: return type(e).__name__
salida={}
for r in cargos:
    try: tok,_=super_admin() if r=='SUPER_ADMIN' else c.ingresar(prep['ops'][r][0],prep['clave'],prep['huella'],prep['ops'][r][1],r)
    except Exception as e: salida[r]={'login':str(e)[:200]}; print(r,'NO ENTRA',str(e)[:160],flush=True); continue
    carga=json.loads(c.base64.urlsafe_b64decode(tok.split('.')[1]+'=='))
    with ThreadPoolExecutor(8) as ex: st=list(ex.map(lambda o:pedir(o,tok),ops))
    salida[r]={'token':{k:v for k,v in carga.items() if k in('rol','permisos')},'estados':{o['id']:s for o,s in zip(ops,st)}}
    print(r,dict(collections.Counter(str(s) for s in st)),flush=True)
json.dump({'salida':salida,'concesiones':{k:sorted(v) for k,v in concesiones.items()},'pide':{f'{a}-{b}':(sorted(v) if v is not None else None) for (a,b),v in pide.items()},'ops':[{k:o[k] for k in('id','servicio','metodo','ruta','operationId')} for o in ops]},open(S+'cargos.json','w'))
