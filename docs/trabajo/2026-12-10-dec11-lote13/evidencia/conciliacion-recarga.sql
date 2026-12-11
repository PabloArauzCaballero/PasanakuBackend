-- Cuenta sintetica B: ordenes de recarga, asientos que generaron (debe/haber) y saldo contra movimientos.
\echo '== ordenes (una por recorrido; clave de idempotencia unica por cuenta)'
select estado, monto_bruto, monto_acreditado, moneda, qr_origen, (pago_id is not null) con_pago from nucleo_financiero.orden_recarga where cuenta_billetera_id='e2e00000-0000-4000-8000-0000000b0002' order by solicitada_en;
\echo '== asientos de esas ordenes: debe = haber por asiento'
select a.numero, a.estado, a.origen_tipo, sum(m.debe) debe, sum(m.haber) haber, (sum(m.debe)=sum(m.haber)) cuadra
from nucleo_financiero.asiento_contable a join nucleo_financiero.movimiento_contable m on m.asiento_id=a.id
where a.origen_id in (select coalesce(transaccion_id, id) from nucleo_financiero.orden_recarga where cuenta_billetera_id='e2e00000-0000-4000-8000-0000000b0002') or a.origen_id in (select id from nucleo_financiero.orden_recarga where cuenta_billetera_id='e2e00000-0000-4000-8000-0000000b0002')
group by 1,2,3 order by 1;
\echo '== saldo de la cuenta vs suma de movimientos (creditos - debitos)'
select c.saldo_disponible, (select coalesce(sum(case sentido when 'CREDITO' then monto else -monto end),0) from nucleo_financiero.movimiento_billetera where cuenta_billetera_id=c.id) desde_movimientos from nucleo_financiero.cuenta_billetera c where c.id='e2e00000-0000-4000-8000-0000000b0002';
\echo '== mayor global: asientos descuadrados'
select count(*) descuadrados from (select asiento_id from nucleo_financiero.movimiento_contable group by 1 having sum(debe)<>sum(haber)) x;
