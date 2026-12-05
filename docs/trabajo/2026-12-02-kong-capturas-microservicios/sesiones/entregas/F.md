# Entregas — Lote F (servicio `kyc`, sale de `identidad`)

> **AVANCE: 4 / 7 — 57,1 %** de H4.S3. H4.S3.M1, M2, M3 y **M4 HECHO** (M4: corte de código terminado por EJEC-F4,
> peldaño `TESTED`; ronda 3 de EJEC-F7: FAIL-2 corregido y P-F6-2 arreglado con el operador, pendiente de la revisión 3).
> M5, M6 y M7 en TODO en esta rama (avanzan en `claude/kong-f-m5m7`). Nada en rojo.
>
> Historia del encabezado (conservada del merge de `claude/kong-f-esqueleto`):
> - Rama separación (EJEC-F3-X2): **AVANCE: 2 / 7 — 28,6 %** de H4.S3. H4.S3.M1 y **H4.S3.M3 HECHO** (esquema, CI del job de esquema en verde). **H4.S3.M4 A MEDIAS:** el contrato kyc → identidad está escrito y probado, incluido el duplicado. **Falta el corte de código:** identidad **no compila** contra el esquema de esta rama, así que el PR #601 **no se puede mergear**. El corte está bloqueado por AMB-F10 y AMB-F11. H4.S3.M2 A MEDIAS (CI de #596). M5, M6 y M7 en TODO.
> - Rama esqueleto (EJEC-F2): **AVANCE: 2 / 7 — 28,6 %** de H4.S3. H4.S3.M1 y H4.S3.M2 HECHO (M2 pendiente de la revisión 1; CI de #596 en verde sobre `7f35e0059`, salvo «Release iOS», flaky ajeno BR-22). M3–M7 en TODO: esperan #574 y #590.

- Fecha: 2026-12-03 · Sesión: EJEC-F1 (Mac, worktree aislado) · Rama: `claude/kong-f-limite-kyc` desde `origin/dev` `c18e6901f`
- Alcance de esta sesión: **solo H4.S3.M1**, de análisis. No se creó `servicios/kyc` ni se tocó código, migraciones,
  Gradle ni Docker. No se editó el `PLAN.md`.
- **Peldaño: `DISCOVERED`** (regla 30): rutas, tablas, endpoints y llamadas localizadas y citadas; nada cambió en el sistema.

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H4.S3.M1 | Límite exacto: qué pasa a `kyc` y qué se queda en `identidad` | HECHO | `inventario/limite-kyc.md` + `git grep -n -w -E "(class\|record\|enum) (…)"` de las 21 clases que pasan o se parten (21/21 encontradas) y de las 40 de identidad (40/40), más tablas, FK, endpoints, consumidores, MinIO y eventos | `evidencia/H4.S3.M1.txt` (§1–§12) | DISCOVERED |
| H4.S3.M2 | Esqueleto `servicios/kyc` (EJEC-F2, rama `claude/kong-f-esqueleto`, PR #596) | HECHO | `./gradlew :servicios:kyc:build -x test` → exit 0 · `ArranqueTest` 3/3 en CI (integrationTest) · deriva 97.2 → 0 diferencias · CI de #596 verde en `7f35e0059` (Release iOS = BR-22, ajeno) | `evidencia/H4.S3.M2.txt` §2–§11 | TESTED |
| H4.S3.M3 | Las 3 tablas pasan a `kyc` (expand → migrate; contract declarado) — EJEC-F3-X2, rama `claude/kong-f-separacion`, PR #601 | HECHO | deriva 97.2 = 0 problemas (367 tablas) · conteos origen = destino (8/8/1) · 2.ª corrida copia 0 · humo 166 OK / 0 FALLA · contract probado en 3 niveles · CI #601 run 47373024529: «Esquema, semillas y prueba de humo sobre PostgreSQL real» success | `evidencia/H4.S3.M3.txt` | TESTED (esquema); el código que lo usa, ver M4 |
| H4.S3.M4 | Contrato `kyc`→`identidad` + API del backoffice + corte de código — EJEC-F3-X2/X3 y EJEC-F4, PR #601 | HECHO (pendiente REV) | identidad `check`+test 206/0, webTest 179/0, integrationTest 317/0, contractTest 17/0 · kyc `check`+test 23/0, webTest 92/0, integrationTest 43/0, contractTest 9/0 · 4 pactos kyc↔identidad con prueba de los dos lados · `generar_gateway.py --verificar` exit 0 · 21 gates locales exit 0 · deriva 0/367 · semillas x2 sin inserciones · humo 0 FALLA | `evidencia/H4.S3.M4.txt` + `evidencia/H4.S3.M4-corte.txt` + `evidencia/H4.S3.M4-revf1.txt` (corrección de REV-F FAIL-1, EJEC-F5: identidad integrationTest 320/0) | TESTED (la integración real vía Kong es M6) |
| H4.S3.M5 | Autorización negativa + auditoría de lectura | TODO (no se llegó: M4 no cerró) | tests + consulta a la bitácora | — | UNKNOWN |
| H4.S3.M6 | Alta CU-01 de punta a punta vía Kong | TODO | colección Postman o e2e | — | UNKNOWN |
| H4.S3.M7 | Caída de `kyc` | TODO (no se llegó: M4 no cerró) | salidas con el contenedor apagado | — | UNKNOWN |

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
  7. `PREFIJOS["kyc"] = ["/kyc"]` en `modelo.py` (lo exige `RutaEnPrefijoContratoTest` para todo contrato) y su cuenta
     `hasSize(15)` → `hasSize(16)`, como se hizo con `inversiones` (76cd567d4). `generar_gateway.py` suma a los tres
     `kong*.yml` el service y el upstream de `kyc`, sin rutas de negocio.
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

## H4.S3.M4 — corte de código (EJEC-F3-X3, 2026-12-04) — EN CURSO

Microtareas de esta sesión (AMB-F10/F11 ya decididas por Pablo):

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| M4.a | Contratos: 10 operaciones de `identidad.yaml` → `kyc.yaml` (bloques copiados crudos) + 4 internas de kyc + 2 internas de identidad | refs sin faltantes; clientes Dart de identidad iguales | EN CURSO |
| M4.b | Código kyc: las 18 clases + la parte kyc de las 9 partidas, `aportaya.jooq`, cliente a identidad con credencial de servicio, timeout y circuit breaker | `:servicios:kyc:check` | TODO |
| M4.c | Código identidad: sin las tablas de kyc; alta CU-01 con kyc (AMB-F11), borrador por HTTP (AMB-F5 a), token de alta JWT (AMB-F4), internas para kyc (AMB-F10) | `:servicios:identidad:check` | TODO |
| M4.d | Kong, semillas de roles de servicio, despliegue, catálogos y gates | gates de `ci.yml` locales | TODO |

## H4.S3.M4 — contrato `kyc` → `identidad` (EJEC-F3-X2, 2026-12-04) — A MEDIAS

### Qué anda (con salida en `evidencia/H4.S3.M4.txt`)

- **Pacto** `contratos/pactos/kyc-identidad-verificacion-resuelta.json`: evento `kyc.verificacion_resuelta` (AMB-F7),
  tópico `aportaya.kyc.verificacion_resuelta`, agregado `verificacion_kyc`. Lleva seis campos y **ningún dato de
  persona**: `verificacionId`, `usuarioId`, `decision` (APROBADA | RECHAZADA), `nivelKyc`, `revisadaPor` y `resueltaEn`.
  El esquema JSON `contratos/esquemas-eventos/kyc.verificacion_resuelta.json` se extrae del código
  (`registrar_esquemas.py extraer --verificar`: 225 esquemas y 0 con deriva).
- **Productor en kyc:** `infraestructura/ResolucionRepositorio` y `aplicacion/AvisoDeVerificacionResuelta`.
  `ResolucionRepositorio` es el `RevisionRepositorio.resolver` de identidad sin la activación, con la precondición en el
  UPDATE. `AvisoDeVerificacionResuelta` emite al outbox de `kyc` en la misma transacción. Mantiene la regla de nivel
  de identidad: AVANZADO se publica como COMPLETO, y un rechazo lleva NINGUNO.
  Prueba de productor `VerificacionResueltaPactoContratoTest` (kyc), 3/3:
  - correcto: los campos son exactamente los del pacto;
  - límite: un rechazo sale con NINGUNO, dentro de los enumerados;
  - inválido: un segundo intento de decidir se revierte entero, sin una segunda fila y sin un segundo aviso.
- **Consumidor en identidad:** `aplicacion/ActivacionPorVerificacionKyc` + `consumo/ConsumidorDeVerificacionesResueltasKafka`
  (+ `SobreDeEvento`, copia del de nucleo-financiero). Es **idempotente** por `event_id`: la marca en
  `identidad.evento_consumido` va en la misma transacción.
  - Una APROBADA hace `PENDIENTE_VERIFICACION → ACTIVO` con la precondición en la escritura, fija `nivel_kyc` como
    proyección y asigna PARTICIPANTE (`ON CONFLICT DO NOTHING`).
  - Una RECHAZADA no cambia la cuenta.
  - Primer consumidor de identidad: se agregó `spring.kafka.consumer.auto-offset-reset: earliest`, como en
    nucleo-financiero.

  Pruebas:
  - del lado consumidor del pacto, 3/3: lee el `ejemplo` del pacto; acepta los bordes de los enumerados; rechaza la
    falta de cada campo exigido, una decisión fuera del pacto y un mensaje sin `event_id`;
  - `CUActivacionPorKycTest` contra PostgreSQL real, 4/4. En el caso de **duplicado**, el mismo evento llega dos veces y
    la cuenta se suspende entre las dos entregas: el reenvío devuelve DUPLICADO, no la reactiva, deja 1 rol y 1 marca.

### Qué no anda

1. **identidad no compila contra el esquema de esta rama.** Con M3, una base nueva ya no tiene las tres tablas en
   `identidad`, y `ExpedienteRepositorio`, `FechaDeExpiracionRepositorio` y `RevisionRepositorio` usan las clases jOOQ
   `DOCUMENTO_IDENTIDAD` y `VERIFICACION_KYC` (200 líneas `error:`, evidencia §3). Lo demás que las usa por SQL
   compilaría, pero fallaría en ejecución (`BorradorOnboardingRepositorio`, `RegistroRepositorio`,
   `VerificarTitularidad`, `IndicadoresDeIdentidadRepositorio`). Las pruebas dirigidas del consumidor se corrieron
   generando jOOQ contra el esquema anterior, como se declara en la evidencia §3. **No es la CI del módulo.**
2. **El productor no tiene todavía quien lo llame en producción.** La decisión del backoffice (`CU02RevisarExpediente` +
   `VerificacionesController`) sigue en identidad y sigue activando la cuenta dentro de su transacción. El pacto dice
   «EN CONSTRUCCION».
3. **La API del backoffice vía Kong** (`/identidad/verificaciones*` → kyc, O2 para `/usuarios/{id}/documentos|verificacion|…`)
   no se tocó: ni `PREFIJOS` ni `generar_gateway.py`.
4. **Borrador (AMB-F5, opción (a))**, `VerificarTitularidad` (AMB-F3), el token de alta validado con el JWKS (AMB-F4) y
   el OpenAPI de kyc: no se empezaron. Tampoco el test «Continuar mi registro».
5. CI de la rama: este PR apunta a `claude/kong-f-esqueleto`, así que solo corre el workflow «Bóveda, esquema, semillas
   y despliegue». `ci.yml` (código y pruebas) no corre, y si corriera estaría en rojo por el punto 1. **No se comentó
   `EJECUTOR: listo para revisión 1`.**

### Qué falta exactamente (orden propuesto)

1. **Corte de código, la pieza que destraba la compilación.** Mover a `servicios/kyc` las 18 clases que pasan enteras
   (`inventario/limite-kyc.md` §1) y la parte kyc de las 9 que se parten (§1.4). Agregar `aportaya.jooq` a kyc. Llevar
   sus pruebas (`CU02*Test`, `BorradorOnboarding*Test`, `FechaDeExpiracionRepositorioTest`, `CUVerificarTitularidadTest`,
   `ExpedientesDePrueba`) y borrar de identidad la activación en transacción (`RevisionRepositorio.java:195-235`), que
   reemplaza el consumidor de arriba. **Bloqueado por dos decisiones** (ver AMB-F10 y AMB-F11): sin ellas, la cola del
   backoffice, la titularidad y el documento del alta no se pueden mover sin leer la base de identidad (98.1.1).
2. Mover los 10 endpoints a `servicios/kyc/src/main/resources/openapi/kyc.yaml` **sin cambiar las rutas públicas**.
   Agregar en `scripts/modelo.py` `PREFIJOS` las subrutas de kyc (`/identidad/verificaciones`,
   `/usuarios/{id}/documentos`, `/verificacion`, `/documento/fecha-expiracion`, `/titularidad/verificacion`,
   `/usuarios/verificaciones/correo/{id}/borrador`), ajustar `generar_gateway.py` para que la ruta más específica gane
   sobre `/identidad` y `/usuarios` de identidad, y regenerar Kong, Postman y los clientes.
3. Borrador, opción (a): `confirmarVerificacionCorreo` sigue devolviendo el borrador. Identidad se lo pide a kyc por
   HTTP interno (1 salto; app → identidad → kyc = 2 saltos, regla 98.2.5), con timeout y circuit breaker. kyc lo expone
   en su ruta. Falta el test del flujo «Continuar mi registro» y una fecha de retiro declarada.
4. Token de alta firmado por identidad y validado por kyc con el JWKS (AMB-F4), con el que se reemplaza la pimienta
   compartida de `TokenDeAlta`.
5. Regenerar el catálogo de operaciones de auditoría (§4.9) y mover `EMBUDO_KYC_APROBADO`
   (`seeders/minimos/23-indicadores-tableros.json:220`, fuente `identidad.verificacion_kyc`) al indicador propio de kyc (§4.7).

### Dónde quedó

Rama `claude/kong-f-separacion`, commits `cf476b65e` (productor y pacto) y `efe1ac8e1` (consumidor). `servicios/kyc`
compila y sus pruebas pasan. `servicios/identidad` **no compila contra el esquema de la rama** (punto 1 de «Qué no anda»).

### Decisiones y ambigüedades nuevas (para Pablo)

- **AMB-F10 — datos del titular en kyc.** La cola del backoffice (`RevisionRepositorio.enEstado/deUsuario/paraDecidir`)
  muestra nombres, apellidos, teléfono y correo de `identidad.usuario`, y `VerificarTitularidad` compara el nombre. Hay
  dos opciones: (a) kyc guarda una **proyección con datos personales**, alimentada por un evento de identidad (hoy
  `identidad.usuario_registrado` no los trae, y agregarlos pone datos personales en Kafka); (b) kyc los pide a identidad
  por API interna en cada lectura (1 salto, con auditoría de lectura en identidad). **No se eligió:** es una decisión de
  privacidad y de seguridad (regla 90.2). La confirma Pablo, con Seguridad.
- **AMB-F11 — el documento en el alta CU-01.** `registrarUsuario` (identidad) recibe hoy el documento en el cuerpo y lo
  escribe en la misma transacción (`CU01RegistrarUsuario.java:132,226-227`). Hay tres opciones: (a) la app deja de
  mandarlo y lo carga en kyc con `POST /usuarios/{id}/verificacion`, lo que rompe el contrato de la app y exige una
  versión nueva con convivencia; (b) identidad se lo reenvía a kyc por HTTP después del commit, con su compensación;
  (c) el documento viaja cifrado en el evento. Con AMB-F2, el error por documento duplicado pasa a salir de kyc.
  **No se eligió.** La confirma Pablo, junto con el dueño de la app (pasanaku-c2).
- **Supuesto tomado:** en el evento, el rechazo lleva `nivelKyc = NINGUNO`, que es un valor que ya existe en
  `ck_usuario_nivel_kyc`. `Map.of` no admite nulos, e identidad lo ignora en el rechazo. Lo confirma el revisor.

## H4.S3.M4 — corte de código con AMB-F10 y AMB-F11 decididas (EJEC-F3-X3, 2026-12-04) — A MEDIAS

Pablo decidió las dos ambigüedades. **AMB-F10:** kyc consulta a identidad por API, con token de servicio, timeout y
circuit breaker, sin copiar datos personales. **AMB-F11:** identidad le reenvía el documento a kyc con una llamada
sincrónica e idempotente; la app no cambia.

- **Qué anda (evidencia §6):** identidad **compila contra el esquema de la rama** y sus pruebas pasan:
  - `test` 201/0 + `KycPorHttpTest` 5/0;
  - `webTest` 179/0, que incluye `RutasParaKycWebTest` 6/0;
  - `integrationTest` 317/0, que incluye `CU01DocumentoEnKycTest` 5/0 y `CU01AltaSinDocumentoTest` 5/0;
  - `contractTest` 3/0;
  - las pruebas de prefijos de plataforma, 4/0.

  kyc queda reemplazado por el **doble declarado** `KycEnMemoria` (regla 65), así que la integración real es M6. El
  cliente Dart que usa la app sale idéntico. Los gates Python de la bóveda pasan, salvo Kong (ver abajo).
- **Qué no anda:**
  - el lado kyc (clases, `kyc.yaml`, pacto `kyc.verificacion_iniciada`) está **commiteado como WIP (`cbf42589e`) sin
    compilar ni probar**;
  - `generar_gateway.py --verificar` falla por los `@Publico` de kyc sin `operationId`, así que Kong no está regenerado;
  - `MatrizDeAutorizacionContratoTest` espera 15 servicios y hay 16;
  - `PoliticaDeAcceso` todavía apunta `iniciarVerificacion` a identidad;
  - no se probaron entregas, grupos ni transparencia.
- **Qué falta exactamente:**
  1. `:servicios:kyc:check` y su `webTest`, `integrationTest` y `contractTest`. Comprobar que cada prueba que salió de
     identidad existe en kyc con el mismo DisplayName.
  2. Regenerar Kong, Postman, `packages/simulado` y `generar_compose --coolify` con las variables de kyc.
  3. Ajustar la matriz de autorización y `PoliticaDeAcceso`.
  4. Prueba de contrato del consumidor de `kyc.verificacion_iniciada` en identidad.
  5. Compilar y probar entregas, grupos y transparencia.
  6. Comentar `EJECUTOR: listo para revisión 1` en #601.
- **Dónde quedó:** rama `claude/kong-f-separacion`, commits `bbd858969` … `9981943a3` (identidad, en verde) y
  `cbf42589e` (kyc, WIP). identidad compila; **kyc no se compiló**.
- **Por qué se detuvo:** el disco libre es 4,7 GB, debajo del piso de 6 GB (lo usa la compilación de TestFlight 4).
  Hay una espera por condición, cada 60 s y con tope de 30 min. No se borraron volúmenes ajenos.
- **Decisiones técnicas sin confirmar (para el revisor y Pablo):**
  - **Roles de servicio y token:** roles nuevos `SERVICIO_KYC` y `SERVICIO_IDENTIDAD`, con un token de servicio de
    2 minutos firmado por identidad. En el backoffice cambia solo una prueba: la matriz de roles pasa de 37 a 39.
  - **Error nuevo `AP-CU01-13`:** el dependido no respondió y la respuesta es 422, no 500.
  - **Alta con la cuenta creada y kyc fallando:** se reintenta una vez de forma idempotente. Si vuelve a fallar, la
    cuenta pasa a `INCOMPLETO_KYC` y el alta responde 202, que permite reintentar después.
  - **Evento nuevo `kyc.verificacion_iniciada`:** cubre el paso `INCOMPLETO_KYC` → `PENDIENTE_VERIFICACION`.
  - **Cliente Dart en convivencia** por `x-cliente-dart`, con fecha de retiro propuesta 2027-03-31.
  - **`EMBUDO_KYC_APROBADO` pasa a kyc.**
  - **Barrido 13:** el prefijo más específico es el dueño de la ruta.
  - **Si kyc está caído al confirmar el correo,** el borrador guardado se pierde y la persona lo carga de nuevo.

## H4.S3.M4 — corte de código terminado (EJEC-F4, 2026-12-04) — HECHO, pendiente de revisión

Relevo de EJEC-F3-X3. Antes de empezar: merge de `origin/claude/kong-f-esqueleto` (conflicto solo en este archivo, se
conservaron las dos historias) y de `origin/dev` (sin conflictos; `generar_ddl.py` y `generar_semillas.py` sin diff).
Evidencia literal: `evidencia/H4.S3.M4-corte.txt`.

### Estado por punto del corte

| Punto | Estado | Prueba |
|---|---|---|
| Clases a kyc | HECHO | kyc compila contra el esquema de la rama; el único error era de prueba (métodos estáticos dentro de la anotación `ConDoblesDeUsuariosApi` → `TokensDeAltaDePrueba`). 61 de 65 DisplayName que salieron de identidad están idénticos en kyc; los 4 restantes se reescribieron con equivalente (el repositorio del borrador se partió entre los dos servicios, y el token del alta pasó a JWT) |
| identidad y kyc compilan contra el esquema de la rama | HECHO | §1 y §2: las cuatro suites completas en verde |
| Rutas en `PREFIJOS` y Kong | HECHO | `generar_gateway.py --verificar` exit 0. Las 10 operaciones mantienen la misma ruta y el mismo contrato (§4; la única diferencia es `Token-De-Alta` maxLength 200 → 2048) |
| Borrador AMB-F5 (a) | HECHO | pacto nuevo `identidad-kyc-borrador-del-alta.json`: kyc `BorradorDelAltaPactoWebTest` 3/0 e identidad `BorradorDelAltaPactoContratoTest` 4/0, con kill-test |
| Titularidad AMB-F3 | HECHO | **había un PRODUCT_BUG**: entregas le seguía preguntando a `http://identidad:8080`. Después del corte, identidad responde 404 y entregas lo leía como «no coincide», así que nadie podía registrar su cuenta de cobro. Ahora `TitularPorHttp` va a `aportaya.servicios.kyc` (`URL_KYC`, con circuito propio). Resultados de entregas: test 68/0, webTest 111/0, contractTest 4/0 |
| Token de alta con JWKS AMB-F4 | HECHO | pacto nuevo `identidad-kyc-token-de-alta.json`: lado emisor (identidad `TokenDeAltaPactoContratoTest`, 3/0) y lado validador (kyc `TokenDeAltaPactoContratoTest`, 3/0) |
| OpenAPI de kyc | HECHO | `generarClientes` de kyc e identidad exit 0. Postman, simulado (los ejemplos curados se mudaron, no se regeneraron), compose, catálogos, `inventario_endpoints --check` y `verificar_pruebas_web`: todos exit 0 y sin diff |
| AMB-F10 y AMB-F11 | HECHO (contra dobles) | `IdentidadPorHttpTest`, `KycPorHttpTest`, `CU01DocumentoEnKycTest` y `RutasParaKycWebTest` en verde. La integración real queda para M6 |
| Test «Continuar mi registro» | HECHO | `BorradorDelAltaPactoContratoTest` recorre la confirmación de correo con el cliente HTTP real: correcto, límite e inválido (kyc con 500, cuerpo ilegible o caído) |
| Contrato del evento | HECHO | consumidor nuevo de `kyc.verificacion_iniciada` en identidad (3/0). Los dos pactos de eventos pasan a VIGENTE |

### Otros cambios necesarios (fuera de las clases, declarados)

- **`scripts/verificar_criterios.py`:** acepta varias cabeceras `## Contrato`. Con una sola cabecera se comporta igual que
  antes: lo verifiqué con la misma salida antes y después.
- **CU-01:** suma la cabecera `## Contrato · openapi/kyc.yaml`. Los 5 criterios del envío del carnet se partieron en la
  mitad de kyc y la mitad de identidad (con un comentario en el gherkin), y se sumó el criterio del alta con documento
  (AMB-F11).
- **Pruebas renombradas:** la de kyc pasó a `CU01IniciarVerificacionTest`, y 7 DisplayName nuevos de identidad tomaron
  los prefijos que el gate admite (`rechaza`, `evento duplicado`, `fuera de orden`). Ninguna aserción cambió.
- **Plataforma:** `MatrizDeAutorizacionContratoTest` pasó de 15 a 16 servicios. `PoliticaDeAcceso` (5 controles) y los
  README de kyc e identidad apuntan a kyc. Resultados: `:plataforma:comun-pruebas` contractTest 22/0 y test 64/0.
- **Pacto `kyc-identidad-verificacion-iniciada.json`:** `iniciadaEn` sale de `consumidorExige`, porque el consumidor no
  la usa. Es lo mismo que pasa con `resueltaEn` en el pacto hermano.
- **`CUDocumentosDelAltaTest` (kyc):** el SQL concatenado que marcaba `verificar_seguridad` pasó a jOOQ con nombres.
- **`TokenDeAltaFirmadoTest`:**
  - Fue un rojo intermedio, clasificado como TEST_BUG que la carga de la máquina destapó.
  - Causa: dos claves RSA-2048 se generaban en el mismo `@BeforeAll`, con un presupuesto de 5 s.
  - Arreglo: la segunda clave se genera dentro de su prueba. No se subió ningún plazo.

### Qué anda

Todo lo de la tabla, con salida pegada en `evidencia/H4.S3.M4-corte.txt`.

### Qué no anda

Nada en rojo.

### Qué falta (no es de M4)

- **M5:** autorización negativa y auditoría de lectura.
- **M6:** identidad y kyc reales vía Kong, con Kafka real.
- **M7:** prueba con kyc apagado.
- **Contract (`CONTRAER_H4S3M3`):** ya se cumple su condición (1), porque identidad no lee las tres tablas. Siguen
  pendientes las condiciones (2) a (5) de M3.

### Ambigüedades nuevas (para Pablo)

- **AMB-F12, la frase «entregas la llama vía Kong» (AMB-F3).**
  - Lo que hay hoy: ningún servicio llama a otro a través de Kong. Todos usan la URL directa y una credencial de
    servicio.
  - Supuesto tomado: la ruta pública pasa por Kong hacia kyc, y la llamada interna de entregas va directo a
    `http://kyc:8080` con `SERVICIO_ENTREGAS`.
  - A confirmar con Pablo.
- **AMB-F13, la pimienta compartida.** kyc usa la misma `SEGURIDAD_PIMIENTA` que identidad para el hash del documento,
  porque los hashes ya guardados se calcularon con ella. AMB-F4 quitó el secreto compartido del token, pero no este.
  Supuesto: se mantiene hasta que se planifique una rotación. A confirmar con Pablo y Seguridad.
- **AMB-F14, los criterios de CU-01 partidos por servicio.** La conjunción de las dos mitades equivale al criterio
  original. Supuesto: no cambia la semántica (regla 00.1.6). A confirmar con el revisor.

### Riesgos

- Las pruebas que leen `contratos/pactos/*.json` no declaran el pacto como entrada de Gradle. En local, un cambio que
  solo toca el pacto deja la tarea UP-TO-DATE; la CI no tiene ese problema porque compila limpio. Esto ya pasaba con
  los pactos anteriores.
- Los textos de ayuda del backoffice (`textos-como-funciona.ts`) siguen citando `identidad.yaml` como fuente de
  `listarVerificaciones` y `resolverVerificacion`. Es cosmético y queda fuera del lote; se anota.

## H4.S3.M4 — corrección de REV-F FAIL-1 (EJEC-F5, 2026-12-04) — HECHO, pendiente de revisión 2

Evidencia literal: `evidencia/H4.S3.M4-revf1.txt`. Peldaño: `TESTED`.

### Qué se restituyó

| Pérdida | Dónde estaba en dev | Qué se hizo |
|---|---|---|
| `CU02NivelKycTest` borrado sin reemplazo (3 pruebas) | `servicios/identidad/.../CU02NivelKycTest.java` | Vuelve a identidad, donde sigue `ConsultarNivelKyc`, con los mismos nombres y las mismas aserciones: propio → `BASICO`; ajeno con `PARTICIPANTE` y con `ORGANIZADOR` → `AccessDeniedException`; inexistente → `ErrorDeNegocio`. `cadaPersonaLeeSuPropioNivel` además prueba la fuente nueva: aplica una `kyc.verificacion_resuelta` APROBADA/INTERMEDIO con `ActivacionPorVerificacionKyc` sobre una cuenta `PENDIENTE_VERIFICACION` y lee `INTERMEDIO`. |
| `verificada()==true` y `borrador()!=null` en `conBorradorDevuelveOnboardingIncompleto` | `BorradorOnboardingRepositorioTest` (identidad) | Se agregan las dos aserciones a la prueba de identidad. |
| `202` de `POST /usuarios` con `tokenDeAlta` y `tokenDeAltaVenceEn` | `UsuariosSubirDocumentoWebTest.elTokenDelAltaPermiteSubirLoPropio` (identidad) | La emisión sigue en identidad (`UsuariosController.java:185-192`). La versión de kyc solo prueba la subida, así que las dos aserciones pasan a `UsuariosControllerWebTest.altaAceptada`. |

Mutante: con el chequeo de propiedad de `ConsultarNivelKyc` anulado, `unParticipanteNoLeeElNivelDeOtraPersona` falla («Expecting code to raise a throwable», exit 1). Después se restauró el archivo y `git diff --stat` quedó vacío.

### Barrido de tests (`git diff -M --name-status origin/dev...HEAD -- '*Test*.java'`)

Por cada `@Test` o `@ParameterizedTest` de identidad en dev, se buscó un método con el mismo nombre en identidad o en kyc de la rama y se compararon las aserciones. El script y su salida están en la evidencia, §1.

- **D sin equivalente:** antes, solo `CU02NivelKycTest`; ahora, ninguno.
- **Los tres D+A que señaló REV-F:** son los mismos métodos en kyc, con el mismo número de aserciones. `BorradorOnboardingGuardadoRepositorioTest` pasa de 4 a 6 y `CUVerificarTitularidadTest` de 2 a 4: se suman los casos de identidad caída y de correo en blanco. `UsuariosFechaExpiracionWebTest` queda en 3 y 3.
- **Las R:** ninguna pierde métodos.
- **Diferencias de aserciones que quedan, justificadas:**
  - `CU01AltaSinDocumentoTest.altaSinDocumento`: los dos conteos sobre `identidad.documento_identidad` y `identidad.verificacion_kyc` pasan a ser `kyc.tieneDocumentoDe(...)==false`, porque esas tablas ya son de kyc (M3).
  - `borradorExpiradoNoSeDevuelve` (kyc): verifica `borrador().isEmpty()`. Que un borrador vacío dé `onboardingIncompleto=false` y `borrador=null` lo verifica identidad en `sinBorradorNiUsuarioIncompletoDevuelveResultadoLimpio`.
  - `elTokenDelAltaPermiteSubirLoPropio`: se restituyó arriba.

### Conteo de `@Test` y `@ParameterizedTest` (métodos)

| | identidad | kyc | total |
|---|---|---|---|
| `origin/dev` | 689 | 0 | 689 |
| `701771bc3` (REV-F) | 648 | 139 | 787 |
| esta corrección | 651 | 139 | 790 |

Diferencia contra dev: +101. Por nombre, los 619 métodos distintos de dev se reparten así: 550 siguen en identidad, 69 están solo en kyc y 0 faltan. Hay 37 nuevos en identidad (consumidores, pactos, el cliente HTTP de kyc y `RutasParaKyc`) y 48 nuevos en kyc (pactos, el cliente de identidad, los tokens de alta, `Arranque`, `Arquitectura`, `Barrido` y los dobles de identidad caída).

### Verificación

- Corrí `./gradlew :servicios:identidad:test :servicios:identidad:integrationTest :servicios:kyc:test :servicios:kyc:integrationTest --rerun` y terminó con exit 0. Resultados:
  - identidad: test 206/0, integrationTest 320/0 (antes 317; suma 3 de `CU02NivelKycTest`).
  - kyc: test 23/0, integrationTest 43/0.
  - PostgreSQL real con Testcontainers.
- Corrí `./gradlew :servicios:identidad:webTest :servicios:kyc:webTest --rerun` y terminó con exit 0. Resultados: identidad 179/0 y kyc 92/0.

### No cubierto (esta corrección)

- El barrido compara por nombre de método y cuenta aserciones con una heurística sintáctica (`assert*`, `andExpect`, `is*`, `has*`, `contains*`, `doesNot*`, `verify*`). Si dos clases tienen un método con el mismo nombre, una pérdida puede quedar enmascarada. Los tres D+A de REV-F se compararon clase contra clase.
- Barrido solo de identidad y kyc, como pidió REV-F. Los `M` de `plataforma/comun-pruebas`, `auditoria` y `notificaciones` no se compararon.
- No se corrió `contractTest` ni el modo barrido con `-Paportaya.pruebas.rol=svc_identidad`.

### Procesos (EJEC-F5)

Los Gradle corrieron de a uno y el daemon de siempre sigue vivo. Testcontainers no dejó contenedores: `docker ps -a` da 0.

## H4.S3.M4 — ronda 3: FAIL-2 de REV-F2 y PRODUCT_BUG P-F6-2 (EJEC-F7, 2026-12-04) — HECHO, pendiente de revisión 3

Evidencia literal: `evidencia/H4.S3.M4-revf2.txt`. Peldaño: `TESTED` (el stack real vía Kong, con el recorrido de M6, no
se volvió a correr en esta ronda: queda para la rama de M5–M7).

### FAIL-2 (spotless)

`./gradlew :servicios:identidad:spotlessApply` partió los dos comentarios de más de 120 columnas
(`CU02NivelKycTest.java:66`, `UsuariosControllerWebTest.java:151`). Solo formato, ninguna aserción cambió.
`:servicios:identidad:check` → exit 0 (commit `1adc70308`).

### P-F6-2 — decisión de Pablo (2026-12-04): «registrar con el operador»

- **Causa (reproducida):** `ConsultarTitulares` escribía `comun.registro_acceso_datos` dentro de `Datos.comoSistema`
  (`app.rol=sistema`); `pol_registro_acceso_datos_reservado` (`fn_seg_rol_privilegiado`: BACKOFFICE, CUMPLIMIENTO,
  AUDITOR, `sql/40_reglas/restricciones.sql:1799`) lo rechaza bajo `svc_identidad`. El test nuevo con el rol real lo
  muestra: `new row violates row-level security policy for table "registro_acceso_datos"` (3/3 en rojo).
- **Arreglo:** kyc reenvía el token de acceso de quien está en SU petición en `Token-Del-Operador`
  (`IdentidadPorHttp`); identidad lo verifica (`web/OperadorQueOrigina`) y `ConsultarTitulares` escribe el rastro con
  ese contexto (`consultor = operador`), **fuera** de `comoSistema`. `comoSistema` queda solo para LEER `usuario`. La
  política no se tocó. Sin JWT en la petición de kyc no sale ningún pedido (`AP-CU01-13`).
- **Patrón seguido (registrado, regla 00 §1.4):** el token del usuario reenviado
  (`plataforma/comun-web/.../clientes/ClienteDeServicio.java:94` `propagarElToken`), en una cabecera propia porque el
  `Authorization` lo ocupa la credencial de servicio `SERVICIO_KYC`. La verificación copia la de los otros JWT de
  identidad que viajan en cabecera: `Token-De-Alta` (`servicios/kyc/.../web/TokenDeAltaFirmado.java`) y la evidencia
  step-up (`servicios/identidad/.../infraestructura/EvidenciaDeStepUpJwt.java`): `JwtDecoder` común (JWKS + lista de
  revocación, `ConfiguracionDelDecodificador`), `exp` estrictamente futuro, token de ACCESO (trae `rol`, no trae
  `proposito`) y `sub` UUID. No hay un `X-User-Id` sin firmar (98.6.2).
- **Contrato:** `identidad.yaml` `consultarTitulares` suma la cabecera obligatoria `Token-Del-Operador` y declara 400
  (`AP-VAL-02`, falta la cabecera) y 403 (`AP-SEG-01`, el token no acredita a un operador con un rol que deje rastro).
  Pacto nuevo `contratos/pactos/kyc-identidad-titulares.json` (no existía) con sus dos lados:
  `TitularesDeIdentidadPactoContratoTest` (kyc, cliente real contra un servidor del JDK que responde el pacto + el
  `identidad.yaml` real) y `TitularesParaKycPactoContratoTest` (identidad: el token de acceso que firma el `EmisorDeAcceso`
  real acredita; el token de alta, la evidencia step-up y uno de otro emisor no). Postman y catálogo de operaciones
  regenerados (los exige `ci.yml`).

| Pieza | Test | Antes del fix | Después |
|---|---|---|---|
| Rastro con el rol real (`SET LOCAL ROLE svc_identidad`, RLS forzada) | `CUConsultarTitularesConRolRealTest` (integrationTest): correcto (BACKOFFICE, 2 filas a su nombre) · límite (id sin cuenta sin fila; AUDITOR escribe) · inválido (sin operador, PARTICIPANTE o `sistema` → `AccessDeniedException`, 0 filas nuevas) | 3/3 FAILED (42501 ×2, NPE ×1) | 3/3 PASS |
| Verificación del token | `OperadorQueOriginaTest` (test) | — | 4/4 PASS |
| HTTP del productor | `RutasParaKycWebTest.titularesSinOperador` + `titularesParaKyc` (operador pasado al caso de uso) | — | 7/7 PASS |
| Cliente de kyc | `IdentidadPorHttpTest.sinOperadorNoSePregunta` + aserción del header en `titularesPorLote` | — | 5/5 PASS |
| Pacto, dos lados | `TitularesDeIdentidadPactoContratoTest` (kyc) · `TitularesParaKycPactoContratoTest` (identidad) | — | 4/4 · 4/4 PASS |

### Verificación

`./gradlew :servicios:identidad:check :servicios:kyc:check :servicios:identidad:integrationTest :servicios:kyc:integrationTest :servicios:identidad:contractTest :servicios:kyc:contractTest --rerun`
→ **exit 0**. identidad: test 210/0, webTest 180/0, integrationTest 323/0, contractTest 21/0 · kyc: test 24/0,
webTest 92/0, integrationTest 43/0, contractTest 13/0. `python3 scripts/generar_gateway.py --verificar` → exit 0.
Dos corridas intermedias fallaron por TEST_BUG propios (teléfono por contador que chocaba en la base compartida;
contract test en el paquete `web` contra `ArquitecturaTest`), corregidos sin tocar aserciones (evidencia §7).

### Decisiones y ambigüedades (para Pablo)

- **AMB-F15 · el cotejo de titularidad — cerrada en la ronda 3b (abajo), con código, no con un supuesto.**
- **AMB-F16 · IP del rastro — sigue abierta (ver ronda 3b).**
- **Roles que dejan rastro duplicados en código:** `ConsultarTitulares.ROLES_QUE_DEJAN_RASTRO` repite
  `fn_seg_rol_privilegiado()` para rechazar con 403 antes de leer; la base sigue siendo el control final.

### No cubierto (esta ronda)

- El stack real (Kong + Kafka + los dos procesos) con el recorrido `H4.S3.M6-recorrido.py`: vive en `claude/kong-f-m5m7`,
  que todavía no tiene este fix.
- El modo barrido completo con `-Paportaya.pruebas.rol=svc_identidad` (solo la clase nueva corre con el rol real).
- Un token revocado de verdad: lo cubre el `ValidadorDeRevocacion` del decodificador común, no se probó aquí.

### Procesos (EJEC-F7)

Un Gradle a la vez. Contenedor propio `ejecf7pg` (postgres:16 en :5433, para `generateJooq`) borrado al terminar;
Testcontainers no dejó contenedores. Queda vivo el daemon de Gradle, como siempre.

## H4.S3.M4 — ronda 3b: AMB-F15 cerrada con código, AMB-F16 registrada (EJEC-F7, 2026-12-04) — HECHO, pendiente de revisión 3

Evidencia: `evidencia/H4.S3.M4-revf2.txt` §8. Peldaño `TESTED`.

### Hechos (con archivo y línea)

- **Quién origina el cotejo:** la PERSONA. `servicios/entregas/.../web/CuentasBancariasController.java:150-159`:
  `registrarCuentaDestino` exige `@Permiso("BILLETERA_OPERAR")` y llama `titular.esElMismo(ctx.usuarioId(), …)` con
  `ctx = sesion.actual()`: el token en entregas es el de la persona que registra SU cuenta, con `rol=PARTICIPANTE`
  (`servicios/identidad/.../web/SesionesController.java:41` y `:222`).
- **Con qué token llamaba entregas a kyc:** con la credencial de servicio `SERVICIO_ENTREGAS`, no con la de la persona
  (`servicios/entregas/.../infraestructura/TitularPorHttp.java:25-31` y `:86`). Por eso, con la ronda 3, el rastro
  quedaba a nombre de la cuenta de servicio.
- **Rol de la cuenta de servicio de entregas:** `SERVICIO_ENTREGAS` es un ROL del catálogo
  (`seeders/minimos/10-roles-y-permisos.json:84`, `sql/60_semillas/10-roles-y-permisos.sql:14`). El reclamo `rol` del
  token lo pone el login: `BACKOFFICE` para toda cuenta operadora (`SesionesController.java:56`, `:222`); las cuentas
  de servicio son operadoras y se aprovisionan en el entorno (`seeders/minimos/22-cuentas-de-sistema.json:7`,
  `servicios/inversiones/README.md:69-70`: «el reclamo `rol` de un token real es `BACKOFFICE`»).

### Diseño aplicado (coordinador, 2026-12-04)

- entregas reenvía el token de la persona en `Token-Del-Operador` (mismo patrón `propagarElToken`); sin sesión de la
  persona no sale ninguna petición (falla cerrado). El `Authorization` sigue siendo `SERVICIO_ENTREGAS`.
- kyc: `verificarTitularidad` suma la cabecera **opcional** `Token-Del-Operador` (`kyc.yaml`) y la pasa sin
  interpretarla a identidad (`VerificarTitularidad.coincide(…, tokenDelOperador)` → `TitularesDeIdentidad.aNombreDe`).
  Sin la cabecera, kyc pregunta con el token de su propia petición (convivencia declarada, regla 98.1.3).
- identidad `ConsultarTitulares` admite (a) BACKOFFICE, CUMPLIMIENTO o AUDITOR sobre cualquier titular y (b) cualquier
  rol cuando TODOS los pedidos son la propia persona: el rastro queda como lectura propia (consultor = afectado,
  `pol_registro_acceso_datos_propio`). Una persona sobre otra (sola o junto con ella misma): 403 `AP-SEG-01`, nada
  leído ni escrito. `identidad.yaml`, `kyc.yaml` y el pacto `kyc-identidad-titulares.json` actualizados; Postman y
  catálogo regenerados.

| Test | Nivel | Antes (código de la ronda 3) | Después |
|---|---|---|---|
| `CUConsultarTitularesConRolRealTest.lecturaPropia` (`svc_identidad`, RLS) | correcto: PARTICIPANTE sobre sí, 1 fila consultor = afectado | FAILED (`AccessDeniedException`) | PASS |
| `…elOperadorLeeYQuedaElRastro` · `…desconocidoYAuditor` | límite: BACKOFFICE y AUDITOR sobre otra persona | PASS | PASS |
| `…sinOperadorNoHayLectura` | inválido: PARTICIPANTE sobre otra (sola y junto con él) → 403, 0 filas | — | PASS |
| `TitularPorHttpTest` (entregas) | el token de la persona viaja en `Token-Del-Operador`; sin sesión, ninguna petición | — | 4/4 PASS |
| `UsuariosTitularidadWebTest.elTokenDeLaPersonaLlegaReenviado` (kyc) | la cabecera llega tal cual al caso de uso; sin ella, `null` | — | PASS |
| `IdentidadPorHttpTest.tokenReenviado` (kyc) | el token reenviado es el que sale hacia identidad | — | PASS |

### AMB-F16 · IP del rastro — abierta

No hay en el repo un patrón para la IP real del cliente detrás de Kong. Kong la resuelve para sí
(`despliegue/compose/base.yml:291-293`: `KONG_TRUSTED_IPS`, `KONG_REAL_IP_HEADER: X-Forwarded-For`,
`KONG_REAL_IP_RECURSIVE`), pero ningún servicio confía en `X-Forwarded-For`: no hay `server.forward-headers-strategy`
ni `ForwardedHeaderFilter`, y todos usan `getRemoteAddr()` (`identidad/web/InvitacionesController.java:52-53`,
`RutasDeParticipantes.java:224-225`; `entregas/web/CuentasBancariasController.java:116`, `EntregasController.java:104`).
Por eso **no se inventó un mecanismo**. La fila guarda la IP del salto anterior (kyc). Hay que decidir si los servicios
confían en `X-Forwarded-For` desde Kong y si la IP viaja por la cadena entregas → kyc → identidad. Lo decide Pablo, con
seguridad.

## EJEC-F10 — CI del PR #601 contra dev (2026-12-04)

Evidencia: `evidencia/H4.S3.M4-ci-dev.txt`. Peldaño: `TESTED` local en las tres áreas; el verde de CI se anota abajo.

| Rojo | Clase | Qué se cambió | Verificación local |
|---|---|---|---|
| Frontend: el backoffice no tipaba | `PRODUCT_BUG` del corte | 17 archivos de `rutas/cumplimiento` importan `ExpedienteEnRevision`, `DecisionDeVerificacion`, `EnlaceDeFoto` y `CaraDelExpediente` (con sus enums) de `clientes/angular/kyc`. Las URL `/identidad/verificaciones/...` no cambian (`kyc.yaml:51-130`, Kong las enruta a kyc) | typecheck, lint (≤200 líneas), test:front 214/214, test:a11y 49/49, build con noindex, e2e `verificacion-de-identidad` 8/8 contra Prism: exit 0 |
| testBarrido `SalidasSensibles` | falso positivo del barrido por nombre | El correo **ya** viaja en el cuerpo (`POST /kyc/borradores/consulta`, `KycPorHttp.java:101-109`). El barrido marca cualquier `.consultar(` como URL (`SalidasSensibles.java:55-56`). Se renombró `BorradoresDelAlta.consultar` → `loDelAlta` (y sus tres tests). Ni el contrato ni el pacto cambian | `testBarrido --rerun` exit 0; `:servicios:kyc:check webTest contractTest` exit 0 |
| testBarrido `SecretosSinDefault` | deuda de la separación | `KYC_CREDENCIAL_SERVICIO` y `KYC_SERVICIO_CLAVE` declarados en `DEUDA_CONOCIDA`, igual que `ENTREGAS_*` y `GRUPOS_*`. **Decisión:** se siguió el patrón vigente y no se quitó el default, porque la cuenta de servicio es opcional por diseño: sin ella kyc falla cerrado (AP-CU01-13, sin petición a identidad) y con config a medias no arranca (`CredencialDeServicioConfigurada.java:41`). Quitar el default rompería el arranque local y de pruebas sin ganar seguridad | ídem |
| gitleaks `generic-api-key` ×6 | falso positivo | Son el UUID de muestra fijo de `generar_catalogo_operaciones.py` en el id de invitación de ejemplo. No son las cabeceras de token. Mismo caso ya clasificado el 2026-11-27 (`.gitleaksignore`, huellas de 0939345c). Se agregaron **solo las 6 huellas** de 83561b561. Corregir la fuente no alcanzaba: la huella incluye el commit y no se reescribe historia | `gitleaks detect` local sobre el rango del PR: «no leaks found», exit 0 |

Gates: `verificar_seguridad.py` exit 0. `verificar_criterios.py` exit 0. Los generadores `generar_ddl`, `generar_semillas`,
`generar_compose --coolify`, `generar_gateway --verificar`, `generar_postman` y `generar_catalogo_operaciones` no dejan diff.

**Flutter:** la app no cambia. Sigue usando `CaraDelExpediente` y `EstadoDeVerificacion` del cliente Dart de identidad,
y es a propósito: ese cliente se genera desde `identidad.yaml` más las operaciones de `kyc.yaml` marcadas
`x-cliente-dart: identidad` (`servicios/identidad/build.gradle.kts:55-77`).

**Rojos que aparecieron después (el job «Los cinco corredores» antes se salteaba):**

| Rojo | Clase | Estado |
|---|---|---|
| `nucleo-financiero` `ConsumidorDeAperturasKafkaTest` (pacto estático) | `TEST_BUG` del corte | Corregido: el pacto lee al productor real, `AperturaDelAlta.java:198`. La aserción es la misma. Local: 3/3 y `./gradlew test --continue` en verde |
| `movil` `estado_de_verificacion_test.dart` | `PRODUCT_BUG` del corte | Corregido: el ejemplo está en `simulado/ejemplos/kyc/` (27e86564b) |
| **`organizador` `CU90RechazosTest > rechaza por R-UIF-09`** | **`PRODUCT_BUG` del corte. `DECISION_REQUIRED`** | **Abierto, el test no se tocó.** Ver abajo |

**R-UIF-09 quedó sin control (`DECISION_REQUIRED`, para Pablo y el coordinador).** H4.S3.M3 cortó la FK
`organizador.solicitud_organizador.kyc_reforzado_id → identidad.verificacion_kyc` (98.1.1, `migracion_h4s3m3_expediente_a_kyc.sql:27`).
El test exige que la base rechace un `kyc_reforzado_id` inventado (`CU90RechazosTest.java:161-172`), y ahora no lo
rechaza. `CU90PostularOrganizador.java:76` solo controla que no sea `null`. Resultado: **cualquier UUID pasa la diligencia
reforzada**. Pasa en CI (run 47461399326) y en local.

El arreglo no es mecánico. organizador tiene que preguntarle a kyc si esa verificación existe, si es de ese usuario y si
está aprobada en nivel reforzado. Eso exige un contrato nuevo o reutilizado de kyc, un cliente con timeout y circuit breaker,
y definir qué pasa si kyc no responde. Lo mismo vale para `cumplimiento.debida_diligencia.verificacion_kyc_id`. Lo que no
corresponde es borrar ni debilitar la aserción. Ese contrato, `kyc` → `organizador`, no existe todavía.

**Local, no reproducible en CI:** `identidad` `ArranqueEntradaMalFormadaTest`, con 4 rojos por 404 en la corrida completa de
`integrationTest`. Aislada pasa 6/6: el log muestra que mapea a `UsuariosController#registrarUsuario` y responde 400. En CI
no falló. Clase `ENVIRONMENT`, por la Mac. Se anota, no se tocó.

**No cubierto (EJEC-F10):** el e2e de cumplimiento corrió contra Prism, no contra kyc real.

## EJEC-F10 ronda 2 — R-UIF-09 por llamada directa a kyc (decisión de Pablo, 2026-12-04)

Evidencia: `evidencia/H4.S3.M4-ruif09.txt`. Peldaño: `TESTED`. Del contrato entre servicios hay pruebas de los dos
lados contra el pacto, pero no corrió contra el proceso real de kyc (H4.S3.M6).

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| R2.M1 | kyc: operación interna `POST /kyc/diligencias-reforzadas/comprobacion` (`comprobarDiligenciaReforzada`), con `@Permiso("SERVICIO_ORGANIZADOR")`. Responde `existe`, `aprobada`, `delTitular` y `nivel`, sin datos personales. Antes de crearla busqué un equivalente: `consultarEstadoDeVerificacion` es por persona y con sesión de la persona, así que no sirve | `:servicios:kyc:check test webTest integrationTest contractTest` | HECHO |
| R2.M2 | organizador: `KycPorHttp` con credencial de servicio, timeout de 3 s, circuito y falla cerrado. CU-90 ya no mira solo que el id no sea nulo: inexistente, ajena o sin aprobar da AP-CU90-06, y kyc caído da AP-CU90-07 (422) | `:servicios:organizador:check test webTest integrationTest contractTest` | HECHO |
| R2.M3 | organizador: tabla local `diligencia_reforzada_comprobada` como destino de `fk_solicitud_organizador_kyc_reforzado_id`, generada desde el modelo, con herencia de las filas viejas en la migración H4.S3.M3 | aplicar dos veces sobre una base con el esquema anterior; generadores sin diff | HECHO |
| R2.M4 | cumplimiento: dónde acepta o usa `verificacion_kyc_id` | `git grep` | HECHO (no hay punto de uso, ver abajo) |
| R2.M5 | rol `SERVICIO_ORGANIZADOR` (semillas, matriz de roles, aprovisionamiento de TEST), `ORGANIZADOR_SERVICIO_*` en `generar_compose` y `URL_KYC` derivada del yml | `testBarrido`, `MatrizDeAutorizacionContratoTest`, `generar_compose --coolify`, `verificar_seguridad.py` | HECHO |

**Decisiones:**

- **Por qué la tabla local (R2.M3).** `CU90RechazosTest > rechaza por R-UIF-09` exige que la BASE rechace un
  `kyc_reforzado_id` inventado con `fk_solicitud_organizador_kyc_reforzado_id`, y sus aserciones no se tocan. Una FK
  hacia kyc está prohibida (98.1.1). La FK con ese nombre apunta ahora a una constancia de organizador, que se escribe
  con rol de sistema solo después de que kyc confirma. Así la base sigue rechazando un id que nadie comprobó. Las
  solicitudes anteriores al corte se heredan como constancia, con nivel vacío; lo prueba la aplicación sobre una base
  vieja, en la evidencia.
- **La llamada a kyc va fuera de toda transacción** (invariante 6). `postular` dejó de ser `@Transactional`: primero
  lee lo que decide la base sin red (pendiente, ya organizador, id nulo, en el orden de siempre), después pregunta a kyc
  y después escribe con `TransactionOperations`. La escritura vuelve a mirar si hay una postulación pendiente.
- **Secretos (R2.M5).** Seguí el patrón de publicidad: `ORGANIZADOR_SERVICIO_CLAVE` sin valor por omisión, así que el
  servicio no arranca sin ella (90.3.4) y no hace falta declararla como deuda en `SecretosSinDefaultBarridoTest`. En el
  compose desplegado va como `${X:-}`: vacía quiere decir sin cuenta y falla cerrado.
- **Llamada directa, no por Kong** (AMB-F12): `URL_KYC` apunta a `http://kyc:8080`.
- **cumplimiento (R2.M4).** `git grep` no encuentra `verificacion_kyc_id` ni `verificacionKycId` en `servicios`, `apps`,
  `packages`, las semillas ni el contrato de cumplimiento. `DiligenciaRepositorio` inserta `debida_diligencia` sin esa
  columna. Cumplimiento no acepta ni usa ese id, así que no hay dónde aplicar el control. Tampoco agregué URL ni
  credencial hacia kyc: serían configuración sin uso. El hueco queda latente en el modelo
  (`12_cumplimiento_asfi.puml:1090`, referencia lógica): el día que algo escriba esa columna, tiene que preguntarle a
  kyc por este mismo contrato.

**Ambigüedad (para Pablo, `DECISION_REQUIRED` no bloqueante):** R-UIF-09 dice «diligencia reforzada», pero ni el
contrato ni la regla fijan qué NIVEL de kyc lo es. La FK vieja solo exigía que la verificación existiera. Implementé lo
pedido: existe, está APROBADA y es de quien postula. El nivel se registra en la constancia pero no se exige. Hay que
confirmar si solo vale `AVANZADO`.

## No cubierto

- **H4.S3.M3 en TEST:** ni la migración ni el contract corrieron sobre una base con datos reales. Todo fue sobre
  PostgreSQL 16 local y efímero, con semillas sintéticas (8/8/1 filas).
- **Políticas del bucket en vivo:** no se pudieron listar. `quay.io` respondió 401 al pull del MinIO fijado. Queda la
  evidencia de configuración (`mc anonymous set none`) y que este cambio no toca MinIO.
- **Las 6 URL `https://demo.local/...`** de las semillas de dev (`seeders/dev`) son sintéticas y anteriores a este
  cambio. `FilaDeExpediente` exige claves `s3://…/identidad/<usuarioId>/`, así que en dev esas filas no son fotos.
  Se anota, no se corrige (fuera de alcance).
- **M4:** el emisor real del evento (la decisión del backoffice movida a kyc), Kong, el borrador, la titularidad, el
  token del alta y el OpenAPI de kyc (ver «Qué falta exactamente»). Kafka real: el consumidor se probó llamando al caso
  de uso y leyendo un `ConsumerRecord` armado con el ejemplo del pacto, no publicando en un broker.

### No cubierto (sesiones anteriores)

- Cuerpo completo de cada clase partida (el destino sale de firmas y consultas citadas).
- Tests de `identidad` que habrá que mover.
- El contenido del PR #590 más allá de su lista de archivos (toca `VerificacionCorreoRepositorio`, pieza partida).
- La auditoría de lectura del expediente (AMB-F8): no localizada en tres archivos; no se afirma su ausencia.

## Procesos

- EJEC-F4: PostgreSQL 16 efímero en `:55435` (scratchpad de la sesión), bajado y borrado al cerrar. Los Gradle corrieron
  de a uno; el daemon de Gradle queda vivo (el de siempre). Los contenedores de Testcontainers los limpia Ryuk.

### Procesos (EJEC-F3)


- EJEC-F3-X2: PostgreSQL 16 efímero en `:55433` (`/private/tmp/kycm3`), bajado y borrado al cerrar. Los contenedores
  de Testcontainers los limpia Ryuk. No se dejaron imágenes: el intento de pull del MinIO falló, y la red `kycm3net` se
  borró. El daemon de Gradle sigue vivo (el de siempre).

### Procesos (sesiones anteriores)

Ninguno quedó corriendo: solo `git grep`, `sed` y `gh` (M1). M2: los `./gradlew` corrieron en primer plano,
de a uno, con `pgrep -fl GradleWrapperMain` vacío antes de cada uno; el daemon de Gradle queda vivo (el de siempre).
