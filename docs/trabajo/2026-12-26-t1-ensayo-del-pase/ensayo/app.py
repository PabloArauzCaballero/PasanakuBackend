"""app.py <salida.json> : abre sesion de la persona de prueba y deja token, semilla y los ids. No imprime secretos."""
import sys,json; sal=sys.argv[1]; sys.argv=['x','nada']
src=open(__import__('os').environ['S']+'/pago.py').read().split("if args[0]=='retiro'")[0]
exec(src.replace("print('ingreso',cod,r.estado,r.codigo or ''); return r.cuerpo['tokenAcceso']","print('ingreso',cod,r.estado,r.codigo or ''); globals()['SEM']=sem; return r.cuerpo['tokenAcceso']"))
uid=lib.uno("select id from identidad.usuario where codigo_publico='USR000002'"); t=entrar(uid)
cta=lib.uno("select id from nucleo_financiero.cuenta_billetera where usuario_id=%s and moneda='BOB' and tipo='USUARIO'",uid)
pub=lib.psql("select p.id,p.precio from publicidad.publicacion_comercial p where p.precio<=100 and p.estado in ('PUBLICADA','ACTIVA','VIGENTE') order by p.precio limit 1",comprobar=False)
ob=lib.uno("select o.id from aportes.obligacion_aporte o join grupos.participante p on p.id=o.participante_id where p.usuario_id=%s and o.saldo_pendiente>0 and o.estado<>'CUBIERTO_POR_GARANTIA' order by o.saldo_pendiente limit 1",uid)
otro=lib.uno("select alias from nucleo_financiero.alias_billetera limit 1") if lib.uno("select to_regclass('nucleo_financiero.alias_billetera')") else ''
tel=lib.uno("select u.telefono_e164 from identidad.usuario u join nucleo_financiero.cuenta_billetera b on b.usuario_id=u.id and b.moneda='BOB' where u.codigo_publico='USR000003'")
tel=lib.uno("select p.alias from grupos.participante p join identidad.usuario u on u.id=p.usuario_id where u.codigo_publico<>'USR000002' and p.alias is not null and (select count(distinct usuario_id) from grupos.participante x where x.alias=p.alias)=1 and exists (select 1 from nucleo_financiero.cuenta_billetera b where b.usuario_id=u.id and b.moneda='BOB') limit 1")
json.dump({'token':t,'semilla':SEM,'cuenta':cta,'publicacion':pub[0][0] if pub else '','precio':pub[0][1] if pub else '','cuota':ob or '','telefono':tel or ''},open(sal,'w')); print('publicacion',bool(pub),'cuota',bool(ob),'telefono',bool(tel))
