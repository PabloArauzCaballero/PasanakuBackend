# Entregas — Lote F (servicio `kyc`, sale de `identidad`)

> **AVANCE: 1 / 7 — 14,3 %** de H4.S3 (H4.S3.M1 HECHO; H4.S3.M2 A MEDIAS hasta que la CI del PR corra el test de
> arranque, que pide Docker y en la Mac está prohibido). M3–M7 en TODO: esperan #574 (lote B, Kong) y #590 (`identidad`).

- Fecha: 2026-12-03 · Sesión: EJEC-F1 (Mac, worktree aislado) · Rama: `claude/kong-f-limite-kyc` desde `origin/dev` `c18e6901f`
- Alcance de esta sesión: **solo H4.S3.M1**, de análisis. No se creó `servicios/kyc` ni se tocó código, migraciones,
  Gradle ni Docker. No se editó el `PLAN.md`.
- **Peldaño: `DISCOVERED`** (regla 30): rutas, tablas, endpoints y llamadas localizadas y citadas; nada cambió en el sistema.

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H4.S3.M1 | Límite exacto: qué pasa a `kyc` y qué se queda en `identidad` | HECHO | `inventario/limite-kyc.md` + `git grep -n -w -E "(class\|record\|enum) (…)"` de las 21 clases que pasan o se parten (21/21 encontradas) y de las 40 de identidad (40/40), más tablas, FK, endpoints, consumidores, MinIO y eventos | `evidencia/H4.S3.M1.txt` (§1–§12) | DISCOVERED |
| H4.S3.M2 | Esqueleto `servicios/kyc` (EJEC-F2, rama `claude/kong-f-esqueleto`) | A MEDIAS | `./gradlew :servicios:kyc:build -x test` → exit 0 · `:servicios:kyc:test` → ArquitecturaTest 5/5, BarridoTest 2/2 · `ArranqueTest` (3 casos, Testcontainers) → en la CI del PR · CI del PR verde | `evidencia/H4.S3.M2.txt` | RUNS |
| H4.S3.M3 | Migración expand → migrate → contract | TODO | deriva + conteos + políticas del bucket | — | UNKNOWN |
| H4.S3.M4 | Contrato `kyc`→`identidad` + API del backoffice | TODO | salida del test de contrato | — | UNKNOWN |
| H4.S3.M5 | Autorización negativa + auditoría de lectura | TODO | tests + consulta a la bitácora | — | UNKNOWN |
| H4.S3.M6 | Alta CU-01 de punta a punta vía Kong | TODO | colección Postman o e2e | — | UNKNOWN |
| H4.S3.M7 | Caída de `kyc` | TODO | salidas con el contenedor apagado | — | UNKNOWN |

## Resultado de H4.S3.M1

- **A `kyc`, enteras:** 18 clases; 3 tablas (`documento_identidad`, `verificacion_kyc`, `borrador_onboarding`);
  10 endpoints (los 4 del backoffice en `/identidad/verificaciones*`, los 4 del expediente bajo `/usuarios/{id}/…`,
  `verificarTitularidad` y `guardarBorradorOnboarding`).
- **Se parten:** 9 clases (`ExpedienteController`, `UsuariosController`, `TokenDeAlta`, `RevisionRepositorio`,
  `RegistroRepositorio`, `CU01RegistrarUsuario`, `MapeoDelAlta`, `IndicadoresDeIdentidadRepositorio`,
  `VerificacionCorreoRepositorio`).
- **Se quedan en `identidad`:** 34 clases verificadas (cuentas, sesiones, roles, JWKS, step-up y rutas vecinas).
- **Dependencias cruzadas:** 9 (§4 de `limite-kyc.md`); la principal: la aprobación habilita la cuenta dentro de la misma
  transacción (`RevisionRepositorio.java:195-235`) → evento `kyc.verificacion_resuelta` por outbox, consumidor idempotente
  en `identidad`.
