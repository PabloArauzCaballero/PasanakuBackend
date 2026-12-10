# Plan — Correcciones H3.S6, H3.S7 y H3.S8 (rama dec6-corr-h3d)

- Fecha: 2026-12-10 · Repos afectados: monorepo · Predecesor: `2026-11-21-plan-correcciones`, `2026-12-10-dec5-correcciones-impares`
- Resultado observable: cada fila abierta de H3.S6, H3.S7 y H3.S8 del plan de origen queda `HECHO` con salida literal, o con su estado real (`A MEDIAS` con las cuatro respuestas) y la parte ajena simulada en tres niveles (regla 65).
- Kill-test: `grep -c "| TODO |"` de las filas H3.S6/S7/S8 del plan de origen no baja y las pruebas dirigidas no existen.

## Alcance
- IN: filas abiertas de H3.S6.M1-M2, H3.S7.M1-M4, H3.S8.M1-M5 del plan de origen.
- OUT: H3.S8.M7 (externa: firma de Cumplimiento), H3.S8.M6 (ya HECHO), despliegues, push a dev/test/main, `DROP`/`CONTRAER_*`.
- Ambigüedades registradas (supuesto tomado, **a confirmar con Pablo**):
  - A1. «FIRME» de un expediente = plazo de descargo vencido sin descargo presentado, o descargo rechazado sin apelación abierta, o apelación rechazada. Mientras no se cumpla, `CU-27` rechaza restringir. Recomendado por la regla 91.4 y la nota de `sql/60_semillas/24-metadata-comentarios.sql`.
  - A2. La apelación de un descargo rechazado la resuelve una persona distinta de quien resolvió el descargo (cuatro ojos, F1.S2.M1) y distinta del imputado.
  - A3. Los textos de S8.M1 se aplican como propuesta de Claude, marcados «pendiente de aprobación de Pablo».

## H1 — Debido proceso (S6)
**CA:** Dado un incumplimiento, cuando no está FIRME, entonces no hay sanción; la apelación la resuelve otra persona.
**DoD:** pruebas dirigidas de `garantia` en verde (salida pegada).
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | H3.S6.M1 · «FIRME» como concepto de dominio y compuerta en CU-27, prueba con reloj controlado | Sin sanción antes de FIRME; con el plazo vencido sí | `integrationTest --tests '*CU27Firme*'` | TODO |
| H1.M2 | H3.S6.M2 · Apelación del descargo resuelta por otra persona; reclamo abierto suspende efectos | Quien resolvió no puede resolver la apelación (negativa) | `integrationTest --tests '*Apelacion*'` + webTest | TODO |

## H2 — Calificación y gamificación (S7)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | H3.S7.M1 · reclamo de error de calificación | El reclamo existe y queda auditado | prueba dirigida | TODO |
| H2.M2 | H3.S7.M2 · nivel → porcentaje del fondo | Subir de nivel cambia el porcentaje del ciclo siguiente | prueba dirigida | TODO |
| H2.M3 | H3.S7.M3 · rachas y «Grupo perfecto» idempotente | Una vez por ciclo | prueba dirigida | TODO |
| H2.M4 | H3.S7.M4 · pantallas Flutter con cuatro estados | Capturas 3 viewports, 2 temas | `flutter test` goldens | TODO |

## H3 — Textos y parámetros (S8)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.M1 | H3.S8.M1 · textos sin frases prohibidas | `grep` sin resultados | grep | TODO |
| H3.M2 | H3.S8.M2 · garantía/entregas leen del registro | Parámetro sin cargar falla con error explícito | prueba dirigida | TODO |
| H3.M3 | H3.S8.M3 · comisión como línea aparte del QR | Línea y asiento aparte | asientos pegados | TODO |
| H3.M4 | H3.S8.M4 · congelado de punta a punta | Grupo en curso no cambia | prueba de integración | TODO |
| H3.M5 | H3.S8.M5 · vista «qué grupos afecta» | Capturas + E2E | visual | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Pantallas web y Flutter exigen navegador y emulador | Capturas pueden quedar `A MEDIAS` | Declararlo con las cuatro respuestas |
