> **AVANCE: 8 / 8 — 100 %.**

# Reporte — GU-F4: roles y cuentas de servicio contra el backend real

- Fecha: 2026-11-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/gu-f4-runtime-real`
- Peldaño de evidencia: `VERIFIED` para las dos pantallas contra identidad+Postgres reales (alta de rol, registro y rotación de cuenta, capturas). No `REGRESSION_VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.M1–M2 | Operador sintético y login real con TOTP (JWT RS256 real) | `yarn playwright test -c playwright.real.config.ts` | PASS, [e2e-real-resultado.txt](./evidencia/e2e-real-resultado.txt) |
| H3.M3 | Step-up abierto a `BACKOFFICE` con prueba negativa (rol `ANUNCIANTE` → 403) | `./gradlew :servicios:identidad:webTest --tests '*SesionesStepUpWebTest'` | 6 tests, 0 fallos |
| H3.M5 | Alta de rol con step-up real: `identidad.rol` tiene la fila (`es_sistema=f`) y la UI cuenta «Personalizados» | misma corrida | PASS |
| H3.M6 | Registrar y rotar cuenta de servicio; `identidad.cuenta_servicio` con filas `ACTIVA`; la credencial se muestra una vez | misma corrida | PASS |
| H3.M7 | 13 capturas reales en [evidencia/capturas](./evidencia/capturas) (390/834/1440 × claro/oscuro), miradas | — | roles y cuentas legibles en ambos temas |

## A medias
### H3.M4 — Contexto de sesión antes de consumir la evidencia
- Qué anda: con el rol real `svc_identidad`, el alta ya persiste (antes: HTTP 500, SQLSTATE 42501, política RLS de `evidencia_step_up_consumida`).
- Qué no anda: nada observado; falta correr en CI los dos tests nuevos de `EvidenciaStepUpConsumidaRepositorioTest` (sin Docker en este entorno).
- Qué falta: CI verde de integrationTest. Mismo patrón (`exigirStepUp` antes de `conContexto`) en `RecuperacionesDeAcceso.aprobar` (lote B, no tocado: fuera de alcance, **anotado**).
- Dónde quedó: `ReglasDeGobiernoDeRoles`, `CU135GobernarRoles`, `CU136GobernarCuentasDeServicio`; compila (bootRun).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.M8 | TODO | Correr revocar/editar/retirar y cuatro ojos (segundo operador) con el mismo recurso |

## Evidencia
Ver `evidencia/e2e-real-resultado.txt` (`1 passed`). BD descartable local, datos sintéticos (`SINT-F4-OP`, `SV-*`).

## No cubierto
- Gateway (el proxy de dev apunta directo a identidad:8081); Kafka (lector de revocaciones apagado con `aportaya.revocacion.lector.habilitado=false`, el outbox no se publicó); revocación de sesión.
- Revocar cuenta, editar/retirar rol, aprobación a cuatro ojos y rechazos 4xx de las pantallas.
- Ruido declarado en red: 401 al restaurar sesión, 422 `FACTOR_REQUERIDO` (primer paso del ingreso, es el contrato) y 404 del tablero a desembolsos/reclamos (servicios no levantados).
- Esquema/seeds: el operador, la cuenta y sus roles se insertaron por SQL en la base local descartable (datos de prueba, no catálogo).

## Desvíos del plan
Aparecieron dos defectos reales (M3, M4) que el simulado nunca habría mostrado; se corrigieron con el cambio mínimo.

## Riesgos residuales
`PermisoAlternativo("BACKOFFICE")` abre el step-up a todo operador: su propia sesión y su propio TOTP (confirmado por Pablo).

## Decisiones y ambigüedades
- **Confirmado por Pablo (2026-11-30):** aceptar `BACKOFFICE` en el step-up con `@PermisoAlternativo`; el segundo factor sigue obligatorio.
- Mismo patrón (`exigirStepUp` antes de `conContexto`) en `RecuperacionesDeAcceso.aprobar` (lote B): no se toca aquí; se abre trabajo aparte.
- CI de #555: el test `sinContextoLaPoliticaDeFilaRechaza` falló por TEST_BUG (la excepción real es `PSQLException`, no `DataAccessException`); corregido recorriendo la cadena de causas.

## Conciliación 2026-12-01 (orquestadora, sesión session_01979NUjuGtxGjtpR6w8PLXu)

Los IDs del PLAN.md pasaron de `H<n>.M<n>` a `H<n>.S1.M<n>` (y `H3.M8.<n>` a `H3.S8.M<n>`) para que `plan_status.py` los cuente (regla 20: tres capas). Mismo contenido, mismo orden.

H3.M4 → HECHO: #555 mergeado 2026-11-30 con CI de `b22002ee0` ([run 46488769800](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/46488769800)) «Los cinco corredores» success (incluye `EvidenciaStepUpConsumidaRepositorioTest`). H3.M8 → HECHO: ejecutado en `2026-12-01-gu-f5` (#559). El mismo patrón en `RecuperacionesDeAcceso.aprobar` quedó como brecha B-03, asignada a EJEC-2.
