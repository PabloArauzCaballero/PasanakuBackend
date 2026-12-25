# H4.S3.M1 — Límite exacto de `kyc` (sale de `identidad`)

- Lote F · EJEC-F1 · 2026-12-03 · base `origin/dev` @ `c18e6901f` · rama `claude/kong-f-limite-kyc`
- **Peldaño: `DISCOVERED`** (regla 30). Es análisis: no se creó `servicios/kyc` ni se tocó código, esquema, Gradle o Docker.
- Evidencia: [`evidencia/H4.S3.M1.txt`](../evidencia/H4.S3.M1.txt) — salida literal de los `git grep` de **cada** clase,
  tabla, endpoint, FK y llamada citada acá (secciones §1 a §12 del archivo).
- Fuente de verdad del esquema (declarada en `sql/README.md:4-5`): `docs/entidades/*.puml` + `docs/Restricciones.md`, y
  `scripts/generar_ddl.py` para lo que está fuera del modelo (`borrador_onboarding`, `generar_ddl.py:1585`). Todo `sql/` es
  generado.
- Endpoints: `servicios/identidad/src/main/resources/openapi/identidad.yaml` (línea del `operationId` entre paréntesis).
- Rutas de clase abreviadas: `A/` = `servicios/identidad/src/main/java/bo/aportaya/identidad/`.

## 0. Resumen

| Destino | Clases | Tablas | Endpoints |
|---|---|---|---|
| **`kyc`** (pasan enteras) | 18 | 3: `documento_identidad`, `verificacion_kyc`, `borrador_onboarding` | 10 |
| **se parten** (una parte a cada lado) | 9 | — | 1 (`registrarUsuario`: el documento del cuerpo) |
| **`identidad`** (se quedan, verificadas por grep) | 34 de las 40 listadas en §2 de la evidencia (las otras 6 son de las 9 partidas) | el resto del esquema `identidad` | `consultarNivelKyc` (como proyección), correo, perfil, sesiones, roles, JWKS, step-up |

Hoy **solo `identidad` toca las tres tablas** (evidencia §4: 10 archivos, todos en `servicios/identidad`). El expediente
**no emite ningún evento** (§11, `exit=1`): la aprobación habilita la cuenta dentro de la **misma transacción**
(`RevisionRepositorio.java:195-235`, §5). Ese es el corte principal que hay que volver contrato.

## 1. Piezas que pasan a `kyc`

### 1.1 Expediente y fotos (CU-02)

