# Runbook — Facturación de publicidad: diferencias que hay que resolver a mano

> Casos CU-114 y CU-104. Las consultas devuelven identificadores y cuentas de filas; no copies importes a tickets.

## 1. La cuenta por cobrar no coincide con su factura

**Síntoma.** `erp` registra `diferencia: la cuenta por cobrar … no coincide en importe o moneda con la factura de
publicidad …`, y sube `aportaya_kafka_cola_muerta_total{topico="aportaya.publicidad.factura_publicidad_generada"}`.

**Qué pasó.** Alguien abrió a mano la cuenta de esa factura (CU-104) por otro importe u otra moneda. El evento no la da por
buena: queda en `aportaya.publicidad.factura_publicidad_generada.DLT` y la deuda real **todavía no se está cobrando**.

**Antes de encender el consumidor**, mirá en `erp` qué cuentas se abrieron a mano y contrastá cada una con su factura en el
backoffice de Publicidad (son bases de dos servicios: no se cruzan con una consulta):

```sql
SELECT id AS cuenta_por_cobrar_id, origen_id AS factura_publicidad_id, moneda
  FROM erp.cuenta_por_cobrar c
 WHERE origen_tipo = 'FACTURA_PUBLICIDAD'
   AND NOT EXISTS (SELECT 1 FROM erp.evento_consumido e WHERE e.id_evento = c.origen_id);
```

**Qué hacer.** Avisar a Contabilidad con los dos identificadores. No reproceses la DLT: mientras la cuenta siga igual, vuelve
a caer. Tampoco cambies ni borres la cuenta en la base: es de solo agregar.

**Pendiente de decisión (Contabilidad).** Una cuenta mal abierta y sin cobros se puede anular con dos personas (CU-210);
quién lo hace y cuándo lo define Contabilidad. El **cliente** no se compara: el evento no lo trae.

### 1.1 La nota de crédito de una factura no entra

**Síntoma.** `erp` registra `La nota de credito … de la factura de publicidad … no entra: …`, y sube
`aportaya_kafka_cola_muerta_total{topico="aportaya.publicidad.factura_publicidad_corregida"}`. La cuenta no cambió.

| Motivo | Qué hacer |
| --- | --- |
| `dejaria un saldo a favor` | Ya había un cobro. Contabilidad decide: si el cobro estaba mal, se anula con dos personas (CU-210) y se reprocesa el mensaje de la DLT. Si la plata entró, qué hacer con el saldo a favor **no está definido**: el mensaje queda ahí. |
| `su cuenta esta por anularse` | Si la anulación se descarta, se reprocesa. Si se confirma, `erp` avisa solo a Publicidad (`erp.cuenta_de_publicidad_anulada`) y al reprocesar queda atendido sin efecto. |
| `su cuenta es en otra moneda` o `ya se emitio con otros datos` | No se reprocesa. Avisar a Contabilidad y a quien opera Publicidad con los dos identificadores. |

Si se anula el último cobro de una factura de publicidad, `erp` avisa `erp.cuenta_de_publicidad_sin_cobros` y Publicidad vuelve a admitir su corrección. Los cobros anulados antes de desplegarlo no mandaron aviso: pasarlos a Contabilidad. Una nota que llega sobre una cuenta ya anulada queda atendida sin efecto y sin alarma.

Reprocesar es seguro: la nota lleva el identificador de la corrección y no entra dos veces, y el aviso a Publicidad se repite.

**Factura cobrada en parte o de más:** se anota para Contabilidad con los dos identificadores. No se resuelve desde acá.

### 1.2 Una corrección aprobada que `erp` no confirma

**Síntoma.** El control diario de Publicidad suma
`aportaya_publicidad_liquidacion_control_total{hallazgo="correccion_sin_confirmar"}` cuando una corrección lleva aprobada más
de 24 horas (`aportaya.publicidad.trabajos.control-liquidaciones.horas-sin-confirmar`) sin confirmación. Ese consumo no se
vuelve a facturar. Suena ALR-84. Buscá el mensaje en la bandeja de colas muertas (ALR-83) y atendelo según la tabla de §1.1. Una anulación
confirmada antes de desplegar `erp.cuenta_de_publicidad_anulada` no mandó aviso: pasala a Contabilidad.

### 1.3 Antes de encender `PUBLICIDAD_APROBAR_CORRECCIONES`

El interruptor no se enciende hasta que estén desplegados juntos `erp` (aviso de anulación y repetición del aviso de la nota)
y `publicidad` (su consumidor y el hallazgo diario), y cargadas las alarmas ALR-83 y ALR-84.

