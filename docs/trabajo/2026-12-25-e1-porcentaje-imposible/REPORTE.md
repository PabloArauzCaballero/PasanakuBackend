> **AVANCE: 4 / 4 — 100 %.**

# Reporte — La base no acepta un porcentaje imposible, y dice en qué unidad está

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h35` (encima de #1124)
- Peldaño: `TESTED` contra PostgreSQL con el esquema y las semillas reales. No se aplicó en ningún ambiente.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 30, 1.0001 y negativos no entran en conceptos, reglas ni impuestos; 0.0035 sí | `*CU30Rechazos*` | PASS |
| H1.S1.M2 | Las siete columnas de porcentaje dicen su unidad, con un ejemplo | `grep FRACCIÓN sql/60_semillas/24-metadata-comentarios.sql` | PASS |
| H1.S1.M3 | Un valor ilegible en un seeder falla y se nombra | `verificar_porcentajes.py --self-test` | PASS |
| H1.S1.M4 | Esquema y semillas dos veces, sobre base nueva y ya sembrada; regresión | [base.txt](./evidencia/base.txt), [pruebas.txt](./evidencia/pruebas.txt) | PASS |

## A medias
ninguna

## Pendiente
- El valor del turno y su tope: decisión del usuario.
- Al cargar esa versión, cada «hasta» tiene que ser igual al «desde» siguiente. Hoy la semilla de la entrega dice «hasta 3.000,00» y «desde 3.000,01», y el «hasta» es excluyente: justo en 3.000,00 y 10.000,00 no aplica ningún tramo y se usaría el valor general (lo ejecutó R5 en #1131). Nadie cobra esa tarifa hoy.

## Evidencia
Las dos de arriba. Sin cambio visual.

## No cubierto
- TEST y producción: si un ambiente ya tuviera un valor fuera de rango, el `CHECK` no se crea y el despliegue frena. Consulta previa en Riesgos.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- Antes de aplicar: `SELECT 'concepto', id FROM tarifas.concepto_tarifa WHERE valor_porcentual NOT BETWEEN 0 AND 1 UNION ALL SELECT 'regla', id FROM tarifas.regla_tarifa WHERE valor_porcentual NOT BETWEEN 0 AND 1 UNION ALL SELECT 'impuesto', id FROM catalogo.impuesto WHERE alicuota NOT BETWEEN 0 AND 1` tiene que dar cero filas.
- 0.3 donde va 0.003 sigue entrando en la base: es un porcentaje posible. Lo frena el tope por concepto del control de seeders, no el `CHECK`.

## Decisiones y ambigüedades
ninguna