| Clase (ruta) | Tablas (fuente de verdad) | Endpoints (OpenAPI) | Eventos | Destino y motivo |
|---|---|---|---|---|
| `A/web/VerificacionesController.java` | vía `CU02RevisarExpediente` | `GET /identidad/verificaciones` (556) · `GET …/{verificacionId}/fotos/{cara}` (578) · `GET …/fotos/{cara}/contenido` (603) · `POST …/{verificacionId}/decision` (635) — los cuatro con `@Permiso("VERIFICACION_RESOLVER")` (`:51,64,83,100`) | ninguno | **kyc** — es la API del backoffice de revisión humana (§5). Ojo: hoy **hereda** de `RutasDeContactoEnGrupo` → `RutasDeParticipantes implements IdentidadApi` (§8): la herencia se corta, no se mueve |
| `A/aplicacion/CU02RevisarExpediente.java` | `verificacion_kyc`, `documento_identidad` (vía `RevisionRepositorio`) | los cuatro de arriba | ninguno | **kyc** — cola, foto, contenido y decisión. Lee MinIO (`:71` `almacen.leer`, `:78` `almacen.urlTemporal`) |
| `A/infraestructura/RevisionRepositorio.java` | lee `verificacion_kyc`, `documento_identidad`, `usuario` (nombre, contacto); **escribe** `identidad.usuario` (`:207`) y `identidad.asignacion_rol` (`:225`) al aprobar | — | ninguno | **se parte** — consultas y `resolver` a **kyc**; `activarAlUsuarioDe` y `asignarRolBaseAlUsuarioDe` se vuelven el **consumidor en identidad** del evento de §4 |
| `A/infraestructura/FilaDeExpediente.java` | `documento_identidad`, `verificacion_kyc`, `usuario` | — | — | **kyc** — mapeo de la fila; valida que la clave apunte a `identidad/<usuarioId>/` (`:38`) |
| `A/dominio/ExpedienteDeIdentidad.java` | — | modelo `ExpedienteEnRevision` | — | **kyc** — lo que ve quien revisa |
| `A/aplicacion/CU02GuardarFotoDelExpediente.java` | — (delega) | `POST /usuarios/{usuarioId}/documentos` (667) | ninguno | **kyc** — escribe el objeto en MinIO (`:44-47`) |
| `A/aplicacion/AnotarFotoEnExpediente.java` | `documento_identidad.url_anverso/url_reverso/hash_archivo`, `verificacion_kyc.url_selfie/url_perfil_*` | idem | ninguno | **kyc** |
| `A/infraestructura/ExpedienteRepositorio.java` | idem (`:23-44,69`) | idem | — | **kyc** |
| `A/web/TitularDelExpediente.java` | — | idem (control de titularidad de la foto) | — | **kyc** — pero depende de `TokenDeAlta` (ver 1.4) |
| `A/aplicacion/CU02IniciarVerificacion.java` | `documento_identidad`, `verificacion_kyc` (vía `RegistroRepositorio`) | `POST /usuarios/{usuarioId}/verificacion` (786) | ninguno | **kyc** |
| `A/aplicacion/CU02ConsultarEstadoDeVerificacion.java` | `verificacion_kyc` (vía `RevisionRepositorio`) | `GET /usuarios/{usuarioId}/verificacion` (751) | — | **kyc** |
| `A/aplicacion/CU02ActualizarFechaExpiracion.java` | `documento_identidad.fecha_expiracion`, `verificacion_kyc` | `PUT /usuarios/{usuarioId}/documento/fecha-expiracion` (720) | — | **kyc** |
| `A/infraestructura/FechaDeExpiracionRepositorio.java` | idem | idem | — | **kyc** |

### 1.2 Documento

| Clase (ruta) | Tablas | Endpoints | Eventos | Destino y motivo |
|---|---|---|---|---|
| `A/dominio/DocumentoDeIdentidad.java` | `documento_identidad` (cifrado + `hash_numero`) | cuerpo de `registrarUsuario` e `iniciarVerificacion` | — | **kyc** — también lo usan `CU01RegistrarUsuario`, `MapeoDelAlta` y `VerificarTitularidad` (ver §4) |
| `A/aplicacion/VerificarTitularidad.java` | `usuario` (nombre) `LEFT JOIN documento_identidad` (`:57`) | `POST /usuarios/{usuarioId}/titularidad/verificacion` (829) — interno, lo llama `entregas` (`TitularPorHttp.java:68`) | — | **kyc** (supuesto, AMB-F3): el dato sensible es el hash del documento; dejarla en identidad y que consulte a kyc haría cliente → entregas → identidad → kyc = 3 saltos (98.2.5) |

### 1.3 Borrador de onboarding

| Clase (ruta) | Tablas | Endpoints | Eventos | Destino y motivo |
|---|---|---|---|---|
| `A/aplicacion/GuardarBorradorOnboarding.java` | `borrador_onboarding` (vía `VerificacionCorreoRepositorio` → `BorradorOnboardingRepositorio`) | `PUT /usuarios/verificaciones/correo/{verificacionId}/borrador` (76) | — | **kyc** — datos personales y de documento a medio cargar |
| `A/infraestructura/BorradorOnboardingRepositorio.java` | **escribe** `borrador_onboarding` (`:47,79,101`); **lee** `usuario` + `documento_identidad` (`:60-61`) y `token_verificacion` (`:87`) | idem + el resultado de `confirmarVerificacionCorreo` | — | **kyc** — pero lee dos tablas que se quedan en identidad (ver §4.4) |
| `A/dominio/BorradorOnboardingDatos.java` | — | modelo `BorradorOnboarding` | — | **kyc** |
| `A/web/MapeoDelBorrador.java` | — | idem | — | **kyc** |

### 1.4 Piezas que se parten

