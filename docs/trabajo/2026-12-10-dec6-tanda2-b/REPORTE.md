> **AVANCE: 9 / 11 — 81,8 %.** (`plan_status.py` de este plan; L4L6 pasó de 22/30 a 28/30 y impl4 a 12/13 por las filas que cierra)

# Reporte — dec6 tanda2-B: filas abiertas de L4L6, cierre-tanda2 e impl4-tanda2

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-tanda2-b-20261210` (desde `origin/pablo/tren-20261209` + merge de `claude/dec5-*` y de `origin/dev`)
- Peldaño de evidencia: TESTED (integración con Postgres 16 real, webTest, unit, vitest, flutter test). VERIFIED no se alcanzó: sin Playwright ni prueba visual.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Entorno: Docker, Postgres 16 en 5433, Gradle | `./gradlew :servicios:cumplimiento:test --tests '*CU02Test'` | PASS ([evidencia](evidencia/H1S1M1-entorno.txt)) |
| H1.S1.M2 | Diligencia PEP con cuatro ojos reales: aprobador del token, `PENDIENTE_2DA`, segunda persona distinta, `ck_ddd_cuatro_ojos`/`ck_ddd_pendiente_2da`, contrato 2.0.0 | `integrationTest *CU02* *CU03*`, `webTest`, `test` | PASS ([evidencia](evidencia/H1S1M2-pep-cuatro-ojos.txt)) |
| H1.S1.M3 | CU-47 sin `comiteConQuorum`/`hayNoObjecion` de entrada | `integrationTest *CU47*` | PASS ([evidencia](evidencia/H1S1M3-controles-regulatorios.txt)) |
| H1.S1.M4 | Organizador profesional ya fuera de identidad y backoffice de cumplimiento | grep + `webTest UsuariosAutorizacionNegativaWebTest` | PASS ([evidencia](evidencia/H1S1M4-organizador.txt)) |
| H2.S1.M1–M3 | Retiro sin doble aprobación humana (nucleo-financiero 2.0.0, CONTRAER_F2L4M01, backoffice, simulado y catálogos regenerados) | nucleo-financiero test 144/0, webTest 156/0, integrationTest 259/0, identidad 89/0, backoffice 1653 unit + 106 a11y, `aplicar.sql` x2 | PASS ([evidencia](evidencia/H2-retiro-sin-doble-aprobacion.md)) |
| H3.S1.M3 | DoD de Flutter de L4L6 H2.S1.M4 | `dart analyze` sin problemas; `flutter test` unidad+widget; simulado 534 | PASS ([evidencia](evidencia/H3S1M3-flutter.txt)) |
| H4.S1.M1 | Merge con `origin/dev`, gates, PR | ver [gates](evidencia/H4-gates.txt) | PASS |

## A medias
### H3.S1.M1 — resto del anexo L4 (M04, M08–M11, M13–M17, M19–M24)
- Qué anda: nada nuevo; triage con ruta de cada ficha en [H3-L4-resto.md](evidencia/H3-L4-resto.md).
- Qué no anda: sin corregir M04, M09, M11, M13–M17, M19–M23 (M08 parcial: `lectura_por_titular` existe).
- Qué falta exactamente: una microtarea por ficha con su prueba; M15/M16/M17/M19 cruzan servicios (pacto). M24: `consentimiento` y `envio_regulatorio` se actualizan por diseño; solo `aceptacion_contrato` e `intento_validacion_token` pueden ser append-only y fixtures de cumplimiento hacen DELETE sobre `aceptacion_contrato`.
- Dónde quedó: sin cambios de código; compila.
### H3.S1.M2 — anexo L6 M05–M11
- Qué anda: M07 HECHO; M06, M08, M11 con código y pruebas del cliente; M10 ya estaba. Detalle en [H3-L6-resto.md](evidencia/H3-L6-resto.md).
- Qué no anda: M05 (release con el define), M09 (exportaciones: falta endpoint y bitácora en Java).
- Qué falta exactamente: lado servidor de M05, M06 (`gastable`), M09, M10; Playwright de backoffice.
- Dónde quedó: rama de este PR, compila; backoffice 228 archivos verdes y 1 fallo de entorno (`entrada-estricta.spec.ts`, falta `packages/simulado/generado`).

## Pendiente
Ninguna fila sin tocar. Solo quedan abiertas filas A MEDIAS con las cuatro respuestas.

## Evidencia
Índice en `evidencia/` (H1S1M1, H1S1M2, H1S1M3, H1S1M4, H2-retiro, H3-L4, H3-L6, H3S1M3, H4-gates).

## No cubierto
- Playwright de backoffice (editados, no corridos) y capturas en 3 viewports/2 temas de menú Operación y tablero.
- La rama de aborto del CONTRACT de retiros (el CHECK impide crear la orden EN_REVISION); contar antes de promover.
- Goldens Flutter, integrationTest de la app, iPhone.
- Matriz negativa de la segunda revisión: 404 por recurso ajeno y 401/403 por rol; no hay BOLA entre analistas.

## Desvíos del plan
- H3.S1.M1/M2 no se cerraron fila por fila: se hizo triage con código (el alcance supera una sesión).
- Se delegó L6 y el retiro a subagentes (disjuntos en archivos), con un solo Gradle a la vez.

## Riesgos residuales y deuda
- El retiro ya no pasa por una persona: la orden nace AUTORIZADA pero «instruir-pago» sigue sin cablear en producción (F3.S5.M2).
- `identidad.yaml` aún declara los actos de step-up `APROBAR_RETIRO`/`RECHAZAR_RETIRO`; `orden_retiro.aprobada_por` sin uso; las bases ya sembradas conservan la fila RETIRO_APROBAR (huérfana).
- Política de token `FIRMA_CONTRATO` sigue sembrada (la usan fixtures de `organizador` y `grupos`).
- Una persona con permiso de analista podría elevar su propia diligencia (no hay regla actor ≠ sujeto): ver ambigüedad A4.
- Archivos de matriz negativa fusionados con `ours` en el merge de dec5; se regeneraron y el gate pasa.
- La fila `H1.S1.M4` del plan `2026-12-10-dec5-atlas` (rendimiento en gama media, necesita Android/KVM) sigue BLOQUEADO y hace saltar el candado de la regla 65: no es de este trabajo.

## Decisiones y ambigüedades (supuestos «a confirmar con Pablo»)
- A1: PEP en dos operaciones, estado `PENDIENTE_2DA` (≤15 caracteres: la columna es VARCHAR(15)), cumplimiento 2.0.0 sin convivencia (ningún cliente real enviaba los campos).
- A2: quórum de CU-47 derivado del acta guardada; la no objeción falla cerrado hasta definir quién la registra (Pablo / Cumplimiento).
- A3 (F2.L4.M01, **confirmado por Pablo 2026-12-10**): retiro sin doble aprobación, según ADR-055, P-09 y D5; controles que quedan: cuenta verificada, enfriamiento, límites por ventana, step-up, bloqueos.
- A4: no se agregó regla «el analista no eleva su propia diligencia»; confirmar con Cumplimiento.
- L6: `script-src 'unsafe-inline'` en la CSP del SSR por el script de `withEventReplay()`; CSP de `nginx.conf` igualada a la desplegada.
