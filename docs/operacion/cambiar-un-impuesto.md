# Cambiar la alícuota o el método de un impuesto

Cambia lo que paga la gente. Antes de correrlo hacen falta la decisión del área tributaria (ver
`docs/trabajo/2026-12-27-cierre-contabilidad/PREGUNTA-IVA.md`) y, si el precio sube, el preaviso del tarifario (R-TAR-08).

Sembrar de nuevo no cambia nada: una fila que se pisa con la que rige se ignora. La corrección es `cambiar-un-impuesto.sql`,
que cierra la versión que rige el día anterior a la nueva e inserta la nueva. Ninguna semilla ni el despliegue la corren.

| Dato | Qué es |
|---|---|
| `cambio.codigo` | `IVA` o `IT` |
| `cambio.alicuota` | Fracción: `0.13` es 13 % |
| `cambio.tipo_calculo` | `INCLUIDO_EN_PRECIO` («por dentro») o `SOBRE_PRECIO` («por fuera») |
| `cambio.por_tipo` | `no`: la cuenta de siempre. `si`: manda `tipo_calculo`, y entonces para **todos** los impuestos del día |
| `cambio.base_legal` | La norma |
| `cambio.desde` | Primer día que rige, de mañana en adelante (día de Bolivia) |

Para **volver a IVA 1,21 e IT 0,31** (10,50 con todo incluido) va `cambio.por_tipo = 'no'`. Con `si` el IVA da 1,18, no 1,21.

El método no se cambia mientras haya cobros con impuesto, anteriores a la fecha nueva, todavía sin facturar: el guion los
lista y no toca nada (el libro diría un IVA y la factura otro, y la nota de crédito no cuadraría). Se facturan y se repite.
El error trae en `DETAIL` cada cobro y cómo se destraba: emitir la factura; si faltan los datos de facturación, que la persona
los cargue; si no se cobró, cobrarlo y facturarlo. Un cobro **incobrable** no tiene hoy ningún camino de salida: lo tiene que
resolver Contabilidad, y el control no se saltea. Correr el guion es también la forma de ver la lista: no cambia nada.
Lo cobrado entre que se corre y la fecha nueva hay que facturarlo antes de esa fecha.

Desde 2026-12-30 un precio con IVA siempre lo incluye. Los publicados de antes no se reescriben; para verlos:
`SELECT t.codigo, t.version, c.codigo FROM tarifas.concepto_tarifa c JOIN catalogo.tarifario t ON t.id = c.tarifario_id WHERE c.gravado_iva AND NOT c.precio_incluye_impuesto;`

Con el rol dueño de la base, dos personas, primero en TEST:

```bash
psql -v ON_ERROR_STOP=1 -1 \
  -c "SET cambio.codigo = 'IVA'" -c "SET cambio.alicuota = '0.13'" -c "SET cambio.tipo_calculo = 'INCLUIDO_EN_PRECIO'" \
  -c "SET cambio.por_tipo = 'si'" -c "SET cambio.base_legal = '<norma>'" -c "SET cambio.desde = '<AAAA-MM-DD>'" \
  -f docs/operacion/cambiar-un-impuesto.sql
```

Comprobar: `SELECT codigo, alicuota, tipo_calculo, segun_tipo_calculo, vigente_desde, vigente_hasta FROM catalogo.impuesto ORDER BY codigo, vigente_desde;`