| Clase (ruta) | Qué va a `kyc` | Qué se queda en `identidad` |
|---|---|---|
| `A/web/ExpedienteController.java` | `subirDocumento`, `consultarEstadoDeVerificacion`, `actualizarFechaExpiracionDocumento`, `iniciarVerificacion` | `consultarMiPerfil` (1019), `cambiarMiFotoDePerfil` (1032), `verMiFotoDePerfil` (1056). Hoy es `abstract` y `UsuariosController extends ExpedienteController extends InvitacionesController implements UsuariosApi` (§8) |
| `A/web/UsuariosController.java` | `verificarTitularidad`, `guardarBorradorOnboarding` | `registrarUsuario`, `solicitar/confirmarVerificacionCorreo`, `consultarNivelKyc` (proyección) |
| `A/web/TokenDeAlta.java` | la **validación** del token (la usa `TitularDelExpediente`) | la **emisión** al terminar el alta (`ExpedienteController:47-48`, `UsuariosController`) — se vuelve contrato (AMB-F4) |
| `A/infraestructura/RevisionRepositorio.java` | todo menos `:201-235` | `:201-235` como consumidor del evento |
| `A/infraestructura/RegistroRepositorio.java` | `guardarDocumento` (158), `iniciarVerificacion` (173), `pasarARevisionSiFaltabaDocumento` (189), `documentoYaRegistrado*` (67, 86) | `crearUsuario`, credencial, consentimientos, unicidad de teléfono y correo |
| `A/aplicacion/CU01RegistrarUsuario.java` | el tramo del documento (`:132`, `:226-227`) | el alta de la cuenta (`@Transactional` en `:103`) y el evento `identidad.usuario_registrado` (`:243`) |
| `A/web/MapeoDelAlta.java` | el mapeo del documento | el resto del alta |
| `A/infraestructura/IndicadoresDeIdentidadRepositorio.java` | el conteo `FROM identidad.verificacion_kyc` (`:44`) | usuarios (`:16`) y sesiones (`:32`) |
| `A/infraestructura/VerificacionCorreoRepositorio.java` | las llamadas a `borradores.*` (`:185,221,226,230`) se vuelven llamada o evento | la verificación de correo (token) — **la toca el PR #590** |

## 2. Piezas que se quedan en `identidad`

Verificadas en evidencia §2 (cada clase existe). Motivo común: autenticar y autorizar es N1 (`descriptor.yml:9`) y no
depende del expediente.

| Grupo | Clases (en `A/`) | Tablas | Endpoints | Eventos |
|---|---|---|---|---|
| Cuentas | `CU01RegistrarUsuario` (parte), `RegistroRepositorio` (parte), `UsuarioRepositorio`, `CredencialRepositorio`, `CuentaController`, `ConsultarMiPerfil`, `CU07FotoDePerfil`, `FotoDePerfilEnLaCuenta`, `SolicitarVerificacionCorreo`, `ConfirmarVerificacionCorreo`, `VerificacionCorreoRepositorio`, `ConsultarNivelKyc` | `usuario`, `credencial_acceso`, `consentimiento`, `token_verificacion`, `politica_token` | `registrarUsuario` (101), correo (25, 51), perfil (1019-1056), `consultarNivelKyc` (1096) | `identidad.usuario_registrado` (→ `nucleo-financiero`), `credencial_cambiada`, `baja_solicitada` |
| Sesiones | `CU04Autenticar`, `RenovarSesion`, `CerrarSesion`, `SesionController`, `SesionesController`, `SesionesRevocadasRepositorio`, `VigiaDeRevocaciones` | `sesion`, `intento_autenticacion`, `bloqueo_cuenta` | `/sesiones` (148), `/sesion/refrescar` (180), `/sesion` (210) | `identidad.sesion_iniciada`, `acceso_bloqueado`, `aportaya.identidad.revocacion` |
| Roles | `RolesController`, `PermisosController`, `CU08AsignarRol`, `CU08RevocarRol`, `CU135GobernarRoles`, `RolesYPermisosRepositorio`, `RolesPersonalizadosRepositorio` | `rol`, `permiso`, `rol_permiso`, `asignacion_rol` | `/roles*`, `/permisos`, `/usuarios-internos/*/asignaciones` | eventos de roles (`EventosDeRoles`) |
| JWKS | `JwksController`, `EmisorDeAcceso` | — | `GET /.well-known/jwks.json` (`JwksController.java:32`, fuera del OpenAPI) | — |
| Step-up y factores | `CU04StepUp`, `EvidenciaDeStepUpJwt`, `EvidenciaStepUpConsumidaRepositorio`, `AtaduraDeEvidencia`, `EnrolarTotp`, `FactorTotpRepositorio` | `evidencia_step_up_consumida`, `factor_mfa` | `/sesiones/desafios*` (501, 529), `/sesion/factores/totp*` (224, 250) | `identidad.usuario_interno_step_up_emitido` |
| Rutas web vecinas | `InvitacionesController`, `RutasDeParticipantes`, `RutasDeContactoEnGrupo` | — | `/identidad/participantes*`, `/identidad/medidas-cuenta*`, `/identidad/contactos*` | medidas de cuenta |

