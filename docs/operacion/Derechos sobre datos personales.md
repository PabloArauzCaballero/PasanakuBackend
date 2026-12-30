# Derechos sobre datos personales (CU-07)

Interruptor: `BORRADO_DE_DATOS_HABILITADO` (servicio `auditoria`). Por defecto `false`.

Con el apagado, un pedido de borrar se carga, se propone, se contesta y se rechaza, pero **no se aprueba** (`AP-CU07-08`).
**No se enciende hasta que cada servicio ejecute el borrado** (condición 248, con su diseño en
`docs/trabajo/2026-12-25-e18-derechos-de-datos/DISENO-ejecucion-del-borrado.md`).

La parte de `identidad` (apagada y sin quien la llame) y el destino de cada tabla de `identidad` y `kyc`:
[borrado de datos de identidad y kyc](borrado-de-datos-identidad-y-kyc.md).

## Antes de `sql/aplicar.sql`

El índice `uq_soldatos_abierta` no se crea si ya hay dos pedidos abiertos del mismo derecho para una persona. Contarlos:

```sql
SELECT count(*) AS duplicados
  FROM (SELECT 1 FROM auditoria.solicitud_datos_personales
         WHERE estado IN ('RECIBIDA', 'EN_PROCESO')
         GROUP BY usuario_id, tipo HAVING count(*) > 1) d;
```

Tiene que dar `0`. Si da otra cosa, no se aplica el esquema: Cumplimiento cierra los repetidos.

## Orden

1. La consulta de arriba. 2. `sql/aplicar.sql` y la siembra de roles. 3. `auditoria`. 4. Backoffice. 5. App.
