# Reporte — ERP comercial

> **AVANCE: 3 / 20 — 15,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e14-erp-comercial-20261225`
- Peldaño de evidencia alcanzado: `DISCOVERED` (se leyó; no se ejecutó ni se cambió código)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | [Inventario](./INVENTARIO.md) de lo propuesto, lo que existe y once problemas | búsquedas en [evidencia/lecturas.txt](./evidencia/lecturas.txt) | PASS |
| H1.S1.M2 | [Propuesta](./PROPUESTA.md) en siete entregas y siete preguntas con recomendación | `grep -c Recomiendo PROPUESTA.md` | PASS: 7 |
| H2.S1.M1 | ADR-096, en estado propuesta | `python3 scripts/verificar_boveda.py` | PASS, salida en [evidencia/boveda.txt](./evidencia/boveda.txt) |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M2 y H2.S2 a H2.S4 (17 microtareas) | TODO | Visto bueno de la orquestadora a la propuesta |
| Entregas 2 a 7 | Sin descomponer: no cuentan en el total | Mismo visto bueno y las respuestas del usuario |

## Evidencia
Salida literal en [evidencia/lecturas.txt](./evidencia/lecturas.txt).
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Los once problemas salen de leer el código. Ninguno se reprodujo; cada uno lleva su prueba en rojo antes del arreglo.
- Las ramas de E1, E7, E8 y E11 se leyeron en parte y siguen cambiando.

## Desvíos del plan
Se agregaron H2.S2.M9 y M10 (anular un pago, volver a cargar una factura anulada): faltaban y salieron al responder a la revisora.

## Riesgos residuales
Hasta conectar los asientos, el balance y el cierre del mes no incluyen compras, pagos, cobros de clientes ni depreciación.

## Decisiones y ambigüedades
- «ERP completo» prevalece sobre «contable esencial»: lo respondió el usuario el 2026-08-14 y lo pide de nuevo hoy.
- Las siete preguntas de la propuesta son del usuario; cuentas e impuestos, de Contabilidad.
