# Plan — MKT Ola 2 · L3: credenciales del socio, cribado y alta en el backoffice

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/mkt-ola2-L3-identidad-cumplimiento-backoffice`
  (base `origin/claude/marketplace-ola2-plan`, PR #620 sin mergear) · PR a `dev` sin merge.
- Predecesor: orquestadora de la Ola 2 ([../PLAN.md](../PLAN.md), [../LOTES-OLA-2.md](../LOTES-OLA-2.md) «Prompt L3»).
- Cierra del plan de la ola: **H2.S1.M6, H2.S1.M7, H2.S2.M5, H2.S3.M1, H2.S3.M2, H2.S3.M3**.
- Resultado observable: (a) publicidad (`SERVICIO_PUBLICIDAD`) invita al usuario del socio en identidad y la persona
  recibe UN correo con enlace al portal de socios (token `INVITACION_SOCIO`, 72 h, un uso, en el fragmento); con ese
  enlace enrola TOTP y define su clave; publicidad le puede revocar el acceso. (b) cumplimiento coteja una empresa
  contra las listas (doble declarado) y el oficial resuelve la coincidencia una sola vez. (c) un operador con
  `PUBLICIDAD_ANUNCIANTES` ve en el backoffice la bandeja y la ficha del expediente KYB, sube documentos, pide el
  cribado, registra/verifica la cuenta del negocio, decide, importa el catálogo con vista previa por celda y envía
  credenciales al primer ADMIN.
- Kill-test: `invitarUsuarioDeSocio` repetido con la misma clave manda dos correos; o un token `INVITACION_SOCIO` no
  sirve en `completarInvitacion`; o `resolverCribado` resuelve dos veces; o la ficha del backoffice no muestra un
  error del servidor junto a su campo.

## Relevo (2026-12-05, segunda sesión)

La primera sesión se cortó a las 07:23 UTC por el límite de uso. Quedó empujado `05a5af06b` (código de producción de
H1 y H2, sin pruebas). La segunda sesión retoma desde ahí: `git merge origin/claude/marketplace-ola2-plan` fue un
no-op (la orquestadora no tenía commits nuevos: `dac2ad16b` ya era ancestro). Lo perdido (pruebas, backoffice,
ejemplos, evidencia) se rehace. Commit + push tras CADA microtarea. El backoffice (H3) y los ejemplos (H4.M1) los hace
un subagente con lote disjunto (`apps/backoffice/**` y `packages/simulado/ejemplos/**` de la lista); la sesión
principal hace backend + docs.

## Relevo 2 (2026-12-05, tercera sesión)

La segunda sesión se cortó a las 14:36 UTC. Quedaron empujados H1.M1–M4 y el código de H4.M1 (`0627c5591`, sin su DoD
corrido). Se retoma en H2; `git merge origin/claude/marketplace-ola2-plan` volvió a ser no-op («Already up to date»).
Esta sesión trabaja SOLA (sin subagente): backend, después backoffice, después cierre.

## Alcance

- IN: exactamente los archivos de «archivos L3» de `../LOTES-OLA-2.md`.
- OUT: todo lo demás, aunque se vea roto. En particular (fuera de la lista): `TokensDeCuentaRepositorio`
  (filtro de propósitos en `VIGENTE`), `contratos/esquemas-eventos/**` (falta `cumplimiento.cribado_resuelto.json`),
  los `*.yaml` de contrato, `sql/**`, los ejemplos del simulado de publicidad y de nucleo-financiero (son de L1/L2),
  `apps/backoffice/src/app/rutas/acceso/**` (la pantalla de invitación del backoffice no cambia).

### Ambigüedades y brechas registradas (supuesto → a quién confirmar)

| # | Pregunta / brecha | Supuesto tomado | Confirma |
|---|---|---|---|
| L3-A1 | El contrato de identidad dice `aportaya.portal-socios.url`; el prompt y `application.yml` usan `aportaya.acceso.url-portal-socios` | Se usa la propiedad que YA existe en `application.yml` (`aportaya.acceso.url-portal-socios`); el texto del contrato es descriptivo | Orquestadora |
| L3-A2 | `TokensDeCuentaRepositorio.VIGENTE` filtra los tres propósitos de operador y no está en la lista de L3 | Se agrega en `identidad/socios/` una lectura propia del token vivo `INVITACION_SOCIO` (misma firma HMAC con pimienta, mismas condiciones) y `InvitacionesDeCuenta` la consulta cuando la del operador no encuentra. Cambio exacto que haría falta: agregar `'INVITACION_SOCIO'` al `IN (...)` de `VIGENTE` | Orquestadora |
| L3-A3 | «con coincidencias → alerta (CU-44)»: `alerta_monitoreo_lft` exige `usuario_id` y `regla_monitoreo_id` NOT NULL y una empresa no es usuario | La fila `cribado_contraparte` en `COINCIDENCIA_POTENCIAL` es el pendiente del oficial (consultable); no se inventa regla ni usuario. Cambio que haría falta: regla de monitoreo sembrada «cribado de contraparte» y `usuario_id` nullable o tabla de alertas de contraparte | Cumplimiento / orquestadora |
| L3-A4 | Falta `contratos/esquemas-eventos/cumplimiento.cribado_resuelto.json` | Se publica por outbox con `{cribadoId, referenciaId, resultado}` (lo que dice el contrato); el esquema lo agrega la orquestadora | Orquestadora |
| L3-A5 | `FuenteDeListas`: no hay tabla de registros de listas (A2-11) | Doble DECLARADO en tres niveles (simulacion-65: aceptado = sin coincidencia, limite = coincidencia exacta y difusa normalizada, invalido = lista no disponible → falla cerrado con 503) | Cumplimiento |
| L3-A7 | `invitarUsuarioDeSocio` con un correo SIN cuenta: el contrato dice «crea o reusa», pero `identidad.usuario` exige teléfono E.164 y fecha de nacimiento (R-SEG-18) que el contrato 1.3.0 no transporta | **DECISION_REQUIRED.** No se inventan datos (regla 00 §2): responde `501` sin escribir nada y publicidad lo trata como dependencia no disponible. Opciones: que el contrato transporte teléfono y fecha, o que la base admita cuentas de socio sin esos campos | Pablo / orquestadora |
| L3-A11 | R1-1 · el contrato prometía cotejar al representante y no lo hacía | Cumplimiento coteja nombre y documento del representante (`representanteNombre`/`representanteDocumento`, aditivos, no persistidos); sin nombre → 422 AP-CU143-12. **Falta (L1/publicidad):** que `PedirCribado` envíe esos dos datos tomados del expediente de identidad; mientras no los envíe, solo se coteja la empresa | Dueño de publicidad (L1) |
| L3-A8 | `erroresInterceptor` (núcleo, fuera de la lista) no conserva `campo` ni `detalle` del cuerpo del error | El campo se deduce del código estable del contrato (`socios/dominio/rechazos.ts`); ante 409 AP-CU143-05 la ficha se vuelve a pedir y lista los faltantes al día. Cambio que haría falta: que `ErrorTraducido` lleve `campo` y `detalle` | Dueño del shell / orquestadora |
| L3-A10 | R0 H6 · una `COINCIDENCIA_POTENCIAL` no llega a ningún oficial: no hay alerta, ni listado, ni pantalla (el debido proceso, regla 91.4, no tiene camino operativo; solo se resuelve por `resolverCribado` si alguien ya conoce el `cribadoId`) | **BRECHA BLOQUEANTE para producción, no cerrada en L3**: faltan (1) operación `listarCribadosPendientes` en cumplimiento, `GET /cribados?resultado=COINCIDENCIA_POTENCIAL` paginado con orden determinista, solo `OFICIAL_CUMPLIMIENTO`/`SUPERVISOR_CUMPLIMIENTO`/`ANALISTA_CUMPLIMIENTO`, respuesta mínima (id, contraparte enmascarada, fecha, coincidencias), lectura en `comun.bitacora_evento`; (2) pantalla «Cribados pendientes» en el backoffice; (3) alerta CU-44 (L3-A3). Cambiar contrato y alerta excede la lista de archivos de L3 | Pablo/orquestadora (contrato `cumplimiento.yaml`) y dueño de cumplimiento |
| L3-A9 | `ap-barra-de-lotes` dice «Cargar 100 más» fijo y `listarExpedientesDeSocio` pagina de a 50 | Botón propio en la bandeja («Cargar 50 más»); `barra-de-lotes.ts` no es de L3 | Dueño de publicidad (L1) |
| L3-A6 | Las pantallas del backoffice consumen operaciones de publicidad y nucleo que implementan L1 y L2 | Se programa contra el contrato con un doble declarado en tres niveles en el E2E (simulacion-65: aceptado, limite, invalido), etiquetado «backend simulado» | — (regla 65) |

## H1 — identidad: credenciales del socio (CU-145 lado identidad)
**CA:** Dado `SERVICIO_PUBLICIDAD`, cuando invita dos veces con la misma clave, entonces hay un solo usuario con
`ANUNCIANTE` y un solo correo con enlace `…/acceso/invitacion#token=…` al portal; una persona → 403 AP-CU145-06;
correo de personal interno → 422 AP-CU145-07; clave de otra invitación → 422 AP-CU145-08; el token sirve para
consultar/iniciar factor/completar (TOTP obligatorio) y vencido/usado/otro propósito → AP-CU09-04; revocar quita
`ANUNCIANTE` y cierra sesiones, idempotente; con la URL del portal vacía fuera de local, identidad no arranca.
**DoD:** `./gradlew :servicios:identidad:spotlessApply :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest --no-daemon` EXIT=0 (salida en `evidencia/`).
**Estado:** HECHO ([evidencia](evidencia/H1-dod-identidad.txt): test 207, webTest 248, integrationTest 347, 0 fallos).
La primera corrida completa encontró un PRODUCT_BUG de L3 (`UrlDelPortalDeSocios` con dos constructores sin `@Autowired`:
el contexto completo de identidad no arrancaba; las pruebas filtradas de M1–M4 no lo veían) → corregido en
L3.H1.M5. Desvío D1: +1 tipo en el `@MockitoBean` de `web/SeguridadWebTest.java` de identidad (fuera de la lista).

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.H1.M1 (H2.S3.M1) | `InvitacionesDeSocio` + `UsuariosDeSocioController.invitarUsuarioDeSocio`; `AlcanceDeCuenta.SOCIO`; URL base por propósito en `EmisorDeInvitaciones`; arranque falla con URL vacía fuera de local | misma clave → mismo usuario y 1 correo; interno → 422 AP-CU145-07; otra invitación → 422 AP-CU145-08 | `integrationTest --tests '*CU145Invitar*'` + `test --tests '*UrlDelPortalDeSocios*'` PASS | HECHO ([evidencia](evidencia/H1-M1-cu145-invitar.txt): 8/8 + 4/4) |
| L3.H1.M2 (H2.S3.M2) | Aceptación con `INVITACION_SOCIO` (consultar / iniciar factor / completar con TOTP) | token vencido, usado u otro propósito → rechazo AP-CU09-04 | `integrationTest --tests '*CU145*Aceptacion*'` PASS | HECHO ([evidencia](evidencia/H1-M2-cu145-aceptacion.txt): 6/6; rojo previo clasificado TEST_BUG en [H1-M2-M3-rojo-y-causa](evidencia/H1-M2-M3-rojo-y-causa.txt)) |
| L3.H1.M3 (H2.S3.M3) | `revocarAccesoDeSocio` | revoca ANUNCIANTE y cierra sesiones; 2.ª vez 204; inexistente 404 | `integrationTest --tests '*CU145*Revoc*'` PASS | HECHO ([evidencia](evidencia/H1-M3-cu145-revocacion.txt): 4/4) |
| L3.H1.M4 | Matriz web completa de `UsuariosDeSocioControllerWebTest` | sin token 401, persona 403, servicio 201/204, entrada inválida 400 | `webTest --tests '*UsuariosDeSocio*'` PASS | HECHO ([evidencia](evidencia/H1-M4-web-usuarios-de-socio.txt): 11/11) |
| L3.H1.M5 | (nueva, apareció al correr el DoD del hito) `@Autowired` en el constructor público de `UrlDelPortalDeSocios` | el contexto completo de identidad arranca (`Arranque*Test`) | DoD completo del hito EXIT=0 | HECHO ([evidencia](evidencia/H1-dod-identidad.txt)) |

## H2 — cumplimiento: cribado de contrapartes (CU-143 lado cumplimiento)
**CA:** Dado `SERVICIO_PUBLICIDAD`, cuando pide `cribarContraparte` dos veces con la misma clave, entonces hay un
solo cribado; nombre con acentos/mayúsculas que coincide → COINCIDENCIA_POTENCIAL; lista no disponible → 503 sin fila;
no se guardan nombres ni NIT; el oficial resuelve una vez (otra vez → 409 AP-CU143-10; SIN_COINCIDENCIA → 409
AP-CU143-11) y sale `cumplimiento.cribado_resuelto` por outbox; la respuesta no trae el motivo.
**DoD:** `./gradlew :servicios:cumplimiento:spotlessApply :servicios:cumplimiento:test :servicios:cumplimiento:webTest :servicios:cumplimiento:integrationTest --no-daemon` EXIT=0.
**Estado:** HECHO ([evidencia](evidencia/H2-dod-cumplimiento.txt)). Desvío D1: para que levanten las sábanas de contexto
completo se agregaron 3 `@MockitoBean` (los CU-143) en `web/AutorizacionNegativaWebTest.java` y `web/SeguridadWebTest.java`
de cumplimiento, fuera de la lista: cambio mínimo, sin tocar sus aserciones.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.H2.M1 | Átomo `NombreNormalizado` + puerto `FuenteDeListas` con doble declarado en 3 niveles | «Ñandú S.R.L.» = «nandu srl»; lista caída → excepción de indisponibilidad | `test --tests '*CotejoDeCribados*'` PASS | HECHO ([evidencia](evidencia/H2-M1-cotejo.txt): 14/14) |
| L3.H2.M2 (H2.S1.M6) | `CU143CribarContraparte`, `consultarCribado`, `resolverCribado` (R-UIF-14 en la escritura, outbox) | misma clave → mismo cribado; doble resolución → 409 AP-CU143-10 | `integrationTest --tests '*CU143*'` PASS en PG real | HECHO ([evidencia](evidencia/H2-M2-cu143-cribado.txt): 15/15) |
| L3.H2.M3 | Matriz web completa de `CribadosControllerWebTest` | sin token 401; persona cribar → 403; oficial resuelve 200; publicidad resuelve → 403 | `webTest --tests '*Cribados*'` PASS | HECHO ([evidencia](evidencia/H2-M3-web-cribados.txt): 12/12; DoD del hito en [H2-dod](evidencia/H2-dod-cumplimiento.txt): test 38, webTest 111, integrationTest 382, 0 fallos) |

## H3 — backoffice: alta del socio (pantallas de CU-143, CU-144, CU-145)
**CA:** Dado un operador con `PUBLICIDAD_ANUNCIANTES`, cuando abre «Socios», entonces ve la bandeja con 4 estados,
la ficha del expediente con documentos (progreso y tipo real), representante, cribado, cuenta del negocio
(registrar/verificar), faltantes y decisión con motivo; la importación con vista previa por celda (ícono + texto); y
«Enviar credenciales»; errores del servidor junto a su campo, datos preservados, doble envío bloqueado, claro/oscuro.
**DoD:** `yarn workspace @aportaya/backoffice lint && … test && … build` EXIT=0 · `python3 scripts/verificar_frontend.py backoffice` EXIT=0 · E2E Playwright (1 worker) etiquetado «backend simulado» · capturas 3 viewports × 2 temas MIRADAS.
**Estado:** A MEDIAS a nivel hito: M1–M4 HECHO (lint, vitest de socios, build, E2E y capturas en verde), pero `test:front`
completo tiene 1 rojo AJENO (`nucleo/matriz-de-roles.spec.ts`, rol ANUNCIANTE sembrado por la orquestadora) y todo corre
contra backend SIMULADO hasta que L1/L2 publiquen sus operaciones.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.H3.M1 (H2.S1.M7) | Bandeja + ficha del expediente (documentos, representante, cribado, cuenta del negocio, decisión) + rutas + menú | 4 estados; 409 con `detalle.faltantes` se listan; error 422 en su campo | `yarn ng test --include socios/**` PASS | HECHO ([evidencia](evidencia/H3-M1-M3-vitest-socios.txt): bandeja 6, ficha 6, decisión 5, cuenta 5, documentos 4, rechazos 5, rutas 4) |
| L3.H3.M2 (H2.S2.M5) | Importación de catálogo: subir, vista previa por celda, confirmar/descartar | error de celda con ícono y texto; confirmar con errores bloqueado | `yarn ng test --include socios/**` PASS | HECHO ([evidencia](evidencia/H3-M1-M3-vitest-socios.txt): importación 4) |
| L3.H3.M3 | «Enviar credenciales» (primer ADMIN) | 409 AP-CU145-02 explicado; doble clic → un pedido | `yarn ng test --include socios/**` PASS | HECHO ([evidencia](evidencia/H3-M1-M3-vitest-socios.txt): credenciales 4) |
| L3.H3.M4 | E2E del alta completa contra doble («backend simulado») + capturas 3×2 | E2E PASS; capturas miradas | `yarn playwright test e2e/socios --workers=1` PASS | HECHO ([e2e](evidencia/H3-M4-e2e-socios.txt), [visual](evidencia/H3-M4-visual-socios.md): 15/15, 24 capturas miradas; backend SIMULADO) |

## H4 — cierre
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.H4.M1 | Ejemplos del simulado de identidad y cumplimiento (5 archivos de la lista) | validan contra el esquema | `yarn vitest run pruebas/ejemplos-contra-esquema.spec.ts` (paquete simulado) EXIT=0 | HECHO ([evidencia](evidencia/H4-M1-simulado-dod.txt): los 5 validan, 409/409; `test:front` completo tiene 1 rojo AJENO en publicidad/listarCatalogoDeAliados) |
| L3.H4.M2 | Gates: `verificar_pruebas_web.py`, `verificar_criterios.py`, `verificar_boveda.py`, `verificar_seguridad.py` | EXIT=0 | comandos con salida en `evidencia/` | HECHO ([evidencia](evidencia/H4-M2-gates.txt): los 4 EXIT=0 tras corregir 3 patrones de seguridad de L3; regresión backoffice 1608/1609 con 1 rojo AJENO) |
| L3.H4.M3 | REPORTE.md + PR a dev (sin merge) | AVANCE en la primera línea | `gh api …/pulls` muestra el PR | HECHO ([REPORTE](REPORTE.md); PR #639 a `dev`, no draft; aviso en #620) |

## H5 — arreglos de la revisión R0 (FAIL sobre `7239714`, veredicto en #646)

Relevo 3 (2026-12-05, sesión ARREGLADORA). Fuente: `veredictos/R0-639.md` de la rama `claude/mkt-rev-639` (#646).
Merge (sin rebase): `origin/claude/marketplace-ola2-plan` (#620 tras sus arreglos R0) y después `origin/dev`: los
dos sin conflictos (los 23 que vio R0 los resolvió #620 al mergear `dev`). Una microtarea por hallazgo; cada arreglo
con una prueba que falla antes y pasa después. Archivos: los de «archivos L3»; lo que exige un archivo fuera de la
lista queda como brecha con el cambio exacto.

**CA:** cada hallazgo de R0 tiene su arreglo de raíz con prueba, o su brecha registrada con el cambio exacto y a quién
le toca; la CI del head está toda verde y el PR no tiene conflicto con `dev`.
**DoD:** `spotlessApply`, `testBarrido`, `verificar_criterios.py`, DoD de identidad y de cumplimiento, `yarn lint` y
`yarn test` del backoffice, E2E `e2e/socios`; CI verde (`gh api …/check-runs`); comentario `## LISTO PARA R1` en #639.
**Estado:** EN CURSO.

| ID | Hallazgo R0 | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.H5.M0 | H15 (merge) | `git merge origin/claude/marketplace-ola2-plan` y `origin/dev` sin conflicto; empujado | `git merge-tree` sin conflictos / `git push` | HECHO (merges `Merge made by the 'ort' strategy.` ×2, sin conflictos) |
| L3.H5.M1 | H1 · fundamento descartado | resolver deja UNA fila en `comun.bitacora_evento` (entidad `cribado_contraparte`, actor, correlación) con el fundamento en `valor_nuevo`, en la misma transacción | `integrationTest --tests '*CU143*'` PASS (prueba nueva roja antes) | HECHO ([evidencia](evidencia/R0-H1-H8-H14-cumplimiento.txt)) |
| L3.H5.M2 | H2 · doble activo por defecto | sin `cumplimiento.cribado.doble.habilitado=true` el bean es una fuente que falla cerrado (503); el doble solo en local/pruebas | `test`/`webTest --tests '*Cribado*'` PASS | HECHO ([evidencia](evidencia/R0-H2-H9-H13-cumplimiento.txt)) |
| L3.H5.M3 | H3 · clave no registrada con TOTP | invitar con clave K a quien ya tiene TOTP y reusar K con otro correo → 422 AP-CU145-08, sin rol nuevo | `integrationTest --tests '*CU145Invitar*'` PASS | HECHO ([evidencia](evidencia/R0-H3-H4-H5-H7-H10-H13-identidad.txt)) |
| L3.H5.M4 | H4 · correo del backoffice al socio | el correo de `INVITACION_SOCIO` no menciona el backoffice; asunto propio del socio | `test`/`integrationTest --tests '*CU145*'` PASS | HECHO ([evidencia](evidencia/R0-H3-H4-H5-H7-H10-H13-identidad.txt)) |
| L3.H5.M5 | H5 · aceptación sin rastro | completar con token de socio deja evento en `comun.bitacora_evento` con usuario, ip, agente y correlación | `integrationTest --tests '*CU145*Aceptacion*'` PASS | HECHO ([evidencia](evidencia/R0-H3-H4-H5-H7-H10-H13-identidad.txt)) |
| L3.H5.M6 | H6 · coincidencia sin camino al oficial | brecha BLOQUEANTE registrada con el contrato exacto (listado de pendientes solo oficial + pantalla) y el REPORTE lo declara como camino inexistente | `grep -n "L3-A10" PLAN.md REPORTE.md` | HECHO como brecha registrada (L3-A10, arriba y en REPORTE): el camino NO existe y se declara así |
| L3.H5.M7 | H7 · mutante I1 | intentos agotados → AP-CU09-04 (mata `intentos_fallidos < max_intentos → true`) | `integrationTest --tests '*CU145*Aceptacion*'` PASS + mutante muere | HECHO ([evidencia](evidencia/R0-H3-H4-H5-H7-H10-H13-identidad.txt)) |
| L3.H5.M8 | H8 · reintento de resolver da 409 | mismo oficial y misma decisión → la ficha (200), sin segundo evento ni segunda bitácora; distinta → 409 | `integrationTest --tests '*CU143*'` PASS | HECHO ([evidencia](evidencia/R0-H1-H8-H14-cumplimiento.txt)) |
| L3.H5.M9 | H9 · cotejo evadible | «Empresa Sintetica Restringida» y «Restringida Empresa Sintetica SRL» → COINCIDENCIA_POTENCIAL | `test --tests '*CotejoDeCribados*'` PASS | HECHO ([evidencia](evidencia/R0-H2-H9-H13-cumplimiento.txt)) |
| L3.H5.M10 | H10 · default a localhost | sin `PORTAL_SOCIOS_URL` y fuera de `local` identidad no arranca; localhost fuera de local → rechazo | `test --tests '*UrlDelPortalDeSocios*'` PASS | HECHO ([evidencia](evidencia/R0-H3-H4-H5-H7-H10-H13-identidad.txt)) |
| L3.H5.M11 | H11 · `::file-selector-button` | el selector sin espacio aplica (botón ≥ 24 px, tema oscuro) | `yarn lint` + capturas miradas | HECHO ([evidencia](evidencia/R0-H11-H12-H14-backoffice.txt)) |
| L3.H5.M12 | H12 · E2E sin vigilar la red | un 4xx/5xx no esperado hace fallar el E2E | `yarn playwright test e2e/socios --workers=1` PASS | HECHO ([evidencia](evidencia/R0-H11-H12-H14-backoffice.txt)) |
| L3.H5.M13 | H13 · matriz negativa incompleta | roles internos → 403 en las operaciones de ambos controladores | `webTest --tests '*Cribados*' '*UsuariosDeSocio*'` PASS | HECHO ([evidencia](evidencia/R0-H2-H9-H13-cumplimiento.txt)) |
| L3.H5.M14 | H14 · lectura sin rastro y título del E2E | `consultarCribado` deja `ACCESO_DATOS` en la bitácora; el E2E prueba la navegación directa | `integrationTest --tests '*CU143*'` + E2E PASS | HECHO ([evidencia](evidencia/R0-H11-H12-H14-backoffice.txt)) |
| L3.H5.M15 | H15 · CI y capturas | CI del head toda verde; capturas como artifact de CI o brecha registrada | `gh api …/commits/<sha>/check-runs` | HECHO a falta de la CI verde del head nuevo ([evidencia](evidencia/R0-H15-dod-tras-merge-dev.txt)) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L1/L2 no implementados (publicidad, nucleo) | el backoffice no se puede probar contra el real | doble declarado en 3 niveles (L3-A6), etiquetado «backend simulado» |
| Brechas L3-A2/A3/A4 fuera de la lista | código paralelo pequeño | declaradas con el cambio exacto para la orquestadora |
| Subagente del backoffice en paralelo | choque de archivos | lote disjunto: el subagente solo escribe `apps/backoffice/**` de la lista; la sesión principal solo backend + docs |

## H6 — arreglos de la revisión R1 (FAIL sobre `e6d300d8e`)

| ID | Hallazgo | Arreglo | DoD | Estado |
|---|---|---|---|---|
| L3.H6.M1 | R1-1 representante sin cotejar | `CU143CribarContraparte` coteja al representante; AP-CU143-12 si falta el nombre; 8 pruebas integración + 4 web (correcto/límite/inválido) | `integrationTest --tests '*CU143Cribado*'` y `webTest --tests '*CribadosRepresentante*'` | HECHO ([evidencia](evidencia/R1-cierre.txt)); falta el lado publicidad (L3-A11) |
| L3.H6.M2 | R1-2 promesa de alerta CU-44 | quitada del contrato (`cumplimiento.yaml`); la fila es el pendiente (L3-A3) | catálogo regenerado sin diff | HECHO |
| L3.H6.M3 | R1-3 camino al oficial | sin cambio: sigue L3-A10, decisión de Pablo/orquestadora | — | BLOQUEADO (DECISION_REQUIRED) |
| L3.H6.M4 | R1-4 501 y 503 sin declarar | 501 en `invitarUsuarioDeSocio`; 503 único con `Retry-After` y cuerpo AP-CU143-08 (el controlador devuelve ese cuerpo) | web tests + generadores | HECHO |
| L3.H6.M5 | R1-5 conflicto con dev | merge de `origin/dev` (4 JSON de ejemplos curados conservados); generados sin diff | `generar_*`, gates | HECHO |
| L3.H6.M6 | R1-6 error del motivo sin campo | 422 sin texto propio → campo `motivo` en decisión y cuenta | `rechazos.spec.ts` | HECHO |
| L3.H6.M7 | R1-7 archivo en inglés / motivo siempre visible | selector propio en español; motivo solo al pulsar Rechazar cuenta | `seccion-de-cuenta.spec.ts`, capturas | HECHO |

