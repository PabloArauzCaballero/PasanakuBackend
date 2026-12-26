import sys,os,time,json,uuid,threading,subprocess,urllib.request,urllib.error,pathlib
R=os.getcwd()+'/'; sys.path.insert(0,R+'scripts'); import ciclo_central_recorrido as c
c.B=c.Bitacora(pathlib.Path('/dev/null')); c.B.linea=lambda t='':None
ip=lambda s:subprocess.run(['docker','inspect','-f','{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}','aportaya-'+s],capture_output=True,text=True).stdout.split()[0]
I,N=f'http://{ip("identidad")}:8080',f'http://{ip("notificaciones")}:8080'; c.BASE_URL=I
P=8; corrida=uuid.uuid4().hex[:3].upper(); base=int(corrida,16)%900
c.OPERADORES={}
for i in range(P):
    c.OPERADORES[f'ca{corrida}{i}']=(f'CA{corrida}{i}',f'+5910{base:03d}{i}100'[:12],'ADMIN_PLATAFORMA'); c.OPERADORES[f'ct{corrida}{i}']=(f'CT{corrida}{i}',f'+5910{base:03d}{i}200'[:12],'OPERATIONS_ANALYST')
prep=c.preparar(); ent=lambda a:c.ingresar(prep['ops'][a][0],prep['clave'],prep['huella'],prep['ops'][a][1])
def estado(url,tok):
    try:
        with urllib.request.urlopen(urllib.request.Request(url,headers={'Authorization':'Bearer '+tok}),timeout=5) as r: return r.status
    except urllib.error.HTTPError as e: return e.code
URL={'notificaciones':N+'/notificaciones/avisos-internos','identidad':I+'/sesion/tutoriales'}
def evidencia(alias,tok,acto,recurso):
    r=c.http('POST','/sesiones/desafios',tok,{'proposito':'ADMIN','audiencia':'aportaya-identidad','acto':acto,'recurso':recurso},idem=True)
    assert r.estado==201,r.cuerpo
    sem=prep['ops'][alias][1]; paso=int(time.time()//30); marca=c.SECRETOS/('paso-'+c.hashlib.sha256(sem.encode()).hexdigest()[:12])
    while int(time.time()//30)<=int(marca.read_text()): time.sleep(.3)
    marca.write_text(str(int(time.time()//30)))
    v=c.http('POST',f"/sesiones/desafios/{r['desafioId']}/verificacion",tok,{'factor':{'tipo':'TOTP','valor':c.totp(sem)}})
    assert v.estado==200,v.cuerpo
    return v['evidencia']
def medir(tok,acto,tope=20):
    """segundos desde que el acto contesta hasta el primer rechazo en cada servicio"""
    antes={s:estado(u,tok) for s,u in URL.items()}; visto={}; fin=[None]
    def mira(s):
        while s not in visto and (fin[0] is None or time.monotonic()-fin[0]<tope):
            e=estado(URL[s],tok)
            if e==401: visto[s]=time.monotonic()
            time.sleep(.01)
    hs=[threading.Thread(target=mira,args=(s,)) for s in URL]; [h.start() for h in hs]
    r=acto(); fin[0]=time.monotonic(); [h.join() for h in hs]
    return antes,r.estado,{s:(round(max(0,visto[s]-fin[0]),3) if s in visto else None) for s in URL}
ses={}
for i in range(P):
    ses[i]=(ent(f'ca{corrida}{i}'),ent(f'ct{corrida}{i}'))
def revocar(i):
    (ta,_),(tt,ut)=ses[i]; a=c.uno(f"select id from identidad.asignacion_rol where usuario_id='{ut}' and revocada_en is null")
    ev=evidencia(f'ca{corrida}{i}',ta,'REVOCAR_ASIGNACION',a)
    return tt,lambda:c.http('POST',f'/usuarios-internos/asignaciones/{a}/revocacion',ta,{'motivoRevocacion':'Cambio de funcion aprobado','cerrarSesiones':False,'evidenciaMfa':ev},idem=True)
for i in range(6):
    tt,acto=revocar(i); print('revocar un acceso',i+1,*medir(tt,acto),flush=True)
# un cargo pierde un permiso
i=6; (ta,_),(tt,ut)=ses[i]
rol=str(uuid.uuid4()); cod='CORTE_'+corrida
c.sql(f"""insert into identidad.rol(id,codigo,nombre,descripcion,ambito,es_sistema) values('{rol}','{cod}','Prueba de corte','x','GLOBAL',false);
insert into identidad.rol_permiso(rol_id,permiso_id) select '{rol}',id from identidad.permiso where codigo in ('TABLERO_SISTEMAS_VER','AUDITORIA_LEER');
update identidad.asignacion_rol set revocada_en=now(),motivo_revocacion='prueba' where usuario_id='{ut}' and revocada_en is null;
insert into identidad.asignacion_rol(usuario_id,rol_id,ambito,otorgada_por,otorgada_en) select '{ut}','{rol}','GLOBAL',id,now() from identidad.usuario where codigo_publico='SVCAPROVISIO';""")
tt,_=ent(f'ct{corrida}{i}'); ev=evidencia(f'ca{corrida}{i}',ta,'EDITAR_ROL',rol)
print('quitarle un permiso al cargo',*medir(tt,lambda:c.http('PATCH','/roles/'+rol,ta,{'nombre':'Prueba de corte','descripcion':'x','permisos':['TABLERO_SISTEMAS_VER'],'motivo':'Ya no lo necesita','evidenciaMfa':ev},idem=True)),flush=True)
# Kafka detenido
tt,acto=revocar(7); exp=json.loads(c.base64.urlsafe_b64decode(tt.split('.')[1]+'==')); print('vigencia del token (s)',exp['exp']-exp['iat'])
subprocess.run(['docker','pause','aportaya-kafka'],capture_output=True)
print('con Kafka detenido, 20 s',*medir(tt,acto)); subprocess.run(['docker','unpause','aportaya-kafka'],capture_output=True); t=time.monotonic()
while estado(URL['notificaciones'],tt)!=401 and time.monotonic()-t<120: time.sleep(.05)
print('desde que Kafka vuelve:',round(time.monotonic()-t,2),'s')
