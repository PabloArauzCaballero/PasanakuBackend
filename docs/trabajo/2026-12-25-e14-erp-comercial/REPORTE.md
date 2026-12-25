# Reporte — ERP comercial

> **AVANCE: 8 / 24 — 33,3 %.**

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
| H2.S1.M2 | Pacto del hecho contable y del aviso del libro, en los tres niveles | `:servicios:erp:test` y `integrationTest` | PASS: [asiento-contra-doble.txt](./evidencia/asiento-contra-doble.txt) |
| H2.S2.M8 | La factura aprobada y el pago informan un solo hecho, y el aviso repetido deja un solo enlace | mismo comando | PASS **contra un doble del libro**, misma evidencia |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Resto de H2.S2, H2.S3 y H2.S4 (16 microtareas) | TODO | H2.S2: que R6 cierre las condiciones del ADR-096. H2.S3: el menú, de E5, y que entre el PR del libro de E11. H2.S4: el motor de E15 |
| Entregas 2 a 7 | Sin descomponer: no cuentan en el total | Terminar la entrega 1 y las respuestas del usuario |

## Evidencia
PR: [#1013](https://github.com/PabloArauzCaballero/PasanakuBackend/pull/1013), con los tres controles de compra. Depende de #989.
Salida literal en [evidencia/lecturas.txt](./evidencia/lecturas.txt).
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Los problemas 1, 2 y 5 a 11 salen de leer el código, sin reproducir. El 3, el 4 y el 6 (órdenes) se reprodujeron y se corrigieron.
- El asiento se probó contra un doble: sin el motor de E15, sin Kafka real y sin el campo `hecho` que E15 suma a su aviso.
- No se generaron asientos todavía: faltan las cinco evidencias de la regla 91.6.
- Las ramas de E1, E7, E8 y E11 se leyeron en parte y siguen cambiando.

## Desvíos del plan
La reproducción mostró que, con el rol real de la base, pagar una factura fallaba siempre. T1 ya lo había arreglado en #989: se integró su rama en vez de repetirlo.
Se agregaron H2.S2.M9 a M14: salieron de las revisiones de R6 y R1.

## Riesgos residuales
Las órdenes en borrador anteriores a este cambio no dicen quién las creó y no se pueden aprobar: hay que cargarlas de nuevo.

Hasta conectar los asientos, el balance y el cierre del mes no incluyen compras, pagos, cobros de clientes ni depreciación.

## Decisiones y ambigüedades
- «ERP completo» prevalece sobre «contable esencial»: lo respondió el usuario el 2026-08-14 y lo pide de nuevo hoy.
- Las siete preguntas de la propuesta son del usuario; cuentas e impuestos, de Contabilidad.