- **Ambigüedades:** AMB-F1 a AMB-F8, para Pablo (y el autor de #590 en AMB-F5).

## H4.S3.M2 — esqueleto (EJEC-F2, 2026-12-04)

- **Qué anda:** `servicios/kyc` (paquete `bo.aportaya.kyc`) compila y pasa `check` sin `test`: spotless, `sinJpa`,
  `testBarrido`; `ArquitecturaTest` 5/5. Lockfile generado con `:servicios:kyc:dependencies --write-locks`.
  `generar_compose.py --coolify` lo registra en `docker-compose.coolify.yml`; `verificar_carriles.py` lo declara en
  `SERVICIO_SIN_FICHA` (precedente: `inversiones`). Los demás gates de la job `boveda` dan exit 0 sin diff.
- **Qué no está demostrado todavía:** `ArranqueTest` (contexto sin rutas de negocio, liveness/readiness 200 UP, y arranque
  con el rol `svc_kyc` inexistente) — corre con Testcontainers; queda para la CI del PR.
- **Qué falta exactamente:** CI del PR en verde (incluye «14 · integrationTest») y pegar el resultado en la §6 de la evidencia.
- **Dónde quedó:** rama `claude/kong-f-esqueleto`, compila.
- **Desvíos del pedido, con su porqué:**
  1. `settings.gradle.kts` **no** se tocó: descubre los servicios por barrido de `servicios/*/build.gradle.kts`
     (`settings.gradle.kts:49-53`, «el unico archivo … que NADIE vuelve a editar»). Agregar un `include` lo duplicaría.
  2. Sin `aportaya.jooq` ni `aportaya.openapi`: jOOQ introspecciona el esquema `kyc`, que no existe hasta M3 (crear
     tablas está fuera de este alcance), y el contrato llega en M4. Se agregan en esas microtareas.
  3. `aportaya.outbox.habilitado: false` en `application.yml`: sin `kyc.outbox` el relevo leería una tabla inexistente
     cada segundo. Se enciende en M3.
  4. Archivos generados con las funciones de plantilla de `scripts/nuevo_servicio.py` (no con `crear()`, que exige el
     esquema en `scripts/modelo.py`). `modelo.py` **no** se tocó (lo cambia el MVP).
  5. Rama con merge de `origin/claude/kong-f-limite-kyc` (#593) para que este `F.md` no choque add/add.
- **Decisiones y ambigüedades:**
  - **AMB-F9 — nivel N2** (ADR-037 §1: lo impone el peor dependiente sincrónico). `entregas` (N2) le pide la titularidad
    (AMB-F3); `identidad` (N1) no lo llama en sincrónico (evento de §4.1 y proyección de §4.6 de `limite-kyc.md`), y la
    caída de `kyc` no tumba login ni plata (H4.S3.M7). Supuesto: N2 (3→6 réplicas, Hikari 8 por réplica). Confirmar con
    Pablo; si se confirma, sumar `kyc` al cuadro de ADR-037 y a `NIVEL` de `nuevo_servicio.py` (no se tocaron).
  - `servicios/auditoria/src/main/resources/application.yml` (lista de readiness de `operacion/estado`) no incluye `kyc`:
    es de `auditoria`, fuera del lote; se anota.
- **Riesgos:** `docker-compose.coolify.yml` también lo regenera el MVP: si mergea antes, hay que regenerar, no resolver a
  mano. En TEST, `organizador`, `publicidad`, `tarifas` y `transparencia` esperan `kyc: service_healthy`; el caso (c) de
  `ArranqueTest` cubre que el esqueleto llega a UP sin rol de base. La imagen `aportaya/kyc:test` la construye
  `despliegue/host/reconstruir-si-cambio.sh` por barrido (`:143-147`).

## No cubierto

- Cuerpo completo de cada clase partida (el destino sale de firmas y consultas citadas).
- Tests de `identidad` que habrá que mover.
- El contenido del PR #590 más allá de su lista de archivos (toca `VerificacionCorreoRepositorio`, pieza partida).
- La auditoría de lectura del expediente (AMB-F8): no localizada en tres archivos; no se afirma su ausencia.

## Procesos

Ninguno quedó corriendo: solo `git grep`, `sed` y `gh` (M1). M2: los `./gradlew` corrieron en primer plano,
de a uno, con `pgrep -fl GradleWrapperMain` vacío antes de cada uno; el daemon de Gradle queda vivo (el de siempre).
