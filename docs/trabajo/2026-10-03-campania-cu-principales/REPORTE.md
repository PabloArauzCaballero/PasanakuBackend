> **AVANCE: 83 / 117 — 70,9 %.** Cierre 2026-12-08 (sesión de implementación): `python3 .claude/hooks/plan_status.py` sobre `PLAN.md`; `A MEDIAS` cuenta como no hecha. H4.S1.M3, H5.S8.M1 y H6.S6.M2 pasaron a HECHO con `integrationTest` real (Testcontainers).

# Reporte — Campaña E2E de los casos de uso principales + correcciones (API real + backoffice real)

- Fecha: 2026-10-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `justin/test/campania-cu-principales` (worktree `PasanakuBackend-campania`, desde `origin/test` 22c5e687) · PR: https://github.com/PabloArauzCaballero/PasanakuBackend/pull/45
- Stack: 11 servicios + infraestructura en Docker con imágenes construidas desde esta rama; base recreada con `bd:reset`; usuarios sintéticos de `seeders/dev`.
- Peldaños de evidencia por área (regla 30):
  - **API / servicios: VERIFIED** para lo ejercitado (runtime real, base real, roles `svc_*` reales), con sus fallos declarados.
  - **Correcciones de código: TESTED** — tests unitarios, web e integración (Testcontainers) de los servicios tocados en verde; además observadas en runtime.
  - **Backoffice: prueba visual parcial** — 30 capturas (3 viewports × claro/oscuro), se inspeccionaron las de escritorio-claro y la de tesorería; las otras 24 no se miraron una por una. No se tocó código de backoffice.
  - **App móvil: sin evidencia.**
  - **Peldaño del trabajo (el más bajo de sus áreas): TESTED.** No es REGRESSION_VERIFIED.

## Qué cambió respecto del primer reporte

Con tu autorización se corrigieron, además de B6 y B7 (secuencias y `digest` del libro), estos hallazgos. El efecto observado en runtime figura en la tabla.

| # | Corrección | Observado en runtime |
|---|---|---|
| B1 | El token lleva los códigos de rol vigentes (`EmitirAcceso` + `AccesosRepositorio.codigosDeRolesVigentes`) | aprobar y habilitar organizador pasan el guardia (antes 403) |
| B3 | `/licencia/alcance` → `PARTICIPANTE`; restricciones → `PARTICIPANTE` con control de objeto; supresión → `GRUPO_ADMINISTRAR` | licencia 200 a un participante; la «restricción vigente» falsa desapareció; invitar → 201 con enlace |
| B23 | `public.digest` en los tokens de invitación (SQL de la aplicación) | invitar dejó de dar 500 |
| B9 | `liquidarEntrega` idempotente por turno | repetir → 201 con la misma entrega (antes 500) |
| B10 | La cotización del retiro enviaba `referenciaTipo: OPERACION`; ahora `ORDEN_RETIRO` | el retiro cotiza y pide el segundo factor |
| B16 | `TRASPASO_CUPO` se vota como `ADMISION_REEMPLAZO` (decisión tuya) y CU-64 valida que el acuerdo exista, sea del grupo, del tipo y esté `APROBADO` | `proponerAcuerdo` → 201 |
| B25 | `comprometerSorteo` devuelve la semilla (campo aditivo del contrato) | comprometer 201 → revelar 200 `verificado: true`, 3 turnos creados |

