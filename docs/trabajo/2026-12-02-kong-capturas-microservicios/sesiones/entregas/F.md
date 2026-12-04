# Entregas — Lote F (servicio `kyc`, sale de `identidad`)

> **AVANCE: 2 / 7 — 28,6 %** de H4.S3. H4.S3.M1 y **H4.S3.M3 HECHO** (esquema). H4.S3.M2 A MEDIAS (CI de #596).
> **H4.S3.M4 A MEDIAS y en rojo a propósito de declarar:** con M3, una base NUEVA ya no tiene las tres tablas en
> `identidad`, y el código de `identidad` todavía las usa (jOOQ y SQL): `identidad` no compila contra el esquema de esta
> rama hasta que su código pase a `kyc` (corte de código de M4). Este PR **no se puede mergear** en ese estado.

- Fecha: 2026-12-03 · Sesión: EJEC-F1 (Mac, worktree aislado) · Rama: `claude/kong-f-limite-kyc` desde `origin/dev` `c18e6901f`
- Alcance de esta sesión: **solo H4.S3.M1**, de análisis. No se creó `servicios/kyc` ni se tocó código, migraciones,
  Gradle ni Docker. No se editó el `PLAN.md`.
- **Peldaño: `DISCOVERED`** (regla 30): rutas, tablas, endpoints y llamadas localizadas y citadas; nada cambió en el sistema.

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H4.S3.M1 | Límite exacto: qué pasa a `kyc` y qué se queda en `identidad` | HECHO | `inventario/limite-kyc.md` + `git grep -n -w -E "(class\|record\|enum) (…)"` de las 21 clases que pasan o se parten (21/21 encontradas) y de las 40 de identidad (40/40), más tablas, FK, endpoints, consumidores, MinIO y eventos | `evidencia/H4.S3.M1.txt` (§1–§12) | DISCOVERED |
| H4.S3.M2 | Esqueleto `servicios/kyc` (EJEC-F2, rama `claude/kong-f-esqueleto`) | A MEDIAS | `./gradlew :servicios:kyc:build -x test` → exit 0 · `:servicios:kyc:test` → ArquitecturaTest 5/5, BarridoTest 2/2 · deriva 97.2 sobre base efímera → 0 diferencias · CI del PR #596 → pendiente sobre el último commit | `evidencia/H4.S3.M2.txt` §6–§8 | TESTED (falta CI verde) |
| H4.S3.M3 | Las 3 tablas pasan a `kyc` (expand → migrate; contract declarado) — EJEC-F3-X2, rama `claude/kong-f-separacion`, PR #601 | HECHO | deriva 97.2 = 0 problemas (367 tablas) · conteos origen = destino (8/8/1) · 2.ª corrida copia 0 · humo 166 OK / 0 FALLA · contract probado en 3 niveles · CI #601 run 47373024529: «Esquema, semillas y prueba de humo sobre PostgreSQL real» success | `evidencia/H4.S3.M3.txt` | TESTED (esquema); el código que lo usa, ver M4 |
| H4.S3.M4 | Contrato `kyc`→`identidad` + API del backoffice + corte de código — EJEC-F3-X2 | EN CURSO | tests de contrato (productor y consumidor) + test de duplicado | `evidencia/H4.S3.M4.txt` | WRITTEN |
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

## H4.S3.M3 — las 3 tablas pasan a `kyc` (EJEC-F3-X2, 2026-12-04)

- **Rama:** `claude/kong-f-separacion` (desde `origin/claude/kong-f-esqueleto` `7f35e0059` + `origin/dev` mergeado). PR #601
  draft con base `claude/kong-f-esqueleto`. Commit `01d8abb10`.
- **Fuente de verdad, nunca DDL a mano** (regla 97.1): `documento_identidad` y `verificacion_kyc` se mudan del bloque
  relacional de `docs/entidades/01_identidad_usuarios.puml` a `16_kyc.puml` (con su nota y la relación interna);
  `borrador_onboarding`, que no es entidad del modelo, la emite `generar_ddl.py` en `kyc` (`BORRADOR_ESQUEMA`). Todo
  `sql/` sale de `generar_ddl.py` + `generar_semillas.py`; la segunda corrida no deja diff.
- **Patrón seguido:** el de H4.S5.M6 (AML, `MUDANZA_H4S5M6` en `scripts/modelo.py`). Se agrega `MUDANZA_H4S3M3`
  (tabla + clave primaria: el borrador no tiene `id`, su clave es el correo), `FK_CORTADAS_H4S3M3` y
  `CONTRAER_H4S3M3 = False`.
- **Expand:** las tres nacen en `kyc` con los privilegios del esquema (`svc_kyc`: SELECT/INSERT/UPDATE; DELETE solo en el
  borrador, como antes). Ningún otro `svc_*` las ve. La RLS de titular aplica igual (la función recorre todos los esquemas).
- **Migrate:** `sql/15_infra/migracion_h4s3m3_expediente_a_kyc.sql`, después de `borradores.sql` y antes de las FK.
  Copia por clave primaria con `ON CONFLICT DO NOTHING`, cuenta faltantes y aborta `aplicar.sql` si falta una fila.
  Sobre una base nueva no hace nada.
- **Las 5 FK que cruzaban el corte → referencia lógica + contrato (98.1.1):** `usuario_id` (×2) y `revisada_por` dejan de
  ser FK a `identidad.usuario`. Las entrantes `organizador.solicitud_organizador.kyc_reforzado_id` y
  `cumplimiento.debida_diligencia.verificacion_kyc_id` también, en `07_…puml` y `12_…puml`. En una base existente,
  la migración las quita por nombre: si no, rechazarían toda verificación nueva de kyc. La FK interna
  `verificacion_kyc.documento_id → documento_identidad` queda, y ahora queda dentro de `kyc`.
- **AMB-F2:** el índice `UNIQUE` sobre el documento ya estaba en el modelo (`hash_numero <<UQ+lugar_expedicion>>`) y ahora
  nace en `kyc`, con nombre explícito: `uq_documento_identidad_lugar_expedicion_hash_numero`
  (`NULLS NOT DISTINCT`). La clave primaria del borrador pasa de `borrador_onboarding_pkey` (implícito) a
  `pk_kyc_borrador_onboarding` (regla 97.3.2).
- **Ventana de convivencia:** mientras haya dos copias, el `search_path` pone `identidad` antes que `kyc`. Por eso las
  semillas (`generar_semillas.nombre_sql`) y los dos CHECK de `docs/Restricciones.md` (R-SEG-01, R-SEG-01b) nombran
  `kyc.<tabla>` con su esquema. Es lo mismo que hizo H4.S5.M6.
- **MinIO (AMB-F1):** no se toca. El bucket sigue con `mc anonymous set none` (`despliegue/compose/base.yml:147`), y las
  claves guardadas siguen siendo `s3://…/identidad/<usuarioId>/…`, que se copian igual.
- **O4 (fixturas de otros servicios):** `CU82RechazosTest` y `FixturaDeOrganizador` (inserción y limpieza) apuntan a
  `kyc.<tabla>`. Solo cambia el esquema y ninguna aserción se toca. También se alinearon `BaseDePrueba` (search_path +
  `kyc`), `ConsultarCatalogoDeDatosTest` y `scripts/test_catalogo_de_datos.py` (el borrador ahora está en `kyc`, con las
  mismas aserciones), `despliegue/ensayos/integracion/mundo.py` y `scripts/ciclo_central_recorrido.py`.
- **Contract (paso posterior declarado, como H4.S5.M6.g):** `CONTRAER_H4S3M3 = True` + `generar_ddl.py` emite
  `15_infra/contract_h4s3m3_expediente_identidad.sql`. Hace dos pasadas: primero cuenta los faltantes y aborta sin
  borrar; después hace `DROP` sin `CASCADE`, de hijas a padres. Se probó en los tres niveles: **inválido** (un borrador
  sin copia → exit 3, las tres tablas intactas), **correcto** (borra las tres de `identidad`) y **límite** (la segunda
  corrida no hace nada). También se probó `aplicar.sql` completo con el contract. **Qué falta para encenderlo:**
  (1) que `identidad` no lea ninguna de las tres (M4); (2) el despliegue en TEST; (3) el conteo en TEST con la consulta
  de §2 de la evidencia; (4) `pg_dump` de las tres y una prueba de restauración; (5) un micro-PR con la bandera en `True`.
- **Peldaño:** `TESTED` para el esquema: corrió sobre PostgreSQL real local y el job de CI dio verde. No llega a
  `VERIFIED` en TEST: no hay acceso a TEST desde esta sesión.

## No cubierto

- Cuerpo completo de cada clase partida (el destino sale de firmas y consultas citadas).
- Tests de `identidad` que habrá que mover.
- El contenido del PR #590 más allá de su lista de archivos (toca `VerificacionCorreoRepositorio`, pieza partida).
- La auditoría de lectura del expediente (AMB-F8): no localizada en tres archivos; no se afirma su ausencia.

## Procesos

Ninguno quedó corriendo: solo `git grep`, `sed` y `gh` (M1). M2: los `./gradlew` corrieron en primer plano,
de a uno, con `pgrep -fl GradleWrapperMain` vacío antes de cada uno; el daemon de Gradle queda vivo (el de siempre).
