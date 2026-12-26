from flujo import *
import pickle,subprocess
e=pickle.load(open('e.pkl','rb'));K,a,s=e['K'],e['a'],e['s']
def db(q): return subprocess.run(['docker','exec','-e','PGPASSWORD=pasanaku','d1-siembra','psql','-h','127.0.0.1','-U','pasanaku','-d','pasanaku','-tAc',q],capture_output=True,text=True).stdout.strip()
entrar('sa@ensayo.example',K,s);time.sleep(1)
tx=re.sub(r'\s+',' ',re.sub('<[^>]+>',' ',re.sub('(?s)<style.*?</style>','',correos('sa@ensayo.example')[-1]['texto'])));c=re.search(r'((?:\d ){6})',tx).group(1).replace(' ','')
x=ver('entra SUPER_ADMIN con sus tres cosas',entrar('sa@ensayo.example',K,s,{'codigoCorreo':c}));ts=x[1].get('tokenAcceso')
r=entrar('ap@ensayo.example',K,a);ta=r[1]['tokenAcceso']
n=[0]
def alta(t,sem,rol):
    n[0]+=1
    b={'nombres':'Nueva','apellidos':'Persona '+'AB'[n[0]-1],'correo':f'nueva{n[0]}@ensayo.example','telefono':f'+5917000091{n[0]}','fechaNacimiento':'1990-05-05','departamento':'SISTEMAS','cargo':rol,'rolCodigo':rol,'motivo':'Ensayo del pase: alta nueva'}
    r=api('POST','/usuarios-internos',b,t)
    if r[0]!=201:
        ver('  alta sin evidencia',r)
        rid=db(f"SELECT id FROM identidad.rol WHERE codigo='{rol}'"); b['evidenciaMfa']=evid(t,sem,'CREAR_USUARIO_INTERNO',None); r=api('POST','/usuarios-internos',b,t)
    return ver(f'  alta con cargo {rol}',r)
def cruce(q,t1,s1,ap,t2,s2,rol):
    print(f'\n== {q} pide, {ap} aprueba'); u=alta(t1,s1,rol)
    if u[0]!=201: return
    l=api('GET','/roles/solicitudes',None,t2); p=[z for z in l[1] if z.get('usuarioId')==u[1]['usuarioId']]; print('  la ve en su bandeja:',len(p),[(z['tipo'],z['codigo'],z.get('propuestaPorNombre')) for z in p])
    if not p: return
    sid=p[0]['id']; ver('  se aprueba a si mismo',api('POST',f'/roles/solicitudes/{sid}/aprobacion',{'motivo':'Ensayo del pase','evidenciaMfa':evid(t1,s1,'APROBAR_SOLICITUD_DE_ROL',sid) or 'x'},t1))
    ver('  aprueba la otra persona',api('POST',f'/roles/solicitudes/{sid}/aprobacion',{'motivo':'Ensayo del pase','evidenciaMfa':evid(t2,s2,'APROBAR_SOLICITUD_DE_ROL',sid) or 'x'},t2))
    print('  cargo vigente en la base:',db(f"SELECT count(*) FROM identidad.asignacion_rol WHERE usuario_id='{u[1]['usuarioId']}' AND revocada_en IS NULL"),'| ficha:',db(f"SELECT count(*) FROM identidad.usuario_interno WHERE usuario_id='{u[1]['usuarioId']}'"))
cruce('ADMIN_PLATAFORMA',ta,a,'SUPER_ADMIN',ts,s,'TESORERIA'); cruce('SUPER_ADMIN',ts,s,'ADMIN_PLATAFORMA',ta,a,'CONTABILIDAD')
print('\n== se le quita el cargo a la cuenta vieja'); v='00000000-0000-4000-8000-00000000cccc'
ver('  revocar',api('POST',f'/usuarios-internos/asignaciones/{v}/revocacion',{'motivoRevocacion':'Reemplazada por una cuenta con ficha','cerrarSesiones':True,'evidenciaMfa':evid(ta,a,'REVOCAR_ASIGNACION',v) or 'x'},ta))
