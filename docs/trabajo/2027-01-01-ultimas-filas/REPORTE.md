# Reporte — últimas filas

> **AVANCE: 4 / 4 — 100 %.** Las cuatro tienen su prueba corrida; el hito espera la CI del PR #1309 en verde sobre su último commit.

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Peldaño: TESTED (sin teléfono ni TEST)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La tarjeta dice qué ve el organizador | CI 53270604969, Frontend (lint, pruebas, builds) | success |
| H1.S1.M2 | Los códigos de revisión no viajan a quien postula | CI 53270604969, corredores 1–4 | success |
| H1.S1.M3 | El backoffice muestra «sin medir» | CI 53270604969, Frontend | success |
| H1.S1.M4 | tareas-sueltas H1.S1.M1 cerrada | `comun-pruebas:contractTest`, corridas 53266395280 y 53270604969 | success |

## A medias
### H1 — el hito
- Qué anda: las pruebas de las cuatro filas.
- Qué no anda: en la corrida 53270604969 falló `grupos:testBarrido` porque la prueba web llegó a 305 líneas.
- Qué falta exactamente: la CI verde con la prueba ya acortada (295 líneas, mismos casos).
- Dónde quedó: rama claude/f1-ultimas-filas-20270101.

## Pendiente
ninguno

## Evidencia
CI 53270604969 sobre `e155a24851`: todo success salvo «Formato, reglas propias» (`grupos:testBarrido`). Del QR del extracto (PR #1310): CI 53266395280 en verde sobre 0af37bbd9f.

## No cubierto
Teléfono real.

## Desvíos del plan
Después de un reinicio de la Mac se dejó de compilar y probar en local.

## Riesgos residuales
Con la admisión humana obligatoria encendida en el servidor, aceptar desde la app del organizador daría AP-CU68-15;
no se tocó.

## Decisiones y ambigüedades
El 0.50 de evidencia vieja se muestra «sin medir».