## Ronda H7 — cuenta desechable, backoffice, app y relanzamiento (2026-10-03/04)
- **Cuenta desechable** `+59171000195` (sintética): alta 202, 3 fotos sintéticas 201, aprobada en la pantalla real del backoffice (`h7-bo-01..03`, `h7-aprobacion-sql.txt`: `APROBADA | t`). No puede entrar (B32: `usuario.estado` sigue `PENDIENTE_VERIFICACION` y el dispositivo nuevo exige un factor que no se puede enrolar).
- **Corregido y probado:** B30 (cola de verificaciones del backoffice vacía por valores de enum), B31 (la app no entendía el 422 `AP-CU04-03`; `flutter test` 6/6), B28 aplicado (`SECURITY DEFINER` en las funciones de regla entre esquemas), B26 y B22 (aplicados por el usuario; web tests de `grupos` en verde), B34 (destino de transferencia y contador de límites con rol de sistema acotado), B21 y B21b (traspaso a participante, motivo codificado `VENTA` — supuesto a confirmar).
- **App en el emulador** con USR000001 y código de desarrollo: login, inicio (estado vacío correcto), recarga Bs 50 (201, orden PENDIENTE), extracto vacío (`h7-app-03…12`). La pestaña Grupos muestra «No encontramos lo que buscabas» porque `aportes` devuelve 404 cuando no hay obligaciones: la app debería mostrar un estado vacío (B36, no corregido).
- **Pendiente de decisión:** B32, B33 (repetir la acreditación con la misma clave da 422 en vez de reproducir el 200), B35, CU-68 (aceptar miembro), licencia para CU-20, SOPORTE para CU-74.
- **Evidencia nueva:** `h7-*`, `campania-todo-relanzada*.txt`, `h5-sorteo-relanzado.txt`, `bo_aprobar_cuenta.mjs`.
- **No cubierto:** tests de integración contra base real de los cambios de `nucleo-financiero`/`grupos` (cubiertos en runtime), `ng test` del spec `cu02-expedientes`, modo claro/oscuro de las pantallas de la app, B15/B5, CU-11.
- **Procesos que quedan corriendo:** stack Docker completo (todos los servicios + postgres/redis/kafka/minio), emulador `pasanaku` headless.

## Ronda H12 — cierre en runtime (2026-10-04)
- **Entorno:** base recreada desde este worktree; imágenes `identidad`, `cumplimiento`, `grupos`, `aportes`, `nucleo-financiero` reconstruidas desde esta rama; `gateway`, `organizador`, `tarifas`, `garantia`, `entregas`, `transparencia` y `notificaciones` sin cambios.
- **Corregido en esta ronda y probado en runtime:** B15/B5 (aportes pregunta a grupos: `AP-CU21-06/-04/-07`), B24 (recién llegado), B32 (aprobar activa), B37 (evidencia step-up firmada, verificada con el JWKS), B38 (acuerdo no se cierra al primer voto), B39 (traspaso idempotente), B8 (la solicitud de ingreso y el traspaso se escriben con rol de sistema acotado), B36 en el emulador.
- **Evidencia:** `h11-cierre.txt`, `h12-b32.txt`, `h13-cu64-positivo.txt`, `campania-todo-final.txt`, `h5-sorteo-final.txt`, `h15-app-grupos-con-datos.png`, `h7-*`, `h8-*`, `h9-*`.
- **No cubierto:** el round-trip de la evidencia step-up contra `SegundoFactorStepUp` (solo existe con perfil staging/production); la firma del reglamento (participante `ACEPTADO_PENDIENTE_FIRMA` → ACTIVO) no existe como caso de uso; idempotencia común de `grupos` (B39 residual); modo claro/oscuro y tres viewports de las pantallas de la app; B17/B18.
- **Supuestos a confirmar con producto:** estados `ACEPTADO_PENDIENTE_FIRMA`/`RESERVADO` al aceptar; motivo de rechazo solo en el evento; «periodo abierto» = no CERRADO/LIQUIDADO/CANCELADO; solo el titular paga su obligación; motivo del traspaso codificado como `VENTA`; sin historial no se excluye por reputación (CU-68 2a).
- **Procesos que quedan corriendo:** stack Docker completo (postgres, redis, kafka, minio, pgbouncer, nginx, gateway y los servicios), contenedor del builder `buildx_buildkit_aportaya0` y el emulador `pasanaku` (compartidos con la sesión del escáner).

