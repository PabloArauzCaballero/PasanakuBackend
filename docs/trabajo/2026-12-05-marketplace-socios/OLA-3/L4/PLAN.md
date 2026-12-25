# Plan — Ola 3 · L4: bandeja del socio con carpetas (Angular)

- Fecha: 2026-12-05 · Repos afectados: PasanakuBackend · Rama: `claude/mkt-ola3-L4-portal` (la fija el «Prompt L4»)
- Base: `origin/claude/marketplace-ola3-plan` @ `3fd76d94c` (PR #619, sin mergear a `dev` al arrancar)
- Predecesor: [OLA-3/PLAN.md](../PLAN.md) H3.S4 · [LOTES-OLA-3.md](../LOTES-OLA-3.md) «L4» y «Prompt L4»
- Resultado observable: un miembro ADMIN/ATENCIÓN del socio ve, en la página de prueba del paquete
  `@aportaya/chat-socios`, su bandeja con carpetas (Todas, Sin carpeta, propias con no leídas), crea/renombra/borra
  carpetas con confirmación, mueve una conversación con «Mover a…» por teclado, abre una conversación con texto,
  imagen, audio, ubicación y reacciones, y la borra/bloquea/silencia/apaga el visto; un miembro VENTAS ve el estado
  «sin permiso» que orienta. Todo contra un **doble declarado** de L1/L2 (regla 65).
- Kill-test: `yarn workspace @aportaya/chat-socios test:front` con el caso «VENTAS → 404 → estado sin permiso» y
  «evento con version local+2 → pide el hueco» en rojo, o una captura de la bandeja sin carpetas en tema oscuro.

## Alcance

- IN (lista exacta de «archivos L4»): `packages/chat-socios/` · `yarn.lock` y `tsconfig.base.json` (solo registrar el
  workspace y el alias `@aportaya/chat-socios/*`) · `docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L4/`.
- OUT: `packages/ui` (las brechas se componen dentro del paquete y se registran), el contrato `conversaciones.yaml`
  y `tiempo-real-v1.md` (congelados), `scripts/verificar_frontend.py` (no está en la lista: ver ambigüedad A2),
  `apps/portal-socios` (Ola 2; no existe en la base), backend L1/L2, CI.

## Hallazgos (fase 1)

- `apps/portal-socios` **no existe** en la base (`ls apps` → `backoffice movil web`); ninguna rama remota de la Ola 2
  L4 al arrancar (`git ls-remote` solo muestra `claude/marketplace-ola2-plan`). Todo vive en el paquete.
- Contrato: `servicios/conversaciones/src/main/resources/openapi/conversaciones.yaml` 0.1.0 (operaciones de CU-153,
  154, 155, 156, 157 — numeración R0; `Conversacion`, `Mensaje`, `Carpeta`, `EventoDeConversacion`, `BoletoDeTiempoReal`, `Error`).
  Protocolo: `protocolo/tiempo-real-v1.md` (`autenticar` primero con boleto, `reanudar` ≤ 200, regla de versión,
  cierres 1000/1001/1002/1008/1009/1011/4401/4408/4429, backoff 0,5 s a 30 s con boleto nuevo en cada intento).
- Cliente TS generado: `./gradlew :servicios:conversaciones:generarClienteAngular` → `clientes/angular/conversaciones`
  (gitignored; el CI lo regenera en el job `contratos` y lo pasa al job `frontend`). Se consumen **solo tipos**.
- Modelo de paquete: `packages/ui` (Angular 22.2, standalone, OnPush, zoneless, Vitest por `@angular/build:unit-test`,
  `vitest-axe`). Reuso: `ap-boton`, `ap-dialogo` (foco atrapado y restaurado), `ap-dialogo-de-confirmacion`,
  `ap-campo`, `ap-lista-de-opciones` (`<select>` nativo), `ap-estado-vacio` (motivo `porPermiso`), `ap-estado-de-error`,
  `ap-esqueleto`, `ap-avatar`, `ap-icono`, `ap-punto`.
- **Relevo 2026-12-05 (14 h UTC):** la primera sesión se cortó a las 07:23 UTC tras empujar M0 y M1. Esta sesión mergeó
  `origin/claude/marketplace-ola3-plan` @ `03e2c98cc` (arreglos R0, sin conflictos). R0 renumeró los CU de la Ola 3
  (CU-150…157 → CU-151…158, y los códigos `AP-CU15x` con ellos) y agregó al protocolo el cierre **4403** (sin acceso a
  ninguna conversación: no reconecta, vuelve a la bandeja por REST). Se agrega H3.S4.M7 (nombrada «M1R» en el commit `e4337e784`) para adaptarse.
- `apps/portal-socios` existe solo en la rama de la Ola 2 (`origin/claude/mkt-ola2-L4-portal-socios`), no en mi base:
  se lee para alinear (token del socio activo, gateway), no se mergea ni se toca.
- **Relevo 2 (2026-12-05, 15 h UTC):** la segunda sesión se cortó a las 14:36 UTC tras empujar M2. Merge de la orquestadora: «Already up to date». `repo.yarnpkg.com` está bloqueado por la política de red del entorno: yarn 4.18.0 se tomó de `@yarnpkg/cli-dist` del registro npm (misma versión que `packageManager`); `yarn install` sin cambios en `yarn.lock`. Línea base `test:front` 50/50.
- `scripts/verificar_frontend.py` no conoce el blanco `chat-socios` (sus blancos: `diseno|ui|movil|backoffice|web|todo`).

## Ambigüedades registradas

| # | Pregunta | Supuesto tomado | Confirmar con |
|---|---|---|---|
| A1 | ¿Cuál es el `socioId` y el rol del miembro en el portal? | Lo inyecta quien monte el contenedor (token `SOCIO_DEL_PORTAL`); el rol NO se decide en el cliente: un 404 de la bandeja se muestra como «sin permiso» | Ola 2 (portal) |
| A2 | El DoD pide `python3 scripts/verificar_frontend.py chat-socios`, pero el script no tiene ese blanco y no está en la lista L4 | El paquete trae `pruebas/verificar.py` con las mismas reglas del blanco `ui` y lo corre en su `lint`; se registra la brecha con el cambio exacto para la orquestadora | Orquestadora Ola 3 |
| A3 | Un 404 de `listarBandejaDelSocio` no distingue «no es miembro» de «es VENTAS» (a propósito, BOLA) | La UI muestra un único estado «sin permiso» que orienta a pedir el rol ATENCIÓN al ADMIN del socio | Producto (Pablo) |
| A5 | `python3 scripts/verificar_frontend.py chat-socios` (DoD) sale «TODO OK» con exit 0 **sin revisar nada**: el blanco no existe y el script no rechaza blancos desconocidos | No se cuenta como evidencia; la evidencia es `pruebas/verificar.py` (corre en `lint`). Se pide a la orquestadora agregar el blanco y rechazar los desconocidos | Orquestadora Ola 3 |
| A4 | La rama sugerida en el resumen (`claude/mkt-ola3-L4-portal`) y la de la tarea programada (`claude/mkt-ola3-L4-bandeja`) difieren | Manda el «Prompt L4», que la fija: `claude/mkt-ola3-L4-portal` | Orquestadora |

## H3 · S4 — Bandeja del socio con carpetas (lote L4)

**CA:** Dado un miembro ADMIN/ATENCIÓN, cuando abre la bandeja, entonces ve carpetas, conversaciones y la conversación
elegida con los cuatro estados, en claro y oscuro, operable por teclado; dado un VENTAS, ve «sin permiso».
**DoD:** los comandos del DoD de L4 (typecheck, lint, test:front, test:a11y, verificador) en verde con salida literal
en `evidencia/`; capturas 3 viewports × 2 temas inspeccionadas (fuera del repo, regla 95.7.1).
**Estado:** EN CURSO — microtareas M0–M5 y M7 HECHO contra el doble; M6 (reporte, PR, CI) en curso. El hito no puede pasar de `VERIFIED_FUNCTIONAL` contra el doble hasta integrar con L1/L2 reales y con `apps/portal-socios`.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S4.M0 | Esqueleto del paquete `@aportaya/chat-socios` (workspace, alias, angular.json, tsconfig, eslint, verificador) | `yarn workspace @aportaya/chat-socios typecheck` reconoce el paquete | `yarn workspace @aportaya/chat-socios typecheck && … lint` → exit 0 | HECHO — [evidencia](evidencia/h3-s4-m0-esqueleto.txt) |
| H3.S4.M1 | Servicio de datos con signals + autómata de socket (boleto por POST, `autenticar` primero, backoff con jitter, `reanudar`, dedupe por (conversación, versión), hueco por REST) + doble declarado en 3 niveles | un evento repetido se descarta, uno con hueco pide `eventos?desdeVersion`, 4401 pide boleto nuevo, 1002 no reconecta | `yarn workspace @aportaya/chat-socios test:front` → specs de `dominio/` en verde | HECHO — [evidencia](evidencia/h3-s4-m1-dominio.txt) (35/35, contra el doble) |
| H3.S4.M7 | (antes «M1R»; renumerada porque `plan_status.py` la contaba como duplicado de M1) Adaptación a R0: códigos `AP-CU15x` renumerados (+1) en errores, doble y specs; cierre 4403 → estado `SIN_ACCESO` sin reconectar y relectura de la bandeja | el doble responde 409 `AP-CU155-01` y se muestra su mensaje; un 4403 deja el socket en `SIN_ACCESO` sin programar reintento | `yarn workspace @aportaya/chat-socios test:front` → verde | HECHO — [evidencia](evidencia/h3-s4-m1r-adaptacion-r0.txt) (37/37, contra el doble) |
| H3.S4.M2 | Bandeja con carpetas: lista de carpetas, lista de conversaciones, diálogos crear/renombrar/borrar/«Mover a…», contenedor `BandejaDelSocioComponent` | VENTAS (404) ve «sin permiso»; 409 `CARPETA_DUPLICADA` se muestra en el campo; 30 carpetas deshabilitan «Nueva carpeta» | `test:front` → specs de bandeja en verde | HECHO — [evidencia](evidencia/h3-s4-m2-bandeja.txt) (13 specs del contenedor, 50/50 total, contra el doble) |
| H3.S4.M3 | Conversación del socio: burbujas (texto, imagen, audio, ubicación con enlace a mapas, borrado), reacciones, barra de composición, bloquear, silenciar, visto | cargando/datos/vacío/error; el texto escrito se preserva ante un fallo de envío | `test:front` → specs de conversación en verde | HECHO — [evidencia](evidencia/h3-s4-m3-conversacion.txt) (14 specs de `ConversacionAbierta`, 64/64 total, contra el doble) |
| H3.S4.M4 | Accesibilidad: axe en claro y oscuro sobre bandeja y conversación, teclado en «Mover a…» y en el modal | 0 violaciones; el foco vuelve a quien abrió el diálogo | `yarn workspace @aportaya/chat-socios test:a11y` → verde | HECHO — [evidencia](evidencia/h3-s4-m4-a11y.txt) (18/18: axe claro+oscuro en 7 vistas y diálogos, foco restaurado, teclado; contraste en M5) |
| H3.S4.M5 | Página de prueba del paquete + capturas 3 viewports × 2 temas (bandeja, conversación, vacío, error, sin permiso) inspeccionadas | capturas sin recortes ni contraste roto, consola sin errores | `node pruebas/capturas.mjs` → lista de PNG + «consola: 0 errores» | HECHO — [evidencia](evidencia/h3-s4-m5-capturas.txt) (60 capturas inspeccionadas, consola 0 errores; 5 defectos visuales hallados y corregidos) |
| H3.S4.M6 | Reporte, PR a `dev` y CI | REPORTE con AVANCE en la primera línea; PR abierto, no draft | `python3 .claude/hooks/plan_status.py` + URL del PR | HECHO — PR #633 (no draft) · [evidencia](evidencia/h3-s4-m6-cierre.txt) |
| H3.S4.M8 | Rojo de CI del PR #633: `verificar_seguridad.py` prohíbe `Math.random` (jitter del backoff en `puertos.ts`) → `crypto.getRandomValues` | el verificador de seguridad sale exit 0 y la suite del paquete sigue en verde | `python3 scripts/verificar_seguridad.py` → `TODO OK` | HECHO — [evidencia](evidencia/h3-s4-m8-ci-seguridad.txt) |


### Arreglos de la revisión R0 (veredicto FAIL sobre `a52f1c9fe`, PR #647 · `veredictos/R0-633.md`)

Relevo 3 (2026-12-05, tarde): arregladora de R0. Se mergearon `origin/claude/marketplace-ola3-plan` @ `a88524248`
y `origin/dev` @ `f6a5b889f` sin conflictos (merge, no rebase) → head `fa6ae14f0`. No se mergeó #637: L4 no toca
`apps/portal-socios` y el hallazgo 8 se resuelve documentando el montaje. Cada hallazgo lleva su spec que falla antes y pasa después.

| ID | Hallazgo R0 | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S4.M9 | 7 · sin CI y conflicto con `dev` | la rama mergea limpio con `dev` y la CI del head corre | `git merge-tree --write-tree --name-only HEAD origin/dev` sin conflictos + `gh pr checks 633` en verde | HECHO — `origin/dev` (`aa8edf9ef`) mergeado sin conflictos, `yarn install --immutable` OK, ejemplos del simulado regenerados (`4e7843cd3`); CI de `817a8efeb`: en verde salvo OSV-Scanner (`minimatch` 11.0.9, heredado de dev: [evidencia](evidencia/h3-s4-r0-osv-minimatch.txt)); después `origin/dev` con #664 (minimatch 11.0.10) mergeado en `08a2189a6` |
| H3.S4.M10 | 1 · la reconexión pierde mensajes | una relectura de la bandeja con `ultimaVersion > local` pide el hueco y el hilo abierto muestra el mensaje llegado durante el corte | spec S5 en `test:front` (rojo antes, verde después) | HECHO — S5 y 2 specs de `tiempo-real` en verde; rojo previo en [evidencia](evidencia/h3-s4-r0-rojo-antes.txt), después en [evidencia](evidencia/h3-s4-m10-reconexion.txt) (contra el doble) |
| H3.S4.M11 | 2 · fallo al releer borra lista, conversación y borrador | un 503 al releer deja lista, conversación y borrador y muestra `ap-alerta` con «Volver a intentar» | spec S2 en `test:front` | HECHO — S2 (relectura y primera lectura) en verde y 13 specs del contenedor sin regresión: [evidencia](evidencia/h3-s4-m11-relectura.txt) (contra el doble) |
| H3.S4.M12 | 3 · mover/filtrar cierra la conversación y pierde el borrador | mover la abierta fuera del filtro (o «Solo sin leer») conserva conversación y borrador; «Volver a la bandeja» siempre presente | specs S1 y S1-sin-leer en `test:front` | HECHO — 4 specs S1 (escritorio, «Solo sin leer», volver y reabrir, teléfono con «Volver») en verde, contenedor y conversación sin regresión: [evidencia](evidencia/h3-s4-m12-panel-y-borrador.txt) (contra el doble) |
| H3.S4.M13 | 4 · se ignora `proximoCursor` | el doble pagina de a 50; «Cargar más conversaciones» lleva de 50 a 230 y desaparece | spec 230 en `test:front` | HECHO — S3 (50→100→150→200→230, el botón desaparece, todas las llamadas con `limite=50`; el filtro reinicia) en verde: [evidencia](evidencia/h3-s4-m13-paginacion.txt) (contra el doble; queda en rojo solo S6, de M15) |
| H3.S4.M14 | 5 · foco en `<body>` tras mover | tras mover fuera de la vista el foco queda en el título de la lista | spec de foco en `test:a11y` | HECHO — rojo «expected <body> to be <h2>» antes, 19/19 después: [evidencia](evidencia/h3-s4-m14-foco.txt) (jsdom contra el doble; Chromium en M20) |
| H3.S4.M15 | 6 · envío persistido con respuesta perdida | al llegar el mensaje propio con el mismo `idCliente` se limpian borrador y error | spec `enviarPersisteYCae` en `test:front` | HECHO — S6 en verde y `test:front` 76/76: [evidencia](evidencia/h3-s4-m15-envio-reconciliado.txt) (contra el doble, falla `enviarPersisteYCae`) |
| H3.S4.M16 | 9 · mapa en OpenStreetMap y D10 dice Google/Apple | el enlace de ubicación abre Google Maps | spec del formato en `test:front` | HECHO — 3 rojos antes, 17/17 después (correcto, límite, inválido): [evidencia](evidencia/h3-s4-m16-mapa.txt) |
| H3.S4.M17 | 11 · acciones visibles siempre y leídas en el `role="log"` | un solo botón «Acciones» (con `aria-expanded`) por mensaje; Reaccionar y Borrar aparecen recién al abrirlo; el comentario dice lo que hace el código | spec en `test:a11y` | HECHO — rojo «expected 0 to be 6» antes; 99/99 (front + a11y) después: [evidencia](evidencia/h3-s4-m17-acciones.txt). `ap-boton` no expone `aria-expanded` (brecha de `packages/ui`, fuera de L4): `<button>` nativo con tokens |
| H3.S4.M18 | 8 · montaje no compila solo | REPORTE lista las ediciones exactas del PR de montaje y con ellas el portal compila y pasa sus tests | worktree descartable L4 + #637 @ `350507186`: `typecheck` + `build` + `test` del portal | HECHO — typecheck 0, build 0, 118/118; aparece una 6.ª edición (`shell.spec.ts`): [evidencia](evidencia/h3-s4-m18-montaje.txt), [parche](evidencia/h3-s4-m18-montaje.patch) |
| H3.S4.M19 | 10 · avance inconsistente y capturas no publicadas | cuerpo del PR y REPORTE con el mismo AVANCE (de `plan_status.py`); capturas regeneradas y miradas | `python3 .claude/hooks/plan_status.py` + capturas | HECHO — 60 capturas regeneradas (3 viewports × 2 temas × 10 estados), consola 0 errores, miradas (móvil oscuro con «Acciones» abierto, tableta clara, escritorio oscuro con error); AVANCE de REPORTE y cuerpo del PR = 21 microtareas. Evidencia: [regresión local](evidencia/h3-s4-r0-regresion-local.txt). Publicación como artifact de CI: brecha declarada (requiere tocar `ci.yml`, fuera de L4) |
| H3.S4.M20 | cierre | regresión local (install, lint, test, e2e del paquete, testBarrido, verificar_criterios) y CI del head en verde; comentario `## LISTO PARA R1` | salidas en `evidencia/h3-s4-r0-*.txt` + `gh pr checks 633` | HECHO — regresión local ([evidencia](evidencia/h3-s4-r0-regresion-local.txt)): typecheck 0, lint OK, front 79/79, a11y 20/20; CI de `817a8efeb` sin rojos propios |

### Arreglo de la revisión R1 (veredicto FAIL sobre `986449b0c`, comentario 7459233225 del PR #633)

Relevo 4 (2026-12-06): arregladora de R1. Hallazgo único N1 (medio, regla 95.3.3).

| ID | Hallazgo R1 | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S4.M21 | N1 · el evento `MENSAJE_NUEVO` con el `idCliente` de un envío perdido vacía el campo aunque la persona ya editó el texto | dado un envío guardado con la respuesta perdida, cuando la persona edita el texto y después llega el evento con ese `idCliente`, entonces el campo conserva lo editado y desaparece el error; si el texto no cambió, el campo se vacía (S6) | spec S7 (nuevo, rojo antes) + S6 en `yarn workspace @aportaya/chat-socios test:front` | HECHO — S7 rojo antes («expected '' to be 'otra cosa distinta'»), 11/11 después: [evidencia](evidencia/h3-s4-m21-n1-borrador-editado.txt); `darPorEnviado()` vacía solo si `borrador().trim()` sigue igual a lo enviado (contra el doble) |
| H3.S4.M22 | cierre R1 | merge de `origin/dev` sin rebase; typecheck, lint, test:front y test:a11y del paquete en verde; comentario `## LISTO PARA R2` | salidas en `evidencia/h3-s4-r1-*.txt` | HECHO — merge de `origin/dev` (`9e0ea756d`) sin conflictos; typecheck 0, lint OK, front 80/80, a11y 20/20, `verificar_boveda.py` y `verificar_seguridad.py` OK: [evidencia](evidencia/h3-s4-r1-regresion-local.txt) |

### Doble declarado (regla 65) — contrato de L1 (REST 0.1.0) y L2 (`aportaya.chat.v1`)

Vive en `packages/chat-socios/src/doble/` y se declara en el código y en el REPORTE. Niveles:

- **Correcto:** bandeja con conversaciones, 3 carpetas con no leídas, mensajes de los seis tipos, boleto + `listo` +
  eventos en vivo (`MENSAJE_NUEVO`, `REACCION`, `VISTO`).
- **Límite:** 30 carpetas (crear deshabilitado y 422 `LIMITE_DE_CARPETAS` si se fuerza), bandeja vacía, carpeta vacía,
  evento con versión con hueco (pide `listarEventosDeConversacion`), evento repetido (se descarta), mensaje borrado.
- **Inválido:** 404 de VENTAS, 409 `CARPETA_DUPLICADA`, cierre 4401 (boleto nuevo), 1002 y 4403 (no reconectan), red caída
  (500/0 → estado de error con reintento), 409 `CONVERSACION_BLOQUEADA` al enviar.

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| L1/L2 no implementados (501) | Nada se verifica contra TEST | Doble en tres niveles; «No cubierto» lo declara |
| `apps/portal-socios` no existe | El contenedor no está montado en ninguna ruta | Se deja la línea exacta para la Ola 2 en el REPORTE |
| Capturas no se versionan (regla 95.7.1) | Sin artifact de CI propio | Se inspeccionan en la sesión y se declaran en el REPORTE |
