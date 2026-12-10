# Plan — dec6: filas abiertas de H1 y H2 del plan de correcciones

- Fecha: 2026-12-10 · Repo: monorepo · Rama: `claude/dec6-corr-h12-20261210` (desde `origin/pablo/tren-20261209` + 5 ramas dec5 fusionadas) · Predecesor: `2026-11-21-plan-correcciones`, `2026-12-09-dec2-correcciones-resto`, `2026-12-09-dec2-organizador`
- Resultado observable: cada fila abierta de H1/H2 queda cerrada con evidencia, o con lo que la bloquea de verdad (iPhone, firma de Pablo, parámetro sin fuente, acción destructiva sobre TEST/producción).
- Kill-test: `python3 scripts/verificar_criterios.py` y `python3 scripts/verificar_matriz_negativa.py` siguen en verde al final.

## Alcance
- IN: filas abiertas H1.S2.M2, H1.S2.M3, H2.S1.M3, M5, M6, M8, M9 de `plan-correcciones`; H1.S1.M4 de `dec2-correcciones-resto`; H2.S1.M2 y H4.S1.M2 de `dec2-organizador`.
- OUT: H3 (otras sesiones dec6), `DROP`/`CONTRAER` aplicados en TEST o producción (acción destructiva, la aplica Pablo con backup restaurado, 97.3.6).
- Entorno: Docker y Gradle locales; sin Flutter.

## Decisiones tomadas (supuestos «a confirmar con Pablo»)
| # | Pregunta | Supuesto elegido | Fuente |
|---|---|---|---|
| S1 | CU-93 (sancionar al organizador) | Se retira junto con CU-90/91/92: no hay organizador profesional que sancionar (D25); la sanción a un administrador de grupo entra por el expediente de incumplimiento ya existente | recomendación ADR-072 |
| S2 | Clave del anunciante en `publicidad` | El anunciante tipo `ORGANIZADOR` pasa a identificarse por el usuario creador del grupo con KYC aprobado | D25 |
| S3 | Cuenta lógica `RESERVA_RESPALDO` (9.x) | Se renombra a cuenta propia del fondo de garantía; el recargo por mora, la devolución del fondo y la entrega la usan con el nombre nuevo | recomendación de la fila H2.S1.M3 |

## H1 — Cierre de lo mecánico del organizador
**CA:** Dado el servicio `organizador` 2.0.0, cuando se busca CU-90/91/92 o `ORGANIZADOR_SERVICIO_*`, entonces no queda ninguna referencia viva fuera de la historia.
**DoD:** `verificar_criterios.py` sin divergencias; generadores sin diff.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Retirar `ORGANIZADOR_SERVICIO_*` del generador de compose | sin consumidor en el repo | `python3 scripts/generar_compose.py` + `grep` | TODO |
| H1.S1.M2 | Retirar CU-90/91/92 (y CU-93 por S1) de `docs/CasosDeUso` | `verificar_criterios.py` verde | `python3 scripts/verificar_criterios.py` | TODO |

## H2 — Matriz negativa (BOLA)
**CA:** Cada hueco cerrado tiene un test que pide el recurso ajeno y afirma 401/403/404; el tope baja.
**DoD:** `python3 scripts/verificar_matriz_negativa.py` y `--bajar-tope`.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Cerrar huecos de `conversaciones`, `transparencia`, `tarifas`, `grupos`, `organizador` y `auditoria` | tope baja | webTest del servicio en verde | TODO |

## H3 — Lecturas de dueño (H1.S2.M2)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Evaluar y cerrar `diasMora`/`montoInvolucrado` de `garantia` leídos de `aportes` con doble en tres niveles | el cliente ya no los manda | tests de `garantia` | TODO |

## H4 — Cuenta 9.x (H2.S1.M3/M8/M9)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Evaluar el renombre S3 | decisión de alcance registrada | grep | TODO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Choque con las demás sesiones dec6 (H3) en `RESERVA_RESPALDO` | conflicto de merge | alcance mínimo, merge de `origin/dev` al final |