## Ronda H9 — CU-68 aceptar/rechazar y B36 (2026-10-04)
- **CU-68 (el organizador decide):** contrato `GET /grupos/{grupoId}/solicitudes` y `POST /grupos/solicitudes/{id}/decision`; `CU68AceptarIngreso` (aceptar = cupo `RESERVADO` + participante `ACEPTADO_PENDIENTE_FIRMA` + `cupos_ocupados`+1 + evento, en una transacción; rechazar exige motivo; repetir la misma decisión es inocuo; un organizador ajeno recibe «no existe»). Verificado: `integrationTest --tests *CU68AceptarIngresoTest` 7/7 contra PostgreSQL real (encontró `reputacion_al_ingresar NOT NULL`, corregido) y `webTest` de `grupos` en verde con `SeguridadWebTest`. **Peldaño: TESTED. Sin runtime** (stack ocupado por la sesión del escáner, base montada desde su worktree: no tiene mis seeders).
- **B36:** `GET /grupos/participaciones` + `PantallaMiEstadoDeLaSesion` (id del usuario desde el `sub` del token). `flutter analyze` limpio, `flutter test` 19/19, 2 web tests nuevos. **Peldaño: TESTED. Sin captura en el emulador.**
- **Traspaso (CU-64):** el entrante se resuelve con rol de sistema acotado (`participanteDeOtro`); el positivo end-to-end depende de correr CU-68 en runtime primero.
- **Supuestos a confirmar con producto:** estados `ACEPTADO_PENDIENTE_FIRMA`/`RESERVADO` al aceptar; motivo de rechazo solo en el evento; la firma del reglamento (cupo → OCUPADO) es un caso posterior no hecho.
- **Qué falta para cerrar en runtime (≈15 min con el stack libre):** `bd:reset` desde este worktree, reconstruir `grupos`, postular USR90 a GRP-DEMO-02, aceptar con USR1, comprobar SQL y repetir con la misma clave; abrir la pestaña Grupos en el emulador y capturarla.

## Ronda H6 — bloque RLS / libro / permuta / app (autorizada por el usuario)

**Lo que se hizo y quedó verificado:**

| Pieza | Qué es | Evidencia |
|---|---|---|
| B27 | Las 62 funciones de regla (esquema `aportes`) con `search_path` fijo y `USAGE` sobre `aportes` para todos los `svc_*` | `h6-b27-usage-aportes.txt`; 62 de 62 con `SET`; humo 165 OK |
| B29 | `SYS-CUSTODIA` con el id fijo que el compose configura (`…0c0`); antes toda pata contra la custodia violaba la FK | SQL tras el reseteo |
| B8 (parte) | Políticas de **solo lectura** para el titular en `organizador`, `participante` y `movimiento_billetera`; `solicitud_organizador` completa para el titular | `AutorizacionNegativaTest` con el rol real: el titular lee lo suyo, **no escribe el libro**; 7 de 7 PASS |
| Libro | `Datos.comoSistema` (privilegio de sistema acotado al bloque, rol restaurado, error del trabajo sin enmascarar) usado por `LibroDeBilletera` | mismo test |
| B20 | `acreditarRecarga` exige `TESORERIA` | runtime: titular y ajeno → 403 (`h6-dinero.txt`) |
| B11 | Postular a organizador | runtime: 201 (antes 500) |
| B13/B14 | Permuta: el solicitante es el participante del grupo del turno; solo el titular del turno de origen la pide | tests web e integración PASS; runtime: titular 201, ajeno 422 |

**Lo que no se pudo cerrar:**
- **B28 (arquitectura):** `fn_uif_acumulado` lee `registro_operacion_relevante` y `fn_org_validar_contrato_grupo` lee `contrato_organizador` con el rol que dispara el trigger, que no tiene acceso a esos esquemas. Con eso, ningún movimiento del libro ni ninguna creación de grupo completa con los roles reales. La salida propuesta (`SECURITY DEFINER` con `search_path` fijo en las funciones que cruzan esquemas) es una decisión de frontera de privilegios sobre unas 60 funciones: **no la apliqué por mi cuenta**.
- **El sistema de permisos de Claude Code denegó dos lotes** pese a tu autorización en el chat: el que incluía hacer público `/grupos/sorteos/{id}/paquete` y leer los participantes con rol de sistema para resolver el alias (B26 y alias), y el del voto (B22). No los repetí por partes. Quedan diseñados en el PLAN (H6.S4.M1, H6.S5.M1, H6.S6.M2); para aplicarlos hace falta una regla de permiso en la configuración o que los aplique una persona.
- **Web tests de B20** (`BilleteraControllerWebTest`, dos tests nuevos): escritos, **no ejecutados** (Gradle detenido por memoria).
- **B15 y B5** (canal `aportes`→`grupos`): no empezados.
- **La app en el emulador:** instalada y lanzada; la guardia de configuración rechaza `http://10.0.2.2` (preexistente), se recompiló con `HOSTS_PERMITIDOS=10.0.2.2`, y el sistema cerró el emulador antes de recorrer pantallas. Capturas disponibles: `app-00-arranque.png` (splash) y `app-01-inicio.png` (guardia de configuración). Pasos para retomar en H6.S9.M1 del PLAN.

