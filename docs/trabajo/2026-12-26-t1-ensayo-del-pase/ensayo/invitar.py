"""Uso: pago3.py retiro | pago <n>   (n = cuantas cuotas pagar)"""
import sys,os,secrets,base64
S=os.environ['S']; A=S+'/pase/w-nuevo'; os.environ['D3_DIR']=S+'/pase/d3'; args=sys.argv[1:]; sys.argv=['x',A,'p']
sys.path[:0]=[S+'/d1/docs/trabajo/2026-12-25-d1-pases/ensayo',A+'/despliegue/ensayos/integracion']
import lib,ejercicio as ej
def entrar(uid):
    cod,tel=lib.psql("select codigo_publico,telefono_e164 from identidad.usuario where id=%s",uid)[0]
    sem=base64.b32encode(secrets.token_bytes(20)).decode(); cl=secrets.token_hex(12)
    lib.psql("INSERT INTO identidad.credencial_acceso (usuario_id,hash_contrasena,algoritmo,parametros_kdf,requiere_cambio,cambiada_en) VALUES (%s,%s,'argon2id','{\"m\":65536,\"t\":3,\"p\":4}'::jsonb,FALSE,now()) ON CONFLICT (usuario_id) DO UPDATE SET hash_contrasena=EXCLUDED.hash_contrasena, requiere_cambio=FALSE",uid,lib.hash_clave(cl))
    lib.psql("UPDATE identidad.factor_mfa SET activo=FALSE, es_principal=FALSE WHERE usuario_id=%s",uid)
    lib.psql("INSERT INTO identidad.factor_mfa (usuario_id,tipo,secreto_cifrado,activo,es_principal,confirmado_en,version_llave) VALUES (%s,'TOTP',%s,TRUE,TRUE,now(),%s)",uid,ej.cifrar(sem),ej.VERSION)
    c=lib.Cuenta(cod,'PARTICIPANTE','x',tel); c.clave=cl; r=ej.sesion(c,sem); print('ingreso',cod,r.estado,r.codigo or ''); return r.cuerpo['tokenAcceso']
def di(n,r): print(f'{n:44} HTTP {r.estado} {r.codigo or ""} {str((r.cuerpo or {}).get("mensaje",""))[:140] if isinstance(r.cuerpo,dict) else ""}')
u=lambda c: lib.uno("select id from identidad.usuario where codigo_publico=%s",c)
G=lib.uno("select p.grupo_id from grupos.participante p join grupos.grupo g on g.id=p.grupo_id where g.estado='ABIERTO_A_INSCRIPCION' and p.usuario_id=%s and p.es_organizador limit 1",u('USR000001'))
inv=[x[0] for x in lib.psql("select u.codigo_publico from identidad.usuario u where u.estado='ACTIVO' and u.codigo_publico like 'USR%%' and u.telefono_e164 ~ '^\\+591[0-9]{8}$' and not exists (select 1 from grupos.participante p where p.usuario_id=u.id and p.grupo_id=%s) and exists (select 1 from nucleo_financiero.cuenta_billetera b where b.usuario_id=u.id) order by 1",G)]
print('grupo',bool(G),'invitables',len(inv)); B=inv[1]; C=inv[2]
ta=entrar(u('USR000001')); tb=entrar(u(B)); tc=entrar(u(C)); telb=lib.uno("select telefono_e164 from identidad.usuario where codigo_publico=%s",B)
r=lib.http('POST',f'/grupos/{G}/invitaciones',{'telefonoInvitado':telb,'nombreSugerido':'Ensayo','canal':'ENLACE'},token=ta,clave=lib.clave()); di('quien administra invita por numero',r)
from urllib.parse import urlparse,parse_qs
q=r.cuerpo or {}; tok=q.get('token'); print('  trae invitacion',bool(q.get('invitacionId')),'enlace',bool(q.get('enlace')),'token',bool(tok))
di('quien NO administra invita',lib.http('POST',f'/grupos/{G}/invitaciones',{'telefonoInvitado':telb,'canal':'ENLACE'},token=tb,clave=lib.clave()))
tid=q.get('tokenId') or lib.uno("select token_id from grupos.invitacion where id=%s",q.get('invitacionId')) if q.get('invitacionId') else None
import re
if not tid and q.get('enlace'):
    m=re.search(r'[0-9a-f]{8}-[0-9a-f-]{27}',q['enlace']); tid=m and m.group(0)
if tok and tid:
    e={'tokenId':tid,'token':tok}
    di('otra persona abre el enlace',lib.http('POST','/grupos/invitaciones/enlace/consultar',e,token=tc))
    v=lib.http('POST','/grupos/invitaciones/enlace/consultar',e,token=tb); di('la invitada abre el enlace',v)
    a={**e,'hashReglamento':(v.cuerpo or {}).get('hashReglamento'),'aceptaReglamento':True}
    di('acepta',lib.http('POST','/grupos/invitaciones/enlace/aceptar',a,token=tb,clave=lib.clave()))
    di('otra vez con el mismo enlace',lib.http('POST','/grupos/invitaciones/enlace/aceptar',a,token=tb,clave=lib.clave()))
print('queda en el grupo:',lib.psql("select estado from grupos.participante where grupo_id=%s and usuario_id=%s",G,u(B)))
