# Cierre diario: ponerse al día

Los días se cierran de a uno y en orden (CU-51). Si se atrasó, se cierran todos, del más viejo al más nuevo. Cada uno guarda el
saldo que tenía cada cuenta al terminar ese día, así que cerrarlo tarde no cambia el resultado.

**Quién:** una persona con el rol `CONTABILIDAD`. **Dónde:** backoffice → Operación → Cierres diarios.

## 1. Desde qué día
Solo lectura:

```sql
SELECT (SELECT max(fecha) FROM nucleo_financiero.cierre_diario) AS ultimo_cerrado,
       (SELECT min((registrado_en AT TIME ZONE 'America/La_Paz')::date)
          FROM nucleo_financiero.movimiento_billetera) AS primer_dia_con_movimientos;
```

- **Hay un último cerrado:** el que sigue es ese día más uno. No se puede elegir otro.
- **No hay ninguno:** el primero lo elige Contabilidad. Conviene el primer día con movimientos: **los anteriores al que elija no
  se van a poder cerrar después.**

## 2. Cerrar cada día
Cerrar el día en la pantalla y seguir con el siguiente.

**Va a quedar «con observaciones», y es esperable:** un día cuadra solo si su custodia ya se concilió (CU-50), y la conciliación
pide que el día esté cerrado. Hasta que se resuelva esa vuelta, conciliar la custodia después de cerrar no cambia el cierre.
Los saldos guardados son correctos igual.

| Si dice | Qué hacer |
| --- | --- |
| `AP-CU51-09` | No es el que sigue. El mensaje del servicio dice cuál. |
| `AP-CU51-03` | Hay asientos sin confirmar de ese día: resolverlos primero. |
| `AP-CU51-08` | `aportes` no contestó. Esperar y repetir; no quedó nada a medias. |
| `AP-CU51-06` | Todavía no son las 00:05 del día siguiente. |

## 3. Comprobar
Tiene que devolver **cero filas**: compara cada saldo guardado con el libro de ese día.

```sql
SELECT s.fecha, count(*) AS cuentas_que_no_coinciden
  FROM nucleo_financiero.saldo_diario_billetera s
 WHERE s.saldo_disponible + s.saldo_retenido <> COALESCE((
         SELECT sum(CASE WHEN m.sentido = 'CREDITO' THEN m.monto ELSE -m.monto END)
           FROM nucleo_financiero.movimiento_billetera m
          WHERE m.cuenta_billetera_id = s.cuenta_billetera_id
            AND m.registrado_en < ((s.fecha + 1)::timestamp AT TIME ZONE 'America/La_Paz')), 0)
 GROUP BY s.fecha ORDER BY s.fecha;
```

Días que faltan en el medio (también cero filas):

```sql
SELECT d::date AS falta
  FROM generate_series((SELECT min(fecha) FROM nucleo_financiero.cierre_diario),
                       (SELECT max(fecha) FROM nucleo_financiero.cierre_diario), interval '1 day') d
 WHERE NOT EXISTS (SELECT 1 FROM nucleo_financiero.cierre_diario c WHERE c.fecha = d::date);
```

## Lo que hay que saber
- Los cierres anteriores al 2026-12-25 guardaban el saldo del momento en que se hacían. Si la primera consulta muestra fechas de
  entonces, no se corrigen: están selladas. El extracto de esos días sigue saliendo si el libro los explica.
- **Un día sin cerrar no le impide a nadie bajar su extracto.** El documento dice que hay días sin cerrar; al cerrarlos, deja de decirlo.