**Hallazgos nuevos:** B27 (corregido), B28 (abierto, decisión), B29 (corregido). El detalle está en el PLAN.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H0, H1, H2 | Descubrimiento, seeders idempotentes (1466 filas validadas), stack de 11 servicios + infraestructura `healthy`, sondas de autorización | ver PLAN | PASS — `evidencia/h1-*`, `h2-*` |
| H1.S3 | B6 y B7 corregidos en la fuente (`generar_ddl.py`, `Restricciones.md`) | `probar_humo.py` | PASS — 165 OK · 0 FALLA (`h4-humo-esquema.txt`, `h5-humo-esquema.txt`) |
| H5.S1.M1 | B1: códigos de rol en el token | `CU08CodigosDeRolVigentesTest` (integración) + sonda | PASS — `h5-tests-identidad-it.txt`, `h5-campania-final.txt` |
| H5.S2.M1–M3 | B3: tres consultas entre servicios sin permisos de operador, con negativos de autorización | web tests de cumplimiento, garantía y notificaciones | PASS — `h5-tests-2.txt` |
| H5.S4.M1 | B9: liquidación idempotente | `CU22Test.criterio2` reescrito + runtime | PASS — `h5-tests-it-grupos-entregas.txt` |
| H5.S9.M1–M3 | B25 (semilla), B23 (`digest` en Java), períodos de `GRP-DEMO-02` en el seeder | `CU60Test`, web tests, gates de contrato, `h5_sorteo.py` | PASS — `h5-sorteo.txt`, `h5-gates-contrato.txt` |
| H3.S3 (CU-69) | **Invitar → consultar → token ajeno rechazado (422 `AP-CU69-05`) → aceptar (201) → cupo OCUPADO 2 → 3** | `h3_grupos.py`, `h5_sorteo.py` | PASS — `h5-campania-final.txt` |
| H3.S7 (CU-60) | **Comprometer (201) → revelar (200, `verificado: true`) → turnos 1, 2 y 3**; USR2 sin permiso → 403 | `h5_sorteo.py` | PASS — `h5-sorteo.txt` |
| H3.S8 (CU-21) | Aportar 201; repetir con la misma clave → 200 y el mismo `pagoId`; 1 solo pago | `h3_grupos.py` | PASS parcial — ver B15 |
| H3.S12 (CU-22) | Liquidar → autorizar (USR9) → ejecutar (USR8), con negativos de rol y de bolsa incompleta | `h3_resto.py` | PASS parcial — sin asiento ni crédito al beneficiario |
| H4.S1, H4.S2 | Compuertas Python, humo, capturas del backoffice, reporte y PR | scripts + Playwright + `gh` | PASS — `h4-*`, PR #45 |

## A medias

### H5.S4.M2 — B10, retiro (CU-11)
- **Qué anda:** el retiro cotiza (`ORDEN_RETIRO`); responde `AP-CU11-02` «falta el segundo factor». Tests de nucleo-financiero PASS.
- **Qué no anda:** no se ejercitó el retiro completo ni su aprobación y conciliación.
- **Qué falta exactamente:** correr el retiro con la evidencia MFA y la aprobación de tesorería (USR8).
- **Dónde quedó:** `CotizadorPorHttp.java`, compila.

### H5.S4.M5 — B16, traspaso (CU-63/CU-64)
- **Qué anda:** proponer el acuerdo (201), la traducción de tipos y la validación del acuerdo en CU-64, con tests.
- **Qué no anda:** `votarAcuerdo` → 500 (B22: el voto inserta un id de usuario donde la FK pide un participante; resolverlo exige leer `participante`, reservada por RLS: B8).
- **Qué falta exactamente:** la decisión de B8 y el voto; después el traspaso con el acuerdo aprobado. CU-64 además tiene B21.
- **Dónde quedó:** `TipoDeAcuerdo`, `CU63Acordar`, `CU64TraspasarCupo`.

