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

Con el rol dueño de la base, dos personas, primero en TEST:

```bash
psql -v ON_ERROR_STOP=1 -1 \
  -c "SET cambio.codigo = 'IVA'" -c "SET cambio.alicuota = '0.13'" -c "SET cambio.tipo_calculo = 'INCLUIDO_EN_PRECIO'" \
  -c "SET cambio.por_tipo = 'si'" -c "SET cambio.base_legal = '<norma>'" -c "SET cambio.desde = '<AAAA-MM-DD>'" \
  -f docs/operacion/cambiar-un-impuesto.sql
```

Comprobar: `SELECT codigo, alicuota, tipo_calculo, segun_tipo_calculo, vigente_desde, vigente_hasta FROM catalogo.impuesto ORDER BY codigo, vigente_desde;`