Fuera de las listas del pedido y **sin tocar por el corte** (se quedan): medidas de cuenta (CU-134), usuarios internos,
cuentas de servicio, invitaciones, recuperaciones.

## 3. Tablas y claves foráneas que cruzan el corte

| Tabla (fuente) | Destino | FK que cruza el corte (`sql/20_claves`, evidencia §6) |
|---|---|---|
| `documento_identidad` (`01_identidad_usuarios.puml:1025`) | kyc | `usuario_id → identidad.usuario` (`01_identidad_usuarios.sql:99`) |
| `verificacion_kyc` (`01_identidad_usuarios.puml:1044`) | kyc | `usuario_id → identidad.usuario` (`:309`), `revisada_por → identidad.usuario` (`:304`); **entrantes**: `organizador.solicitud_organizador.kyc_reforzado_id` (`07_organizador_automatizacion.sql:75`) y `cumplimiento.debida_diligencia.verificacion_kyc_id` (`12_cumplimiento_asfi.sql:210`) |
| `borrador_onboarding` (`generar_ddl.py:1585`, `sql/15_infra/borradores.sql`) | kyc | ninguna (PK = correo); `GRANT … TO svc_identidad` (`borradores.sql:51`) cambia de rol |

Las cinco FK pasan a ser referencias por UUID sin restricción (98.1.1/98.1.2). Se resuelve en H4.S3.M3
(expand → migrate → contract), no acá.

## 4. Dependencias cruzadas que el corte rompe (contratos solo enunciados)

| # | Quién llama a quién hoy | Qué se rompe | Contrato propuesto |
|---|---|---|---|
| 4.1 | `RevisionRepositorio.resolver` → `UPDATE identidad.usuario` + `INSERT asignacion_rol` en la misma transacción (`:195-235`) | La aprobación deja de habilitar la cuenta | **Evento `kyc.verificacion_resuelta`** por outbox de `kyc` (`verificacionId`, `usuarioId`, `decision` APROBADA/RECHAZADA, `nivel`, `revisadaPor`, `resueltaEn`; sin PII). Consumidor idempotente en `identidad` (dedup por `message_id`): pasa `PENDIENTE_VERIFICACION → ACTIVO`, fija `nivel_kyc` y asigna `PARTICIPANTE` (ya es `ON CONFLICT DO NOTHING`). La UI de la app muestra «procesando» mientras llega (98.4.1) |
| 4.2 | `CU01RegistrarUsuario` escribe usuario + documento + verificación en un `@Transactional` (`:103,226-227`) y chequea unicidad del documento antes (`:132`) | El alta ya no puede escribir el documento ni validar su unicidad en la misma transacción | El documento lo recibe `kyc` (`POST /usuarios/{id}/verificacion`, ya existe) autorizado por el token de alta; `identidad` emite `identidad.usuario_registrado` (ya existe) y `kyc` lo puede consumir para preabrir la verificación. La unicidad del documento pasa a ser de `kyc` (AMB-F2) |
| 4.3 | `TitularDelExpediente` valida el `TokenDeAlta` que `identidad` emite con la pimienta compartida | `kyc` necesita validar un token que no emite | Token de propósito único firmado por `identidad` y validado por `kyc` contra el JWKS (90.1.11), o emitido por `kyc` (AMB-F4) |
| 4.4 | `VerificacionCorreoRepositorio` → `BorradorOnboardingRepositorio` (`:185,221,226,230`); el borrador lee `usuario`, `documento_identidad`, `token_verificacion` | La confirmación de correo devuelve el resultado del borrador | `confirmarVerificacionCorreo` (identidad) devuelve solo el correo confirmado; la app pide el borrador a `kyc` con ese `verificacionId`. `kyc` valida el `verificacionId` contra `identidad` (llamada interna, 1 salto) o por evento `identidad.correo_confirmado` (nuevo) — AMB-F5 |
| 4.5 | `entregas` → `POST /usuarios/{id}/titularidad/verificacion` (`TitularPorHttp.java:68`) | La ruta cambia de dueño | Misma ruta servida por `kyc` vía Kong o versión nueva con convivencia (98.1.3). `kyc` necesita el nombre del titular: proyección desde `identidad.usuario_registrado` (AMB-F3) |
| 4.6 | `grupos` (`PersonasPorHttp.java:25`) y `transparencia` (`IdentidadPorHttp.java:35`) → `GET /usuarios/{id}/kyc` | Ninguna, si sigue en identidad | `consultarNivelKyc` sigue en `identidad` leyendo `usuario.nivel_kyc`, que lo mantiene el consumidor de 4.1 (proyección). Coincide con el esbozo del lote C |
| 4.7 | `IndicadoresDeIdentidadRepositorio:44` cuenta `verificacion_kyc` | El tablero pierde el conteo | Indicador propio en `kyc` (patrón `indicador_calculado` → `auditoria`) |
| 4.8 | FK entrantes de `organizador` y `cumplimiento` a `verificacion_kyc` (§3) | Integridad referencial entre esquemas | UUID sin FK + validación por API/evento de `kyc` |
| 4.9 | Catálogo de `auditoria` (`catalogo-operaciones.json:27635,28819`, `catalogo-datos.json`) registra las rutas bajo `identidad` | El catálogo atribuye la operación al servicio equivocado | Regenerar el catálogo cuando exista el OpenAPI de `kyc` |