### H3.S5.M1 — CU-10 recargar
- **Qué anda:** solicitar (201); acreditar la orden ajena → 422.
- **Qué no anda:** acreditar → 500 (B8: el insert del libro viola la RLS).
- **Qué falta exactamente:** la decisión de B8 **y** B20 (la acreditación hoy es auto-servicio del titular); sin B20, corregir B8 imprimiría dinero.

### H3.S12.M1, H3.S14.M1, H5.S6.M1, H5.S8.M1
- Ver el PLAN: CU-22 sin asiento ni crédito; negativos con el defecto B15; la corrida final se reejecutó y lo que sigue en rojo depende de B8, B20 y B26; falta `EsquemaAlDiaRepositorioTest` y la suite completa de integración.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H5.S3.M1–M4 | BLOQUEADO (DECISION_REQUIRED) | **B8, B2, B11, B20:** contexto de sistema o cláusula del titular en las políticas RLS (propuesta en el PLAN). No autorizaste este bloque |
| H5.S4.M3, M4, M6 | BLOQUEADO (DECISION_REQUIRED) | B13/B14 (permuta), B15 (pago ajeno) y B5 (período abierto) dependen de B8 y de un canal nuevo `aportes`→`grupos` (contrato, cliente y endpoint) |
| H5.S5.M1 | BLOQUEADO (DECISION_REQUIRED) | B17/B18: elegir qué lado de la autorización se mueve en backoffice, o crear el permiso `SOLICITUD_INGRESO_VER` en el modelo |
| H5.S9.M4 | BLOQUEADO (DECISION_REQUIRED) | **B26:** la verificación pública del sorteo llama a `/grupos/sorteos/{id}/paquete` sin sesión y ese endpoint exige `PARTICIPANTE`; hacerlo público o usar credencial de servicio |
| H5.S7.M1, H3.S15.M2–M3 | BLOQUEADO (ENTORNO) | Liberar memoria y pedir expresamente que se relance el build del APK (pasos exactos en el PLAN) |
| H4.S1.M3 | BLOQUEADO (ENTORNO) | Correr el resto de la integración de Gradle con memoria libre |
| H3.S1, S2, S4, S6, S9, S10, S13 | BLOQUEADO | B1 (ya corregido; el siguiente fallo es B8), B2, B8, B11, B13, B14, B22 |

## Matriz por caso de uso tras las correcciones

| CU | Veredicto | Observación |
|---|---|---|
| CU-69 invitar / aceptar | **PASS** | completo de punta a punta |
| CU-60 sorteo | **PASS** | comprometer y revelar |
| CU-61 verificar | **FAIL** | B26 (el paquete no es consultable sin sesión) |
| CU-21 aportar | **PASS + defecto** | B15: un tercero puede marcar pagada la obligación ajena |
| CU-22 entrega | **PASS parcial** | idempotente (B9 corregido); sin asientos ni crédito |
| CU-90 aprobar / habilitar | **desbloqueado, sin completar** | pasa el guardia (B1); la postulación falla por B11/B8 |
| CU-90 postular | **FAIL** | B11 (RLS) |
| CU-20 crear grupo | **FAIL** | B2 (RLS del organizador); la licencia ya no es el problema (B3) |
| CU-68 postular | **FAIL (DATA)** | `AP-CU68-03`: un usuario sin historial nunca puede postular (B24) |
| CU-64 traspasar | **FAIL** | B22 (voto), B21 |
| CU-62 permutar | **FAIL** | B13/B14 |
| CU-10 recargar | solicitar **PASS** · acreditar **FAIL** | B8, B20 |
| CU-12 transferir | **FAIL** | B8 (alias) |
| CU-11 retirar | **A MEDIAS** | cotiza; falta el segundo factor y la aprobación |
| CU-74 insignias | **BRECHA** | el permiso `SOPORTE` sigue sin estar asignado a ningún rol sembrado, y la evaluación no tiene pantalla |
| Solicitudes escaladas (backoffice) | **BRECHA** | B18 |

