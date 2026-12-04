# Entregas — Lote F (servicio `kyc`, sale de `identidad`)

> **AVANCE: 3 / 7 — 42,9 %** de H4.S3. H4.S3.M1, H4.S3.M2 y H4.S3.M3 HECHO. **H4.S3.M4 A MEDIAS** (corte de código en curso,
> EJEC-F4). M5, M6 y M7 en TODO.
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
| H4.S3.M4 | Contrato `kyc`→`identidad` + API del backoffice + corte de código — EJEC-F3-X2, PR #601 | A MEDIAS | productor `:servicios:kyc:contractTest` 3/3 · consumidor `:servicios:identidad:contractTest` 3/3 · caso de uso con duplicado `:servicios:identidad:integrationTest` 4/4 (el mismo evento dos veces → una activación) · **falta el corte de código** (identidad no compila contra el esquema de M3) y la convivencia de la API vía Kong | `evidencia/H4.S3.M4.txt` | TESTED (solo el contrato); el resto WRITTEN/UNKNOWN |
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

- EJEC-F3-X2: PostgreSQL 16 efímero en `:55433` (`/private/tmp/kycm3`), bajado y borrado al cerrar. Los contenedores
  de Testcontainers los limpia Ryuk. No se dejaron imágenes: el intento de pull del MinIO falló, y la red `kycm3net` se
  borró. El daemon de Gradle sigue vivo (el de siempre).

### Procesos (sesiones anteriores)

Ninguno quedó corriendo: solo `git grep`, `sed` y `gh` (M1). M2: los `./gradlew` corrieron en primer plano,
de a uno, con `pgrep -fl GradleWrapperMain` vacío antes de cada uno; el daemon de Gradle queda vivo (el de siempre).