Saltos sincrónicos tras el corte: app → kyc (1); backoffice → kyc (1); entregas → kyc (cliente → entregas → kyc, 2);
grupos/transparencia → identidad (sin cambio). Ninguno supera 2 (98.2.5).

## 5. API de aprobación de KYC del backoffice (la que usa EJEC-3x)

Vive en `A/web/VerificacionesController.java`, con permiso `VERIFICACION_RESOLVER` en los cuatro métodos; contrato en
`identidad.yaml` (556-665). El backoffice la llama desde `apps/backoffice/src/app/rutas/cumplimiento/dominio/cu02-expedientes.ts`
(`:29-30, 41, 131, 149, 163`) con prefijo `${gateway}/identidad/verificaciones`.

| Método y ruta | operationId (línea) | Uso en el backoffice |
|---|---|---|
| `GET /identidad/verificaciones?estado=` | `listarVerificaciones` (556) | cola «Por decidir» (`:29-30`, `:41`) |
| `GET /identidad/verificaciones/{verificacionId}/fotos/{cara}` | `verFotoDelExpediente` (578) | enlace prefirmado de 10 min (`:131`) |
| `GET /identidad/verificaciones/{verificacionId}/fotos/{cara}/contenido` | `verContenidoDeFoto` (603) | bytes de la foto con `no-store` (`:149`) |
| `POST /identidad/verificaciones/{verificacionId}/decision` | `resolverVerificacion` (635) | aprobar / rechazar con motivo, `Idempotency-Key` (`:163`) |

