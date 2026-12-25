> **AVANCE: 3 / 18 — 16,7 %.**

# Reporte — Cribado de personas contra listas (condición 125, E18)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-cribado-personas-20261225`
- Peldaño de evidencia: H1 en REGRESSION_VERIFIED en local. El resto, sin empezar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El documento se compara por número, extensión y complemento, con una sola función | `:plataforma:comun-dominio:test --tests '*DocumentoNormalizado*'` | PASS, `evidencia/H1.S1.txt` |
| H1.S1.M2 | Cada coincidencia dice si es fuerte o a revisar | `:servicios:cumplimiento:test --tests '*CotejoDeCribados*'` | PASS, el mismo |
| H1.S1.M3 | El beneficiario final declarado se criba solo, y otra vez con cada versión de lista | `:servicios:cumplimiento:integrationTest --tests '*cribados*'` | PASS, el mismo |

Además, sobre el trabajo anterior: una prueba de que una operación confirmada tarde hace registrar la posterior ya medida.

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1, M5, M6 | TODO | La base que dé F1 después de #1080 y #1097 |
| El resto de H2, H3, H4 | TODO | Nada: es lo siguiente, contra dobles declarados |
| Fuente de las listas | DECISION_REQUIRED | Cumplimiento, por la orquestadora |

## Evidencia
- `evidencia/H1.S1.txt`
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El cribado de la persona titular, el freno, la resolución por dos personas y las pantallas.
- Las listas son un doble declarado, con datos sintéticos.

## Desvíos del plan
- La comparación del documento se hace en `kyc` y no en cumplimiento (D6): se sumaron tres microtareas.
- La normalización se mudó a `plataforma:comun-dominio`, porque la usan dos servicios.

## Riesgos residuales
- El umbral de parecido de nombres (0,9) es una propuesta: lo fija Cumplimiento.

## Decisiones y ambigüedades
- Si falta la extensión de un lado, la coincidencia queda a revisar. A confirmar con Cumplimiento.
- Las decisiones provisorias D1 a D3 las lleva la orquestadora a Cumplimiento.