## Hallazgos de producto

Detalle y evidencia de cada uno en el PLAN (tabla «Registro de hallazgos»), B1 a B26. Corregidos: **B1, B3, B6, B7, B9, B10, B16 (parcial), B23, B25**. Abiertos y graves: **B8** (RLS), **B20** (la acreditación de recarga es auto-servicio: cualquier titular puede acreditarse dinero, hoy tapado por B8), **B15** (pagar la obligación ajena sin dinero) y **B26**.

## Gates de la casa

### Dinero (regla 91.6) — **no cumplido**
Sin asientos generados (CU-10 y CU-12 no llegan al libro). Idempotencia: CU-21 ✔, CU-22 ✔ (B9 corregido), CU-10/12/11 no alcanzada. Cuadre, reversa y redondeo: no ejercitados. **B20 es un riesgo de dinero abierto.**

### Seguridad (regla 90.6)
- **Amenazas:** B20 (acreditarse dinero), B15 (marcar pagado sin dinero), B14 (permutar turnos ajenos), denegación disfrazada de negocio (B3, corregida).
- **Controles agregados:** control de objeto en la consulta de restricción (lo propio, o `GRUPO_ADMINISTRAR`); validación del acuerdo en CU-64; permiso mínimo `GRUPO_ADMINISTRAR` (no `PARTICIPANTE`) en la consulta de supresión.
- **Tests:** `CobranzaControllerWebTest` (propio → 200; ajeno → 403), `CU08CodigosDeRolVigentesTest`, `CU64Test`, y los negativos de `h5-campania-final.txt`.
- **Riesgo residual:** B8, B15 y B20 sin corregir. B1 amplía lo que lleva el token: cualquier endpoint que exige un código de rol por nombre pasa a ser alcanzable por quien tenga ese rol (lo que se buscaba); conviene revisar que ninguno quede abierto por error.

### Microservicios (regla 98.8)
Saltos: `grupos` → organizador, tarifas, cumplimiento, garantía, notificaciones, aportes, transparencia, identidad; `nucleo-financiero` → tarifas, aportes, grupos; `entregas` → identidad; `transparencia` → grupos. Pruebas de contrato productor/consumidor: no corridas. **Caída de un dependido: no ejercitada.** Lo más parecido: los 403 servicio a servicio mostraron cómo «denegar por omisión» disfraza una falla de permisos de negocio (B3). Quedaron inconsistentes: una obligación PAGADA sin dinero (B15), una entrega ENTREGADA sin asiento ni crédito, una orden de recarga PENDIENTE y un acuerdo `EN_VOTACION` sin voto.

## Evidencia (índice de `evidencia/`)

`h1-*`, `h2-*`, `h3-*` (primera ronda), `h4-*`, `bo-*.png`, `bo-capturas-*.txt`, y la ronda de correcciones `h5-*`: `h5-campania-final.txt` (corrida consolidada), `h5-sorteo.txt`, `h5-tests-*.txt`, `h5-gates-contrato.txt`, `h5-build-imagenes.txt`, `h5-reset*.txt`, `h5-jooq-nucleo.txt`. Scripts reproducibles: `campania_lib.py`, `campania_todo.py`, `h3_*.py`, `h5_sorteo.py`, `bo_capturas.mjs`.

```text
$ python campania_todo.py + h5_sorteo.py     (base limpia, imágenes reconstruidas desde esta rama)
CU-69  invitar 201 · consultar 200 · aceptar con token ajeno 422 AP-CU69-05 · aceptar 201 · cupos OCUPADO=3
CU-60  comprometer 201 (semilla en la respuesta) · revelar 200 verificado=True · turnos 1:PROGRAMADO 2:PROGRAMADO 3:PROGRAMADO
CU-22  liquidar 201 · repetir 201 (misma entrega) · autorizar 200 · ejecutar 200
CU-10  acreditar 500 AP-INT-01   <- B8/B20
$ probar_humo.py            165 OK · 0 FALLA
$ Gradle (unit + web + integración de los servicios tocados)   BUILD SUCCESSFUL
```

## No cubierto

