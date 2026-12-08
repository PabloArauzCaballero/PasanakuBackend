# Plan — Cierre del traspaso y MVP del ciclo central (móvil + portal admin), orquestado por sesiones

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend (monorepo canónico; PasanakuFrontend es espejo) · Predecesor: traspaso `docs/trabajo/2026-11-24-gobierno-de-usuarios/TRASPASO.md` (sesión del 01-12)
- Resultado observable: una persona recorre en la app móvil y en el portal admin el ciclo central (alta → grupo → unirse → sorteo → aporte por QR simulado → acreditación en el mayor → entrega), con capturas por paso; y cada brecha del traspaso queda HECHO, o PABLO con su contrato simulado.
- Kill-test: falta un paso del ciclo sin captura o sin salida de backend real; o queda una brecha EJEC del `INVENTARIO.md` sin estado final.
- Modo: la orquestadora (esta sesión) cataloga, lanza sesiones ejecutoras (≤8 a la vez desde el 2026-12-01 a pedido del usuario, ver CLAUDE.md; archivos disjuntos), luego una sesión revisora ultra estricta por cada ejecutora, y consolida. Avance visible en la página «Pasanaku MVP — avance».

## Alcance
- IN: catálogo C1–C6 de `INVENTARIO.md`; ciclo central en `apps/movil` y `apps/backoffice` con backend real local.
- OUT: C7 (solo Pablo): acceso a TEST/VPS, credenciales, hardware, Dependabot, merges y promociones. Merge a `dev`/`test` solo con confirmación explícita.
- Ambigüedades: «MVP listo» = el ciclo central demostrable de punta a punta contra el doble de pasarela (no hay proveedor real, P-15). Confirmar con Pablo/Justin.

## H1 — Brechas del traspaso cerradas
**CA:** Dado el inventario, cuando terminan ejecutoras y revisoras, entonces cada brecha EJEC está HECHO con evidencia, o A MEDIAS con las cuatro respuestas.
**DoD:** veredicto PASS de la sesión revisora por rama + `plan_status.py` de cada trabajo hijo.
**Estado:** A MEDIAS (detenido por el usuario el 2026-12-02)

### H1.S1 — Backend (EJEC-1 dinero, EJEC-2 seguridad)
| ID | Paso | Superficie | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|---|---|
| H1.S1.M1 | Dinero | Backend | B-01 reembolso negativo → error de contrato | API responde 4xx de contrato | revisora PASS sobre `claude/mvp-ejec1-dinero-idempotencia` | HECHO |
| H1.S1.M2 | Dinero | Backend | B-02 `clave_idempotencia` en tablas de dinero | segundo intento no duplica | revisora PASS (prueba doble ejecución pegada) | HECHO |
| H1.S1.M8 | Dinero | Backend | B-09 / R1-01 serializar la devolución de comisión (CU-33) | suma devuelta ≤ cobrado con 8+ hilos | revisora PASS (2.ª vuelta REV-1) | HECHO |
| H1.S1.M9 | Dinero | Backend | B-23 devolución de comisión sin nota de crédito con rol de riesgos | nunca devolución sin nota | revisora PASS (3.ª vuelta REV-1) | HECHO |
| H1.S1.M3 | Seguridad | Backend | B-03 step-up antes de contexto en recuperación | aprobar persiste con `svc_identidad` | revisora PASS sobre `claude/mvp-ejec2-seguridad-rls` | HECHO |
| H1.S1.M4 | Seguridad | Backend | B-04 barrido RLS con rol real | lista de caminos con resultado | revisora PASS | HECHO |
| H1.S1.M5 | Seguridad | Backend | B-05 endpoint de roles deprecado | retirado o registrado | revisora PASS | HECHO |
| H1.S1.M6 | Seguridad | Backend | B-06 consumidor de aviso de acceso | evento procesado una vez | revisora PASS | HECHO |
| H1.S1.M7 | Seguridad | Backend | B-07 flujo AP-CU08-12 en CU-08 | `verificar_boveda.py` TODO OK | revisora PASS | HECHO |
### H1.S2 — Conciliación documental (orquestadora)
| ID | Paso | Superficie | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|---|---|
| H1.S2.M1 | Documentos | Docs | D-01 reportes «esperando CI» ya mergeados | estado real con PR y run | `plan_status.py --json` sin esos ítems | HECHO |
| H1.S2.M2 | Documentos | Docs | D-02 planes malformados | 0 malformados de 2026-11-2x | `plan_status.py --json` | HECHO |
| H1.S2.M3 | Documentos | Docs | D-03/D-04 PENDIENTES.md y TRASPASO en esta rama | archivos al día | `git diff` | HECHO |
## H2 — Ciclo central demostrable en móvil y portal admin
**CA:** Dado el stack local con semillas, cuando una persona recorre el ciclo en la app y el portal, entonces cada paso persiste en la base y se ve en capturas (3 anchos, claro/oscuro).
**DoD:** revisora PASS de EJEC-3 (móvil) y EJEC-4 (portal) + capturas miradas.
**Estado:** A MEDIAS — todas las filas H2.S1.* están HECHO (conciliación 2026-12-07); el hito sigue abierto hasta su regresión y gates (H3.S3.M6 y H3.S3.M9 lo llevan otras sesiones)

