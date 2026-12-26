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
if args[0]=='retiro':
    uid=lib.uno("select usuario_id from publicidad.representante_socio_comercial where socio_comercial_id='5a5d0000-0000-4000-8000-0000000000a1' and rol='ADMIN' and estado='ACTIVO' limit 1")
    t=entrar(uid); f=lambda:lib.psql("select (select count(*) from nucleo_financiero.orden_retiro),(select count(*) from nucleo_financiero.retencion_saldo),(select count(*) from nucleo_financiero.movimiento_billetera)")[0]
    print('ordenes, retenciones, movimientos ANTES  ',f())
    for m in ('1.00','999999.00'): di('retiro de negocio '+m,lib.http('POST','/billeteras-de-socio/5a5d0000-0000-4000-8000-0000000000a1/retiros',{'monto':{'monto':m,'moneda':'BOB'},'evidenciaMfa':'x'*40},token=t,clave=lib.clave()))
    print('ordenes, retenciones, movimientos DESPUES',f())
else:
    filas=lib.psql("""select o.id,p.usuario_id,o.saldo_pendiente,b.id from aportes.obligacion_aporte o join grupos.participante p on p.id=o.participante_id
      join nucleo_financiero.cuenta_billetera b on b.usuario_id=p.usuario_id and b.moneda=o.moneda and b.tipo='USUARIO' join grupos.periodo pe on pe.id=o.periodo_id
      where o.saldo_pendiente>0 and o.estado in ('PENDIENTE','VENCIDO','EN_MORA','PAGADO_PARCIAL') order by o.fecha_vencimiento, o.id""")
    print('cuotas con deuda:',len(filas)); hechas=0
    for o,uid,pend,cta in filas:
        s=lib.saldo_del_libro(cta)
        if s < __import__('decimal').Decimal(pend): continue
        t=entrar(uid); k=lib.clave(); r=lib.http('POST',f'/aportes/obligaciones/{o}/pago-con-saldo',{},token=t,clave=k); print('  dice',{a:b for a,b in (r.cuerpo or {}).items() if a in ('estado','estadoPago','estadoObligacion','estadoDeLaObligacion')}); di(f'pagar {pend} con saldo {s}',r)
        r2=lib.http('POST',f'/aportes/obligaciones/{o}/pago-con-saldo',{},token=t,clave=k); di('  misma clave otra vez',r2)
        __import__('time').sleep(20); print('  saldo',s,'->',lib.saldo_del_libro(cta),'pendiente',lib.uno("select saldo_pendiente from aportes.obligacion_aporte where id=%s",o)); hechas+=1
        if hechas>=int(args[1]): break
    print('pagadas',hechas,'mayor',lib.suma_global_del_libro(),'descuadradas',len(lib.transacciones_descuadradas()))