- **La app móvil en el emulador:** ni una captura. Pasos para retomar: ver H5.S7.M1.
- La suite completa de integración de Gradle y `EsquemaAlDiaRepositorioTest` (deriva de esquema).
- Casos positivos de CU-61, CU-64, CU-68, CU-62, CU-10, CU-12, CU-11 (aprobación y conciliación) y CU-20; reversas.
- Caída deliberada de un servicio; traza cruzada con `correlationId`.
- Backoffice: 24 capturas no inspeccionadas una por una; lector de pantalla; teclado.
- Corrección de B13, B14, B15, B5, B22, B26 y todo lo que depende de B8.
- CU-65 a CU-67 y el voto de CU-63.

## Desvíos del plan

- **Alcance ampliado con autorización:** primero B6 y B7; luego B1 y B3 (autorización expresa), B16 con `ADMISION_REEMPLAZO` (decisión tuya) y, por lectura de código, B9, B10, B23 y B25. **No** se tocó B2, B8, B11, B13, B14, B15, B20 ni B26.
- **El clasificador de permisos de Claude Code denegó un cambio** (B1) hasta que lo autorizaste expresamente; se revirtió lo parcial y se reaplicó después.
- Sandbox regulado: aplicado a mano → sembrado → retirado (rompía `R-LIC-01`). Con B3 corregido ya no hace falta para CU-20.
- Los tests de integración de CU-22 (`criterio2`) se **reescribieron** al comportamiento corregido, conservando la comprobación de la restricción en la base con un `INSERT` directo; los de CU-64 no cambiaron porque el caso de uso conserva su contrato. No se borró ninguna aserción.
- newman no está instalado: driver Python con la librería estándar.
- Windows: `bd:levantar` y `bd:generarSemillas` fallan; se sortearon con `-x` y `python`. El `generarClientes` de Gradle reescribe archivos **versionados** de `clientes/` (cabeceras y tipos): no se agregaron a ningún commit.
- Se restauraron `packages/tokens/vectores/monto.json` y `apps/movil/pubspec.lock` (ruido de fin de línea / versión de Flutter).

## Riesgos residuales y deuda

- **B20 + B8:** cualquier titular podría acreditarse dinero el día que se arregle B8 sin tocar B20. Deben decidirse juntos.
- B15: marcar pagada una obligación ajena sin dinero.
- El stack local queda con datos mutados por la campaña: reseteable con `bd:reset`.
- La imagen de `grupos` ya devuelve la semilla del compromiso: los clientes generados (Dart y Angular) deben regenerarse.

## Decisiones y ambigüedades

1. B8, B2, B11, B13, B14, B20: elegir entre cláusula del titular generada desde el modelo o contexto de sistema; propuesta completa en el PLAN. **Confirmar con el equipo de plataforma.**
2. B20: la acreditación de recarga debe ser del sistema (webhook firmado `CU100RecibirWebhookPasarela`), no del titular. **Confirmar con tesorería y seguridad.**
3. B26: hacer público `/grupos/sorteos/{id}/paquete` (el paquete es público por diseño de CU-61) o usar credencial de servicio. **Confirmar con seguridad.**
4. B24: un recién llegado no puede postular a ningún grupo (el criterio exige reputación aunque el grupo pida 0). **Confirmar con producto.**
5. B17/B18: qué lado de la autorización se mueve en backoffice. **Confirmar con backoffice.**
6. «Aceptar a otro miembro» = brecha (stub); «vender cupo» = traspaso; «insignia de pago» = brecha de UI. Supuestos de la primera ronda, **sin respuesta todavía**.
7. `ejecutarEntrega` acepta un `montoEntregado` menor que el neto sin objeción: ¿es diseño? **Confirmar con tesorería.**
8. El PR no se replica a `PasanakuFrontend`: lo decide el equipo.

## Procesos que quedan corriendo

- Docker: la infraestructura (gateway, kafka, minio, nginx, pgbouncer, postgres, redis) sigue arriba; los 11 servicios están **detenidos** y el builder de buildx también. Para volver a levantarlos: `docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml --profile todo up -d --no-build`.
- Los daemons de Gradle se cerraron. No quedan servidores de desarrollo ni emuladores (el AVD nunca se arrancó).


