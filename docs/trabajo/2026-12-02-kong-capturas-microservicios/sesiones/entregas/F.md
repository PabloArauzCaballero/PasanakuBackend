# Entregas — Lote F (servicio `kyc`, sale de `identidad`)

> **AVANCE: 1 / 7 — 14,3 %** de H4.S3. H4.S3.M1 HECHO. **H4.S3.M2 A MEDIAS: falta la CI del PR #596 en verde** sobre el
> commit con el esquema `kyc` (opción (a) autorizada por el orquestador el 2026-12-04). M3–M7 en TODO: esperan #574 y #590.

- Fecha: 2026-12-03 · Sesión: EJEC-F1 (Mac, worktree aislado) · Rama: `claude/kong-f-limite-kyc` desde `origin/dev` `c18e6901f`
- Alcance de esta sesión: **solo H4.S3.M1**, de análisis. No se creó `servicios/kyc` ni se tocó código, migraciones,
  Gradle ni Docker. No se editó el `PLAN.md`.
- **Peldaño: `DISCOVERED`** (regla 30): rutas, tablas, endpoints y llamadas localizadas y citadas; nada cambió en el sistema.

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H4.S3.M1 | Límite exacto: qué pasa a `kyc` y qué se queda en `identidad` | HECHO | `inventario/limite-kyc.md` + `git grep -n -w -E "(class\|record\|enum) (…)"` de las 21 clases que pasan o se parten (21/21 encontradas) y de las 40 de identidad (40/40), más tablas, FK, endpoints, consumidores, MinIO y eventos | `evidencia/H4.S3.M1.txt` (§1–§12) | DISCOVERED |
| H4.S3.M2 | Esqueleto `servicios/kyc` (EJEC-F2, rama `claude/kong-f-esqueleto`) | A MEDIAS | `./gradlew :servicios:kyc:build -x test` → exit 0 · `:servicios:kyc:test` → ArquitecturaTest 5/5, BarridoTest 2/2 · deriva 97.2 sobre base efímera → 0 diferencias · CI del PR #596 → pendiente sobre el último commit | `evidencia/H4.S3.M2.txt` §6–§8 | TESTED (falta CI verde) |
| H4.S3.M3 | Las 3 tablas pasan a `kyc` (expand → migrate; contract declarado) — EJEC-F3-X2, rama `claude/kong-f-separacion` | EN CURSO | deriva 97.2 (0) + conteos origen=destino + 2.ª corrida 0 copiadas + humo 0 FALLA + contract en 3 niveles; falta el job «Esquema, semillas y prueba de humo» en CI | `evidencia/H4.S3.M3.txt` | TESTED (local; CI pendiente) |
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
- `ArranqueTest` (contexto sin rutas de negocio, liveness/readiness 200 UP, arranque con el rol `svc_kyc` inexistente)
  corrió en la CI del PR: `:servicios:kyc:integrationTest` dentro del paso 14, `BUILD SUCCESSFUL` (evidencia §6).
- **Primera CI (sin esquema) en rojo, ya atendida:** no era flaky. `plataforma/comun-pruebas/.../AlarmasContratoTest.java:172-185`
  exige que cada directorio de `servicios/` esté en `outbox.esquemas` de `despliegue/alertas/reglas.yml` **y** tenga
  `<esquema>.evento_dominio` en `sql/`. Agregar `kyc` a `reglas.yml` solo mueve la falla a la segunda aserción, porque el
  esquema `kyc` no existe.
- **Opción (a), autorizada por el orquestador (2026-12-04):** esquema `kyc` con **solo** la infraestructura de outbox,
  por la fuente de verdad. `scripts/modelo.py` suma, de forma aditiva, `ESQUEMA["16"]`, `MODULOS["16"]` y `FOCO["16"]` (6 líneas).
  `docs/entidades/16_kyc.puml` es el módulo 16 **sin entidades**. Con eso, `generar_ddl.py` emite `kyc.evento_dominio`,
  `kyc.evento_consumido` y `kyc.shedlock`, el rol `svc_kyc`, sus GRANTs y su `search_path`. `generar_semillas.py` sólo
  cambia el `search_path` de sus bloques generados (incluidos los de `despliegue/ensayos/*_test.sh`). Además, `kyc`
  entra a mano en `outbox.esquemas` de `reglas.yml`, porque esa lista no se genera. Las tablas de negocio siguen en
  el módulo 01 hasta M3.
