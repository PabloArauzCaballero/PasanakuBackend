# Plan — La base no acepta un porcentaje imposible, y dice en qué unidad está

- Fecha: 2026-12-25 · Servicio: `tarifas`, esquema · Predecesor: #1124 · Origen: condición 147, revisión de R5 (PRODUCCIÓN)
- Resultado observable: cargar 30 donde va 0.0030 se rechaza en la base, y quien mira la columna lee la unidad.
- Kill-test: `INSERT` de un concepto con `valor_porcentual = 30` que entre.

## Hallazgos
- Hoy la base acepta 30 (3.000 %) y −1 en `concepto_tarifa` y en `regla_tarifa` (lo ejecutó R5).
- El comentario de esas columnas no dice que sea una fracción. El contrato no expone el campo.
- El control de los seeders saltea en silencio un valor ilegible («0,3», «30%»).

## Alcance
- IN: R-TAR-25 (`CHECK` entre 0 y 1), el comentario de las seis columnas de porcentaje y el control de los seeders.
- OUT: el tope fino por concepto y el valor del turno: van con la versión nueva del tarifario, cuando decida el usuario. El 0.3 sembrado entra en el rango y no se toca.
- Ambigüedades: ninguna.

## H1 — Un porcentaje imposible no entra
**CA:** Dado un porcentaje fuera de 0 a 1, cuando se guarda, entonces la base lo rechaza. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — Los cambios
**CA:** lo sembrado sigue entrando. **DoD:** los de abajo. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El `CHECK` | 30, 1.0001 y negativos no entran en las tres tablas; 0.0035 sí | `*CU30Rechazos*` | TODO |
| H1.S1.M2 | La unidad escrita | El comentario dice FRACCIÓN o PORCENTAJE con un ejemplo | `grep FRACCIÓN sql/60_semillas/24-metadata-comentarios.sql` | TODO |
| H1.S1.M3 | Valor ilegible en un seeder | Falla y lo nombra | `verificar_porcentajes.py --self-test` | TODO |
| H1.S1.M4 | Esquema y semillas sobre una base limpia, dos veces, y regresión | Aplican sin error; 0 fallas | `aplicar.sql`, `*tarifas*`, `testBarrido` | TODO |