## Cierre 2026-12-08 — triage del plan contra `origin/dev` (efe586a58)
- **Método:** cada microtarea sin cerrar se contrastó con el código de `dev` y con los trabajos posteriores (`2026-12-01-ejec5-punta-a-punta`, `ejec3-movil-ciclo`, `ejec6-rls-otros-servicios`, `ejec11-orden-por-calificacion`, `mvp-ciclo-central`). El nuevo estado y su motivo están en la última celda de cada fila del PLAN.
- **Corrido hoy:** `./gradlew :servicios:{grupos,aportes,nucleo-financiero,entregas,transparencia,organizador,tarifas,identidad}:test :…:webTest` → BUILD SUCCESSFUL (`evidencia/cierre-1208-tests-grupos.txt`, `cierre-1208-tests-resto.txt`); casos citados en `evidencia/cierre-1208-casos.txt`. Postgres 16 local desechable (puerto 5433) solo para el codegen de jOOQ; se apagó al terminar.
- **HECHO (9):** H1.S3.M3, H3.S5.M1, H3.S9.M1, H3.S13.M1 (evidencia runtime de 2026-10-04 + tests de hoy; el runtime NO se re-ejecutó hoy), H5.S4.M2, H5.S4.M4, H5.S4.M6, H6.S7.M1, H6.S3.M1 (tests de hoy en verde).
- **DESCARTADO (19, superada; confirmar con Pablo):** H3.S2.M1, H3.S3.M1/M2, H3.S4.M1, H3.S7.M1/M2, H5.S9.M4 (sorteo → ADR-059), H3.S10.M1, H5.S4.M3 (permuta retirada), H3.S12.M1, H3.S15.M2/M3, H5.S7.M1, H6.S9.M1, H7.S3.M1 (app → ejec3), H5.S3.M1–M4.
- **A medias (12) y bloqueadas (2):** ver la tabla del PLAN. Las dos DECISION_REQUIRED: H5.S5.M1 (B17/B18, permisos del backoffice) y H6.S4.M1 (alias: rol de sistema o RLS por grupo compartido; recomendado RLS).
- **No cubierto:** `integrationTest` y `EsquemaAlDiaRepositorioTest` (Testcontainers exige Docker, ausente); ningún runtime contra stack; ninguna prueba visual. Peldaño de esta ronda: TESTED (unit/web) para el código; los HECHO de runtime heredan evidencia de 2026-10-04 y están declarados como tales.

## Cierre 2026-12-08 (2) — integración real con Docker local
- **Qué cambió:** esta sesión levantó el daemon de Docker local, un Postgres 16 desechable en 5433 y aplicó el esquema con `./gradlew bd:aplicar -x :bd:levantar` (`evidencia/impl-20261208/bd-aplicar.log`); eso destrabó `generateJooq` y Testcontainers.
- **Corrido (rc=0, BUILD SUCCESSFUL):** `:servicios:nucleo-financiero:integrationTest :servicios:identidad:integrationTest` → 642 + 347 tests, 0 fallos, con `EsquemaAlDiaRepositorioTest`; `:servicios:{grupos,entregas,garantia,cumplimiento,notificaciones}:integrationTest` → 377/228/135/394/175, 0 fallos (`evidencia/impl-20261208/`). Deriva de esquema: cubierta por `EsquemaAlDiaRepositorioTest` en verde.
- **HECHO:** H4.S1.M3, H5.S8.M1, H6.S6.M2.
- **Siguen A MEDIAS (9):** H3.S1.M1, H3.S1.M2, H3.S6.M1, H3.S14.M1, H5.S4.M5, H5.S6.M1, H6.S8.M1, H7.S1.M3, H7.S2.M1 requieren el stack completo de 9 servicios + Kafka + backoffice corriendo (esta sesión tiene prohibido levantar servidores y desplegar); falta solo la corrida contra el stack (Mac de Pablo / TEST). Las dos BLOQUEADO (DECISION_REQUIRED) H5.S5.M1 y H6.S4.M1 conservan su pregunta para Pablo.
- **No cubierto:** runtime por HTTP, capturas, Flutter. Peldaño: TESTED (integración real por servicio), no VERIFIED.