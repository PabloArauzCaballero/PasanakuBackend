-- Datos sinteticos para probar consultas/devoluciones-sin-aplicar.sql en una base descartable. Nunca en un servidor.
set session_replication_role=replica;
create function pg_temp.u(int) returns uuid language sql as $$ select ('00000000-0000-0000-0009-'||lpad($1::text,12,'0'))::uuid $$;
create function pg_temp.fondo(ev int, f int, partes jsonb, hecho bool) returns void language sql as $$
 insert into garantia.evento_dominio(id,tipo,agregado,agregado_id,payload,correlation_id) values (pg_temp.u(ev),'garantia.fondo_devuelto','fondo_garantia',pg_temp.u(f),jsonb_build_object('devoluciones',partes),pg_temp.u(1));
 insert into nucleo_financiero.evento_consumido(id_evento,consumidor) select pg_temp.u(ev),'nucleo-financiero.fondo-devuelto-billeteras' where hecho $$;
create function pg_temp.tx(f int, quien int, m numeric) returns void language sql as $$
 insert into nucleo_financiero.transaccion_billetera(tipo,estado,moneda,monto_total,origen_tipo,origen_id,canal,clave_idempotencia,hash_registro) values ('DEVOLUCION','APLICADA','BOB',m,'AJUSTE',pg_temp.u(f),'API','fondo-devuelto:'||pg_temp.u(f)||':'||pg_temp.u(quien),repeat('0',64)) $$;
create function pg_temp.asi(o text, org int, m numeric, rev uuid default null) returns uuid language sql as $$
 with a as (insert into nucleo_financiero.asiento_contable(fecha,glosa,origen_tipo,origen_id,estado,asiento_reversa_id) values (now(),'sint',o,pg_temp.u(org),case when rev is null then 'CONFIRMADO' else 'REVERSADO' end,rev) returning id),
 b as (insert into nucleo_financiero.movimiento_contable(asiento_id,cuenta_id,debe,haber,moneda,descripcion) select a.id,pg_temp.u(5),x.d,x.h,'BOB','sint' from a,(values (m,0::numeric),(0,m)) x(d,h)) select id from a $$;
create function pg_temp.com(ev int, dv int, m text, hecho bool) returns void language sql as $$
 insert into tarifas.evento_dominio(id,tipo,agregado,agregado_id,payload,correlation_id) values (pg_temp.u(ev),'tarifas.comision_devuelta','devolucion_comision',pg_temp.u(ev),jsonb_build_object('devengoId',pg_temp.u(dv),'monto',m,'moneda','BOB','total','false'),pg_temp.u(1));
 insert into nucleo_financiero.evento_consumido(id_evento,consumidor) select pg_temp.u(ev),'nucleo-financiero.comision-devuelta' where hecho $$;
create function pg_temp.pp(a int, m1 text, b int, m2 text, mon text) returns jsonb language sql as $$ select jsonb_build_array(jsonb_build_object('participanteId',pg_temp.u(a),'monto',m1,'moneda',mon),jsonb_build_object('participanteId',pg_temp.u(b),'monto',m2,'moneda',mon)) $$;
-- 100: espera BOB 50 · 101: espera USD 10 · 102: sana · 103: a una persona no se le acredito · 104: importe equivocado · 105: billeteras bien, sin asiento
select pg_temp.fondo(100,200,pg_temp.pp(1,'30.00',2,'20.00','BOB'),false); select pg_temp.fondo(101,201,pg_temp.pp(1,'5.00',2,'5.00','USD'),false);
select pg_temp.fondo(102,202,pg_temp.pp(1,'10.00',2,'15.00','BOB'),true); select pg_temp.tx(202,1,10); select pg_temp.tx(202,2,15); select pg_temp.asi('AJUSTE',202,25);
select pg_temp.fondo(103,203,pg_temp.pp(1,'10.00',2,'15.00','BOB'),true); select pg_temp.tx(203,1,10); select pg_temp.asi('AJUSTE',203,25);
select pg_temp.fondo(104,204,pg_temp.pp(1,'10.00',2,'15.00','BOB'),true); select pg_temp.tx(204,1,10); select pg_temp.tx(204,2,14); select pg_temp.asi('AJUSTE',204,25);
select pg_temp.fondo(105,205,pg_temp.pp(1,'10.00',2,'15.00','BOB'),true); select pg_temp.tx(205,1,10); select pg_temp.tx(205,2,15);
-- 110: espera BOB 7 · 111: devuelta entera, sana · 112 y 114: dos parciales, sana · 113: atendida sin asiento
select pg_temp.com(110,210,'7.00',false); select pg_temp.com(111,211,'9.00',true); select pg_temp.com(112,212,'2.00',true); select pg_temp.com(114,212,'3.00',true); select pg_temp.com(113,213,'4.00',true);
select pg_temp.asi('COMISION',210,7); select pg_temp.asi('COMISION',211,9,pg_temp.asi('COMISION',211,9)); select pg_temp.asi('COMISION',212,8); select pg_temp.asi('COMISION',212,2); select pg_temp.asi('COMISION',212,3); select pg_temp.asi('COMISION',213,4);