- **Arreglo necesario en un generador:** `generar_catalogo_operaciones.py` asumía que todo módulo tiene ≥1 entidad
  (`IndexError` en `procesar()`). El arreglo saltea los módulos vacíos (3 líneas) y la salida queda igual: sin diff.
- **Deriva (97.2):** sobre una base efímera local (PostgreSQL 16 de Homebrew, sin Docker) dio 0 diferencias.
  Corrió `aplicar.sql` dos veces, verificaciones, la prueba de humo con 0 FALLA y las semillas dos veces, todo con exit 0.
  `kyc` tiene 3 tablas con la misma forma y los mismos privilegios (de tabla y de columna) que las de `inversiones`.
  `svc_kyc` tiene 0 privilegios cruzados, y ningún otro `svc_*` ve `kyc` (evidencia §8).
- **Dónde quedó:** rama `claude/kong-f-esqueleto`, compila.
- **Desvíos del pedido, con su porqué:**
  1. `settings.gradle.kts` **no** se tocó: descubre los servicios por barrido de `servicios/*/build.gradle.kts`
     (`settings.gradle.kts:49-53`, «el unico archivo … que NADIE vuelve a editar»). Agregar un `include` lo duplicaría.
  2. No lleva `aportaya.jooq`: el esquema sólo tiene la infraestructura que usa `comun-mensajeria`, así que no hay
     clases que generar. Además, el DoD local `build -x test` no puede exigir una base viva. El plugin llega con
     las tablas en M3.
  3. Lleva `aportaya.openapi` con el contrato vacío de la plantilla (`paths: {}`), porque `generateOpenApiClients` exige
     `generarClientes` en todo servicio (lo mostró la CI de 565ad6787). Por eso `generar_postman.py` crea las dos colecciones
     vacías de `kyc`. Las rutas llegan en M4.
  4. Outbox **encendido** (`habilitado: true`), como en el patrón (`nuevo_servicio.py` y los 15), ahora que la tabla existe.
  5. Los archivos se generaron con las funciones de plantilla de `scripts/nuevo_servicio.py`, no con `crear()`. Para
     no tocar más, no se agregó `kyc` a `NIVEL` ni a `PREFIJOS`.
  6. Rama con merge de `origin/claude/kong-f-limite-kyc` (#593) para que este `F.md` no choque add/add.
- **Decisiones y ambigüedades:**
  - **AMB-F9 — nivel N2** (ADR-037 §1: lo impone el peor dependiente sincrónico). `entregas` (N2) le pide la titularidad
    (AMB-F3); `identidad` (N1) no lo llama en sincrónico (evento de §4.1 y proyección de §4.6 de `limite-kyc.md`), y la
    caída de `kyc` no tumba login ni plata (H4.S3.M7). Supuesto: N2 (3→6 réplicas, Hikari 8 por réplica). Confirmar con
    Pablo; si se confirma, sumar `kyc` al cuadro de ADR-037 y a `NIVEL` de `nuevo_servicio.py` (no se tocaron).
  - `servicios/auditoria/src/main/resources/application.yml` (lista de readiness de `operacion/estado`) no incluye `kyc`:
    es de `auditoria`, fuera del lote; se anota.
- **Riesgos:** `scripts/modelo.py`, `sql/` y `docker-compose.coolify.yml` también los cambia el MVP: si mergea antes,
  se regenera (generar_ddl, generar_semillas, catalogo_de_datos, generar_compose), no se resuelve a mano.
  Las listas de `search_path` escritas a mano (`BaseDePrueba.java:105`, `ensayo_restauracion.sh:217`,
  `inyectar_metadata.py:241`) no incluyen `kyc`: hoy no hace falta, porque no hay tablas de negocio y la
  infraestructura se usa calificada; M3 las suma. `docker-compose.coolify.yml`, igual: si mergea antes, hay que regenerar, no resolver a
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