Para H4.S3.M4/M6: la ruta pública no cambia; Kong debe mandar `/identidad/verificaciones*` a `kyc` y **seguir** mandando
`/identidad/participantes*`, `/identidad/medidas-cuenta*` y `/identidad/contactos*` a `identidad`. El prefijo `/identidad`
ya no alcanza como regla de enrutamiento. La configuración de Kong todavía no está en `dev` (PR #574, lote B).

## 6. Objetos en MinIO (cambian de dueño, no de lugar)

Un solo bucket (`aportaya.archivos.bucket`, `ConfiguracionDeArchivos.java:31`), adaptador `AlmacenS3Adaptador` de
`plataforma/comun-archivos` (biblioteca compartida: no se mueve). Rutas en `DestinoDeObjeto`: `identidad/<usuarioId>/<cara>-<uuid>`
(`:39`, `:53-55`); la columna guarda `s3://…`, nunca URL pública (`ClaveObjeto`, ADR-034). Convención documentada en
`despliegue/TEST.md:263-268`.

| Prefijo | Escribe | Lee | Columna | Dueño tras el corte |
|---|---|---|---|---|
| `identidad/<usuarioId>/` (anverso, reverso, selfie, perfil izq./der.) | `CU02GuardarFotoDelExpediente.java:44-47` (`AmbitoArchivo.IDENTIDAD`) → `ExpedienteRepositorio.java:23-44` | `CU02RevisarExpediente.java:71` (`leer`), `:78` (`urlTemporal`), clave por `RevisionRepositorio.claveDeFoto` (`:128`); `FilaDeExpediente.java:38` valida la carpeta | `documento_identidad.url_anverso/url_reverso/hash_archivo`, `verificacion_kyc.url_selfie/url_perfil_izquierdo/url_perfil_derecho` | **kyc** — el prefijo `identidad/` no se renombra (las claves guardadas lo llevan) |
| `perfil/<usuarioId>/` (foto de perfil) | `CU07FotoDePerfil.java:35-37` (`AmbitoArchivo.PERFIL`) | `FotoDePerfilEnLaCuenta.java:54` | `usuario.url_avatar` | **identidad** — no es expediente |

## 7. Ambigüedades (supuesto tomado · a quién confirmar)

| ID | Pregunta | Supuesto | Confirma |
|---|---|---|---|
| AMB-F1 | «Fotos» del pedido: ¿solo las del expediente o también la foto de perfil? | Solo el expediente; la foto de perfil (`perfil/`) se queda en identidad | Pablo |
| AMB-F2 | ¿Quién garantiza que un documento no se registre dos veces, si el alta ya no lo ve en la misma transacción? | `kyc` con índice único sobre `hash_numero`+`lugar_expedicion` (ya existe en el modelo, `puml:1032`); el alta deja de rechazar por documento y lo rechaza `kyc` al iniciar la verificación | Pablo (cambia el momento del error CU-01) |
| AMB-F3 | `VerificarTitularidad` cruza nombre (usuario) y documento (kyc) | Va a `kyc`, con el nombre proyectado desde `identidad.usuario_registrado` | Pablo / dueño de `entregas` |
| AMB-F4 | ¿El token que autoriza las fotos del alta lo emite `identidad` o `kyc`? | Lo emite `identidad` firmado y `kyc` lo valida contra el JWKS; se elimina la pimienta compartida | Pablo (seguridad) |
| AMB-F5 | El borrador está atado a la verificación de correo (identidad, tocada por #590) | El borrador va a `kyc`; la confirmación de correo queda en identidad y deja de devolver el borrador | Pablo; coordinar con el autor de #590 |
| AMB-F6 | El lote C propone llevar también `perfil_financiero`, `referencia_personal` y las tablas KYC de `cumplimiento` (`debida_diligencia`, `revision_periodica_kyc`, …) | Fuera de H4.S3.M1: el pedido nombra cinco piezas. Ningún código de `servicios/*/src/main` usa `perfil_financiero` ni `referencia_personal` (evidencia §4, `exit=1`); las de `cumplimiento` siguen allí | Pablo |
| AMB-F7 | `usuario.nivel_kyc` y `usuario.estado`: ¿dueño `identidad` (proyección) o `kyc`? | Columnas de `identidad`, actualizadas solo por el consumidor de 4.1 | Pablo |
| AMB-F8 | `despliegue/TEST.md:289` dice que «cada lectura de una cédula queda registrada»; no se localizó bitácora en `CU02RevisarExpediente`, `RevisionRepositorio` ni `VerificacionesController` (evidencia §12, `exit=1`) | Puede vivir en un filtro de `plataforma`; **no se afirma ausencia**. Se verifica en H4.S3.M5 (90.2.7) | revisor del lote F |

## No cubierto

- No se leyó el cuerpo completo de cada clase: el destino de las piezas partidas sale de las firmas y consultas citadas.
- No se revisaron los tests de `identidad` que habrá que mover (`ExpedientesDePrueba`, `CU02*Test`, `BorradorOnboarding*Test`).
- No se verificó el estado del PR #590 sobre `VerificacionCorreoRepositorio` más allá de su lista de archivos.
- Las políticas del bucket y el rol de base de `kyc` quedan para H4.S3.M3.
