# Reporte — ERP comercial

> **AVANCE: 6 / 23 — 26,1 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e14-erp-comercial-20261225`
- Peldaño de evidencia alcanzado: `TESTED` en los controles de compra del servidor; `DISCOVERED` en el resto

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | [Inventario](./INVENTARIO.md) de lo propuesto, lo que existe y once problemas | búsquedas en [evidencia/lecturas.txt](./evidencia/lecturas.txt) | PASS |
| H1.S1.M2 | [Propuesta](./PROPUESTA.md) en siete entregas y siete preguntas con recomendación | `grep -c Recomiendo PROPUESTA.md` | PASS: 7 |
| H2.S1.M1 | ADR-096, en estado propuesta | `python3 scripts/verificar_boveda.py` | PASS, salida en [evidencia/boveda.txt](./evidencia/boveda.txt) |
| H2.S2.M1 | Un pago va en la moneda de su factura, y una factura en la de su orden (R-CTB-12) | `:servicios:erp:integrationTest` | PASS: [rojo](./evidencia/entrega1-rojo.txt) → [verde](./evidencia/entrega1-controles-verde.txt) |
| H2.S2.M2 | Las facturas de una orden no superan juntas lo aprobado, también si llegan a la vez (R-CTB-13) | mismo comando | PASS, misma evidencia; carrera repetida 10 veces |
| H2.S2.M4 | Quien crea una orden no la aprueba (R-CTB-14) | mismo comando | PASS, misma evidencia |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M2, resto de H2.S2, H2.S3 y H2.S4 (17 microtareas) | TODO | El asiento, el contrato con E15; los permisos nuevos, E13. El resto no espera a nadie |
| Entregas 2 a 7 | Sin descomponer: no cuentan en el total | Terminar la entrega 1 y las respuestas del usuario |

## Evidencia
PR: [#1013](https://github.com/PabloArauzCaballero/PasanakuBackend/pull/1013), con los tres controles de compra. Depende de #989.
Salida literal en [evidencia/lecturas.txt](./evidencia/lecturas.txt).
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Los problemas 1, 2 y 5 a 11 salen de leer el código, sin reproducir. El 3, el 4 y el 6 (órdenes) se reprodujeron y se corrigieron.
- No se generaron asientos todavía: faltan las cinco evidencias de la regla 91.6.
- Las ramas de E1, E7, E8 y E11 se leyeron en parte y siguen cambiando.

## Desvíos del plan
La reproducción mostró que, con el rol real de la base, pagar una factura fallaba siempre. T1 ya lo había arreglado en #989: se integró su rama en vez de repetirlo.
Se agregaron H2.S2.M9 a M13: salieron de la revisión de R6. Por eso el porcentaje bajó.

## Riesgos residuales
Las órdenes en borrador anteriores a este cambio no dicen quién las creó y no se pueden aprobar: hay que cargarlas de nuevo.

Hasta conectar los asientos, el balance y el cierre del mes no incluyen compras, pagos, cobros de clientes ni depreciación.

## Decisiones y ambigüedades
- «ERP completo» prevalece sobre «contable esencial»: lo respondió el usuario el 2026-08-14 y lo pide de nuevo hoy.
- Las siete preguntas de la propuesta son del usuario; cuentas e impuestos, de Contabilidad.