**Comprobante fiscal.** Una factura con factura electrónica no admite corrección (`AP-CU114-19`): todavía nada emite la nota de
crédito fiscal. Las resuelve Contabilidad hasta que defina quién la emite ante Impuestos.

## 2. Un mes que no se puede facturar por consumo en otra moneda

**Síntoma.** Liquidar responde `AP-CU114-06`. Desde este cambio no se genera consumo en otra moneda; puede quedar alguno
anterior, y `impresion_anuncio` y `clic_anuncio` no se modifican.

**Cómo saber si hay**, en `publicidad` (lo esperado es ninguna fila):

```sql
SELECT cta.id AS cuenta_publicitaria_id, to_char(x.cuando AT TIME ZONE 'America/La_Paz', 'YYYY-MM') AS mes,
       x.moneda, count(*) AS filas
  FROM (SELECT anuncio_id, moneda, mostrada_en AS cuando FROM publicidad.impresion_anuncio WHERE costo > 0
        UNION ALL
        SELECT i.anuncio_id, cl.moneda, cl.clic_en
          FROM publicidad.clic_anuncio cl
          JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
         WHERE cl.costo > 0) x
  JOIN publicidad.anuncio a ON a.id = x.anuncio_id
  JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
  JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
  JOIN publicidad.cuenta_publicitaria cta ON cta.id = c.cuenta_publicitaria_id
 WHERE x.moneda <> cta.moneda
 GROUP BY 1, 2, 3
 ORDER BY 1, 2, 3;
```

**Qué hacer.** Si devuelve filas, ese mes no se factura: pasá la cuenta y el mes a Contabilidad, que decide si ese consumo se
condona o se cobra por fuera. No conviertas ni edites filas.

## 3. Quiénes ya se habían pasado del presupuesto o del límite del mes

**Cuándo.** Una vez, **antes** de aplicar el esquema que corrige los topes (contrato 4.1.0). Es de solo lectura. Sale de los
cargos, que no se tocan, así que después de aplicarlo sigue dando lo mismo.

```sql
BEGIN READ ONLY;
SET LOCAL row_security = off;  -- ERROR si este usuario no ve todos los cargos: con él tampoco se aplica el esquema
WITH cargo AS (
  SELECT i.anuncio_id, i.costo, i.mostrada_en AS cuando FROM publicidad.impresion_anuncio i WHERE i.costo > 0
  UNION ALL
  SELECT i.anuncio_id, cl.costo, cl.clic_en
    FROM publicidad.clic_anuncio cl JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
   WHERE cl.costo > 0
), por_campana AS (
  SELECT c.id AS campana_id, c.cuenta_publicitaria_id AS cuenta_id, c.presupuesto_total, c.moneda,
         to_char(g.cuando AT TIME ZONE 'America/La_Paz', 'YYYY-MM') AS mes, g.costo
    FROM cargo g
    JOIN publicidad.anuncio a ON a.id = g.anuncio_id
    JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
    JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
)
SELECT 'LIMITE_DEL_MES' AS tope, p.cuenta_id, NULL::uuid AS campana_id, p.mes, cta.limite_gasto_mensual AS tope_acordado,
       SUM(p.costo) AS gastado, SUM(p.costo) - cta.limite_gasto_mensual AS exceso, p.moneda
  FROM por_campana p JOIN publicidad.cuenta_publicitaria cta ON cta.id = p.cuenta_id
 GROUP BY p.cuenta_id, p.mes, cta.limite_gasto_mensual, p.moneda
HAVING SUM(p.costo) > cta.limite_gasto_mensual
UNION ALL
SELECT 'PRESUPUESTO_DE_CAMPANA', p.cuenta_id, p.campana_id, NULL, p.presupuesto_total,
       SUM(p.costo), SUM(p.costo) - p.presupuesto_total, p.moneda
  FROM por_campana p
 GROUP BY p.cuenta_id, p.campana_id, p.presupuesto_total, p.moneda
HAVING SUM(p.costo) > p.presupuesto_total
 ORDER BY 1, 2, 4, 3;
COMMIT;
```

**Cómo leerla.** El límite es el que la cuenta tiene hoy: el sistema no guarda los anteriores. Un mismo gasto puede aparecer en
las dos partes, por pasar el límite del mes y el presupuesto: **los excesos no se suman**.

**Qué hacer.** Guardá el resultado fuera del repositorio y pasáselo a Contabilidad, que decide si se cobra o se acredita en el
mes siguiente. No edites cargos ni facturas.