### H2.S1 — Pasos del ciclo (se detallan con el mapa del ciclo)
| ID | Paso | Superficie | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|---|---|
| H2.S1.M1 | 1 Alta y KYC | Móvil | alta y KYC del participante contra backend real | cuenta creada, KYC en revisión | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M2 | 1 Alta y KYC | Portal admin | aprobación de KYC en el portal | participante aprobado | revisora PASS EJEC-4 | HECHO |
| H2.S1.M3 | 2 Grupo | Móvil | crear o encontrar el grupo | grupo visible | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M4 | 2 Grupo | Portal admin | gestión del grupo en el portal | grupo visible y gestionable | revisora PASS EJEC-4 | HECHO |
| H2.S1.M5 | 3 Unirse | Móvil | unirse y ocupar cupo | cupo ocupado | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M6 | 4 Orden por calificación | Móvil | ver el orden de turnos (ya no por sorteo) | turnos visibles | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M7 | 5 Aporte QR | Móvil | pagar la cuota con QR simulado | aporte acreditado | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M8 | 5 Aporte QR | Portal admin | conciliación/estado del aporte en el portal | aporte visible y cuadrado | revisora PASS EJEC-4 | HECHO |
| H2.S1.M9 | 6 Entrega | Móvil | M-01 «Cobrar mi turno»: cuenta destino + entrega línea por línea (no existía) | entrega visible con líneas | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M10 | 6 Entrega | Portal admin | M-02 autorizar → ejecutar → desembolso (no existía) | entrega ejecutada y desembolso emitido | revisora PASS EJEC-4 | HECHO (2026-12-07, conciliación): EJEC-10 133/133 tras cerrar H4.S1.M2/H15.S4.M2/H17.S3.M2 con salida literal, REV-10 10.ª pasada PASS, integrada en `dev` (`1dcb1cca3` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M11 | Calidad | Móvil | F-01 matriz de capturas grupos/detalle | 3 anchos × 2 temas × 3 estados | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M13 | 4 Orden por calificación | Móvil | M-04 «esperando la primera cuota» y sorteo bloqueado | pantalla presente y probada | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M14 | Calidad | Backend | M-03 recorrido punta a punta del ciclo completo por API | script pasa contra stack local | revisora PASS EJEC-5 | HECHO |
| H2.S1.M15 | Calidad | Backend | B-04b RLS con rol real en grupos, organizador, cumplimiento, transparencia | caminos del ciclo OK con `svc_*` | revisora PASS EJEC-6 | HECHO |
| H2.S1.M16 | Calidad | Móvil | Revisión UX anticipada de la app (REV-UX-1) y hallazgos aplicados | hallazgos Bloqueante/Alta resueltos o registrados | informe + revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M17 | Calidad | Portal admin | Revisión UX anticipada del portal (REV-UX-2) y hallazgos aplicados | hallazgos Bloqueante/Alta resueltos o registrados | informe + revisora PASS EJEC-4 | HECHO (2026-12-07, conciliación): EJEC-4 45/46 sin filas abiertas (1 DESCARTADO), REV-4 pasada final «APROBADO CON OBSERVACIONES» (observaciones UX-P-03..10 registradas con ID en su REPORTE), integrada en `dev` — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M24 | 5 Aporte QR | Backend | B-15 apertura de los periodos 2..N (el periodo 1 ya paga en real) | aportes reales en periodo 1 y 2 en el recorrido | revisora PASS EJEC-8 · integrado en nice-mayer `278ce7db8` (integración 20, `evidencia/integracion-20-*.txt`) | HECHO |
| H2.S1.M23 | 6 Entrega | Backend | B-12 + B-20 entregas: separación autorizar/emitir, saldo retenido del servidor, step-up en el servidor, GET de entregas y retiros | defectos corregidos con test de rol real | revisora PASS EJEC-10 | HECHO (2026-12-07, conciliación): EJEC-10 133/133 tras cerrar H4.S1.M2/H15.S4.M2/H17.S3.M2 con salida literal, REV-10 10.ª pasada PASS, integrada en `dev` (`1dcb1cca3` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M22 | Dinero | Backend | B-10 los 15 importes sin moneda en otros servicios (EJEC-7b: cumplimiento, garantía, organizador, tarifas; aportes y grupos después) | ningún importe sin moneda en contratos | revisora PASS | HECHO (2026-12-07, conciliación): EJEC-7b 49/49 y EJEC-7 36/37 (1 DESCARTADO), integradas en `dev` (nice-mayer `fc627d869` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M21 | Seguridad | Backend | B-08 GRANT de DELETE faltante en tablas no append-only (generador de DDL) | CU-135/CU-71/CU-03 pasan con rol real | revisora PASS EJEC-9 | HECHO |
| H2.S1.M18 | 5 Aporte QR | Backend | UX-P-02 importe con moneda en contratos de nucleo-financiero + barrido | ningún importe sin moneda en nucleo-financiero | revisora PASS EJEC-7 | HECHO |
| H2.S1.M19 | 4 Orden por calificación | Backend | R-01 asignar orden por puntaje interno al iniciar (reemplaza sorteo CU-60) | orden congelado, mejor primero, empate por ingreso, sin historial al final | revisora PASS EJEC-9 | HECHO |
| H2.S1.M20 | 4 Orden por calificación | Móvil | R-02 retirar sorteo de la app y mostrar el criterio del orden | sin «sorteo» en la app | revisora PASS EJEC-3 | HECHO (2026-12-07, conciliación): EJEC-3 123/126 sin filas abiertas (3 DESCARTADO con motivo), REV-3 vuelta 3 PASS, integrada en `dev` (`d2ef5bfd4` ancestro de `origin/dev`) — [evidencia](../2026-12-07-conciliacion-planes/evidencia/mvp-h2s1-veredictos.txt) |
| H2.S1.M12 | Calidad | Portal admin | A-01 invitación: errores por campo, QR TOTP, carga | capturas miradas | revisora PASS EJEC-4 | HECHO |
## H3 — Tanda 1 lista para PR a dev y test
**CA:** igual que H3.S1. **DoD:** igual que H3.S1. **Estado:** HECHO (gates reproducibles en Linux; ver «No cubierto» del REPORTE)

### H3.S1 — CIERRE-T1: CI completa en verde en nice-mayer para los PR de tanda 1 (2026-12-03)
**CA:** Dado `claude/nice-mayer-29szbv`, cuando corren todos los pasos de `ci.yml` y `boveda-y-esquema.yml` reproducibles en Linux, entonces ninguno falla y la rama queda lista para los PR a `dev` y `test`.
**DoD:** salidas en `evidencia/cierre-t1-*.txt`, exit 0 en cada paso; push sin force.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Merge `origin/claude/mvp-pre-pr` (spotless + partición) | una sola partición de CU14, mismos @Test | `grep -c @Test CU14ContraAsiento*Test.java` = 11 = original; `spotlessCheck testBarrido` exit 0 | HECHO (`evidencia/cierre-t1-gradle-codigo.txt`) |
| H3.S1.M2 | Fallo 1: CU71SnapshotTitularRolRealTest compila con `ContextoSesion` | sin aserciones cambiadas | `:servicios:transparencia:integrationTest` verde | HECHO (CU71 4/4, `cierre-t1-gradle-pruebas.txt`) |
| H3.S1.M3 | Fallo 2: ámbito de `listarMisObligacionesAbiertas` declarado (control ya en código) | `MatrizDeAutorizacionContratoTest` verde | `./gradlew contractTest` exit 0 | HECHO (Matriz 8/8, contractTest 72/0) |
| H3.S1.M4 | Fallo 3: humo espera 57 selladas (R9-08 + R9-04 intencionales) | humo sin FALLA | `psql -f prueba_humo.sql` → «las 57 … selladas» | HECHO (`cierre-t1-base.txt`, `cierre-t1-esquema.txt`) |
| H3.S1.M5 | Integrar `origin/claude/mvp-ejec3-movil-ciclo` si no hay conflicto de código | merge limpio o tanda 2 | `git merge-tree --write-tree` | DESCARTADO en tanda 1: conflicto de contrato en `servicios/grupos/.../grupos.yaml` (version 1.1.0 vs 2.0.0 ADR-059); por mandato CIERRE-T1 pasa a tanda 2 |
| H3.S1.M6 | Regresión CI completa | todos exit 0 | `evidencia/cierre-t1-*.txt` | HECHO (base, esquema, ci_pasos 15/15, codigo 5/5, pruebas 6/6, frontend 16/16) |

### H3.S2 — INTEG-T2b: integración de tanda 2 en nice-mayer, una rama por vez (2026-12-03)
**CA:** Dado `claude/nice-mayer-29szbv` @ `85c3d8e1f`, cuando se integra cada rama con `merge --no-ff` en el orden 11 → 15 → 7 → 10, entonces solo se empuja la que deja en verde generados, spotless, check, testBarrido, regresión de los servicios tocados, esquema ×2 + humo + semillas ×2, `ci_pasos.sh` 15/15 y, si toca front, `yarn lint` y `yarn test:front`.
**DoD:** `evidencia/integracion-<n>-*.txt` por integración (n = 22..25), push sin force tras cada una verde.
**Estado:** A MEDIAS — entraron 22 (EJEC-11) y 23 (EJEC-15); 24 (EJEC-7) y 25 (EJEC-10) quedaron en rojo y se descartaron con diagnóstico

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Integración 22: `origin/claude/mvp-ejec11-orden-por-calificacion` (REV-11 PASS) | merge sin conflictos y gates verdes | `evidencia/integracion-22-*.txt` (ci-pasos 15/15, esquema-x2, gradle-codigo, regresion grupos/transparencia/auditoria 1184/0, front 8/8 exit 0) | HECHO |
| H3.S2.M2 | Integración 23: `origin/claude/mvp-ejec15-portal-stepup-v2` (REV-15 2.ª pasada PASS) | merge y gates verdes | `evidencia/integracion-23-*.txt` (sin conflictos; solo apps/backoffice + docs: ci-pasos 15/15, esquema-x2, gradle-codigo, front 8/8 exit 0; regresión Gradle por servicio N/A: no toca servicios) | HECHO |
| H3.S2.M3 | Integración 24: `origin/claude/mvp-ejec7-importe-con-moneda` (REV-7 FAIL solo R7-35 = orden; va después de EJEC-11) + R7-31 demostrado cerrado en el árbol integrado | conflictos resueltos (generado regenerado, CU14 con R7-18 y R7-27) · productor garantía y consumidor grupos verdes sobre el mismo payload con y sin `montoQueLaLevanta` | `evidencia/integracion-24-NO-integrada.txt` | DESCARTADO en esta pasada (consigna INTEG-T2b: rama en rojo no se empuja). Rojo: nucleo-financiero no compila (`import java.util.Map` perdido en el merge de CU14ReversarTransaccion), testBarrido 300 líneas en 10 archivos de EJEC-7 en 5 servicios, spotless tarifas. R7-31 SÍ demostrado cerrado en el árbol integrado (productor 6/6, consumidor 7/7, mismo payload). Destraba: relevo de EJEC-7 sobre nice-mayer |
| H3.S2.M4 | Integración 25: `origin/claude/mvp-ejec10-entregas-stepup` (REV-10 10.ª pasada PASS) | merge y gates verdes | `evidencia/integracion-25-NO-integrada.txt` | DESCARTADO en esta pasada (consigna INTEG-T2b: rama en rojo no se empuja). Verde salvo `yarn test:front` de simulado: ejemplo `entregas/consultarEntrega` con uuid inválido por bug de `uuidDe` (`hex(h1 ^ h2)` sin `>>> 0`) en packages/simulado/src/muestra.ts. Destraba: relevo de EJEC-10 o dueño de simulado |

### H3.S3 — INTEG-T2c: integración de la cola de tanda 2 en nice-mayer (2026-12-03)
**CA:** Dado `claude/nice-mayer-29szbv` @ `53d7c5f6b` y la cola `origin/claude/mvp-integ-cola:COLA.md`, cuando se integra cada `LISTA <rama> <sha>` en orden con `merge --no-ff`, entonces solo se empuja la que deja en verde ci_pasos 15/15, esquema ×2 + semillas ×2 + humo, spotlessCheck/check/testBarrido, regresión `--rerun-tasks` de los proyectos tocados, `yarn lint`, `yarn typecheck` y `yarn test:front` completo.
**DoD:** `evidencia/integracion-<n>-*.txt` por integración (n = 26…), push sin force tras cada una verde; las rojas con `integracion-<n>-NO-integrada.txt`.
**Estado:** HECHO — cola en `FIN` (INTEG-T2d, 2026-12-03): todas las LISTA integradas; último SHA de nice-mayer `5d8945b09` (merge 34). Quedan abiertos los intermitentes preexistentes H3.S3.M6 y H3.S3.M9 (dueños fuera de la integración)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S3.M1 | Integración 26: `origin/claude/mvp-ejec12-notificaciones` @ 75a5d4429 (cola) | merge y gates verdes, push | `evidencia/integracion-26-*.txt` (sin conflictos; ci-pasos 15/15; esquema-x2 VERDE; gradle-codigo exit 0 ×3; regresión notificaciones+comun-mensajeria/web/dominio 564/0; front 9/9 exit 0) → `df6e9a058` | HECHO |
| H3.S3.M2 | Integración 27: `origin/claude/mvp-ejec7-importe-con-moneda` @ 872c7211c (cola; INTEG-T2d) | merge y gates verdes, push | `evidencia/integracion-27-NO-integrada.txt` | DESCARTADO en esta pasada (consigna: rama en rojo reproducible no se empuja). Verdes: ci-pasos 15/15, esquema-x2, gradle-codigo, regresión 7 servicios 2414/0, lint. Rojo: `yarn typecheck` (apps/movil no compila contra el cliente Dart regenerado: `RestriccionVigente` garantía 1.5.0 exige `moneda`/`porMoneda`) y `yarn test:front` (simulado: 11/395 ejemplos sin `moneda`). Destraba: relevo de EJEC-7 que actualice movil y los 11 ejemplos |
| H3.S3.M3 | Integración 28: `origin/claude/mvp-ejec18-pasarela-simulada` @ a8853ec4b (cola; INTEG-T2d) | merge y gates verdes, push | `evidencia/integracion-28-*.txt` (sin conflictos; ci-pasos 15/15; esquema-x2 VERDE 463 tablas, humo 166/0; gradle-codigo exit 0 ×3; regresión aportes+auditoria 697/0; front 9/9 exit 0) → `fc310914a` | HECHO |
| H3.S3.M4 | Integración 29: `origin/claude/mvp-ejec19-p16-periodo-con-impagas` @ 14573ba61 (cola; INTEG-T2d) | merge y gates verdes, push | `evidencia/integracion-29-*.txt` (sin conflictos; ci-pasos 15/15; esquema-x2 VERDE 463 tablas, humo 166/0; gradle-codigo exit 0 ×3; regresión aportes+garantia 719/0 (pacto aportes→garantia cuota-en-mora en ambos lados); front 9/9 exit 0) → `8a37395e3` | HECHO |
| H3.S3.M5 | Integración 30: `origin/claude/mvp-ejec10-entregas-stepup` @ 41b38f551 (cola; INTEG-T2d) | merge y gates verdes, push | `evidencia/integracion-30-*.txt` (sin conflictos; ci-pasos 15/15; esquema-x2 VERDE 463 tablas, humo 166/0; gradle-codigo exit 0 ×3; regresión entregas+nucleo-financiero+auditoria+grupos+identidad 2872 pruebas, 1 rojo intermitente preexistente de grupos (H3.S3.M6) no reproducido 0/8 + 0/3 y grupos re-corrido completo 699/0; front 9/9 exit 0) → `1dcb1cca3` | HECHO |
| H3.S3.M6 | Intermitente PREEXISTENTE `grupos CU64TitularYAcuerdoTest.mismoAcuerdoEnParalelo` (visto en la regresión de la integración 30) | el 2.º pedido con el mismo acuerdo responde siempre el mismo traspaso o AP-CU64-05, nunca AP-CU64-06 | `./gradlew :servicios:grupos:integrationTest --rerun-tasks --tests bo.aportaya.grupos.CU64TitularYAcuerdoTest` ×20 sin fallos tras la corrección (sin reintentos ni timeouts) | HECHO (2026-12-08) — hipótesis confirmada: el titular se evaluaba antes que la respuesta idempotente; arreglo en dev desde 2026-12-07 (`CU64TraspasarCupo`, `yaTraspasadoPor`). Rojo de control con el orden viejo (AP-CU64-06) y 100/100 verdes sobre dev: [evidencia](../2026-12-08-cierre-cu64-intermitente/evidencia/) |
| H3.S3.M7 | Integración 31: `origin/claude/mvp-ejec20-periodo-recaudado` @ 5bcc340d2 (cola; INTEG-T2d) | merge y gates verdes, push | `evidencia/integracion-31-NO-integrada.txt` | DESCARTADO en esta pasada (consigna: rama en rojo reproducible no se empuja). 1 conflicto de doc CU-21 resuelto con ambos lados; verdes: ci-pasos 15/15, esquema-x2, regresión aportes+entregas (suites de comportamiento 0 fallos), front. Rojo: spotlessCheck (2 tests nuevos de EJEC-20, reproducido en la rama sola) y testBarrido (`CU21CobrarAporte.java` 302 líneas por la combinación EJEC-19 + EJEC-20). Destraba: relevo de EJEC-20 sobre nice-mayer @ 69f8fdf86 |
| H3.S3.M9 | Intermitente PREEXISTENTE `nucleo-financiero CU11ServidorRealTest.corteAntesDeLlegar` (visto por INTEG-T2c y de nuevo en la integración 32) | el arnés del proveedor Python no falla con `header parser received no bytes` tras un corte simulado | `./gradlew :servicios:nucleo-financiero:integrationTest --rerun-tasks --tests bo.aportaya.nucleofinanciero.CU11ServidorRealTest` ×20 sin fallos tras la corrección (sin reintentos ni timeouts) | HECHO (2026-12-08) — causa demostrada y corregida por 9d5252708 (H6.S1.M5); dev x100 bajo carga (1 CPU) sin fallos; kill-test sin la cabecera 34/34 rojo con la firma exacta, con la cabecera 34/34 verde. Evidencia en `docs/trabajo/2026-12-08-cierre-cu11-intermitente/evidencia/causa.txt` |
| H3.S3.M8 | Integración 32: `origin/claude/mvp-ejec7-importe-con-moneda` @ 505a458fd (cola; INTEG-T2d) | merge y gates verdes, push | `evidencia/integracion-32-*.txt` (relevo EJEC-7f; sin conflictos; ci-pasos 15/15; esquema-x2 VERDE, humo 0 FALLA; gradle-codigo exit 0 ×3; regresión cumplimiento+tarifas+inversiones+organizador+garantia+nucleo-financiero+auditoria+grupos 3158 pruebas, 1 rojo intermitente preexistente CU11ServidorRealTest (H3.S3.M9) no reproducido 0/6 y nucleo-financiero re-corrido completo 797/0; front 9/9 exit 0 (typecheck movil y simulado 11 ejemplos, los rojos de la 27, ahora verdes)) → `e117ad31f` | HECHO |
| H3.S3.M10 | Integración 33: `origin/claude/mvp-ejec3y-cierre` @ a62b8de24 (cola; INTEG-T2d) | merge y gates verdes, push | `evidencia/integracion-33-*.txt` (app movil; 1 conflicto en pantalla_mi_estado_montos_test.dart resuelto con ambos lados + 3 RestriccionVigente de tests de EJEC-3y adaptados al contrato garantía 1.5.0 (moneda: null, porMoneda: const [], sin tocar aserciones); ci-pasos 15/15; esquema-x2 VERDE; gradle-codigo exit 0 ×3; regresión Gradle N/A (no toca servicios); front 9/9 exit 0 (movil test:front +1116 All tests passed)) → `d2ef5bfd4` | HECHO |
| H3.S3.M11 | Integración 34: `origin/claude/mvp-ejec20-periodo-recaudado` @ 8ae371fe4 (cola; INTEG-T2d) | merge y gates verdes, push | `evidencia/integracion-34-*.txt` (relevo EJEC-20c de la 31; sin conflictos; ci-pasos 15/15; esquema-x2 VERDE, humo 166/0; gradle-codigo exit 0 ×3 (CU21CobrarAporte 258 líneas); regresión aportes+entregas 895/0; front 9/9 exit 0) → `5d8945b09` | HECHO |

### H3.S4 — CIERRE-T2: nice-mayer lista para los PR de tanda 2 a dev y test (2026-12-03)
**CA:** Dado `claude/nice-mayer-29szbv` @ `9845599c6` (cola de tanda 2 en FIN), cuando se fusiona `origin/dev` con `merge --no-ff` (sin rebase ni force) y corren todos los gates reproducibles en Linux, entonces ninguno falla y la rama queda lista para los PR a `dev` y `test`.
**DoD:** `evidencia/cierre-t2-*.txt` con salida literal y exit 0 por gate; push sin force después de cada gate.
**Estado:** HECHO (código verificado @ `febc870f7`; ver «No cubierto» del REPORTE)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S4.M1 | `git merge --no-ff origin/dev` (#573, #576 gitleaks) y push | merge sin conflictos, sin reescribir historial | `git merge --no-ff origin/dev` → `febc870f7`; `git push` sin force | HECHO |
| H3.S4.M2 | Gate ci_pasos | 15/15 exit 0 | `ci_pasos.sh` → «FALLOS: ninguno» (`evidencia/cierre-t2-ci_pasos.txt`) | HECHO |
| H3.S4.M3 | Gate esquema ×2 + semillas ×2 + humo | humo 0 FALLA, 2.ª siembra 0 INSERT | `cierre-t2-esquema.sh` → «RESULTADO: VERDE» (466 tablas, humo 166/0, 62 append-only selladas) (`evidencia/cierre-t2-esquema.txt`) | HECHO |
| H3.S4.M4 | Gate de código | spotlessCheck, check, testBarrido (300 líneas), compileJava, erroresCatalogo, verificar_criterios exit 0 | `evidencia/cierre-t2-gradle-codigo.txt` → «FALLOS: ninguno» | HECHO |
| H3.S4.M5 | Regresión COMPLETA `--rerun-tasks` | 0 fallos en todos los corredores, jacoco verde | `./gradlew --continue --rerun-tasks test webTest integrationTest contractTest sagaTest jacocoTestCoverageVerification` → BUILD SUCCESSFUL; 1193+1406+3282+95+8 pruebas, 0 fallos (`evidencia/cierre-t2-gradle-pruebas.txt`) | HECHO |
| H3.S4.M6 | Gate frontend | install inmutable, lint, typecheck, test:front y flutter test exit 0 | `cierre-t2-frontend.sh` → «FALLOS: ninguno» (`evidencia/cierre-t2-frontend.txt`) | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Android SDK en la nube | no hay APK/AVD | Flutter web en Chromium para capturas; integration_test por web; F-02/F-03 quedan PABLO |
| Maven Central 429 | Gradle no compila | reintento con caché; si persiste, BLOCKED con evidencia |
| Ejecutoras pisan archivos | conflictos | lotes disjuntos declarados en cada prompt |

## Microtareas EN CURSO delegadas
Las microtareas en `EN CURSO` de este plan no están bloqueadas: las ejecutan sesiones vivas
(EJEC-1 `session_01979NUknhYb5N8EeLok992X`, EJEC-2 `session_01979NUib6yYizAVbaKuADHk`,
EJEC-3 `session_01979NUkMjsJgC3R8m57uuDi`, EJEC-4 `session_01979NUkNAuNdXb9UfCn6bH5`, EJEC-5 `session_01979NUmaemQK4XWzPw3G86o`,
EJEC-6 `session_01979NUoGhL4FsRY1RZLgRD5`, EJEC-7 `session_01979NUmdHXa1EyRLTrqw54i`, REV-1 `session_01979NUnrnfQKvKMcqFk3rRp`, REV-2 `session_01979NUipe4W2a15KfcihyAJ`, REV-6 `session_01979NUmV9sWqd7GCbTUxqbt`, REV-7 `session_01979NUn3EBU6CVAAYhewYFJ`, REV-4 (portal), REV-UX-1 `session_01979NUkagUZcDkY1AnVWYG2`, REV-UX-2 `session_01979NUkNu4TpV8LJkjZzcyf`), que avisan a esta orquestadora al terminar.
Cada prompt de ejecutora les ordena aplicar la regla 65 si les falta un colaborador. La orquestadora no afirma que
ninguna simulación haya ocurrido: lo comprueba la sesión revisora de cada rama.
