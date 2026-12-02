# Informe R4 — revisión ultra estricta de `claude/mvp-ejec4-portal-ciclo`

> **VEREDICTO FINAL DEL PORTAL (pasada final, `3a87419b`): APROBADO CON OBSERVACIONES.** Ningún hallazgo del portal queda en Alta ni Media de producto; observaciones abiertas: R4-04 residual (el README del ensayo no lista los artefactos generados), R4-21 (copy), R4-14/15/16 (Bajas previas). Fuera del portal (backend, EJEC-10): R4-01, R4-03 (Altas) y R4-12 (Media). Detalle en [Pasada final](#pasada-final--3a87419b).

- Fecha: 2026-12-02 · Rama revisada: `claude/mvp-ejec4-portal-ciclo` @ `4fb3359c` y luego `a7cf91f9` (UX-P-01), contra `origin/dev` @ `da44e755`
- Revisora: sesión R4 (no corrige código de producto). Plan: [PLAN.md](./PLAN.md) · Reporte: [REPORTE.md](./REPORTE.md)
- Evidencia propia: `evidencia/` (salidas `r4-*.txt`, capturas `evidencia/capturas/r4-*.png`, la prueba de reproducción usada
  `evidencia/revision-r4.e2e.ts.txt`, que se corrió como `apps/backoffice/e2e/revision-r4.e2e.ts` y se borró después).
- **Todo lo reproducido por esta revisora corre contra DOBLE** (`page.route`, datos sintéticos) o es lectura de código. No se
  levantó el backend real (ver ítem 2, e2e real = BLOCKED).

## Veredicto por ítem

| # | Ítem | Veredicto | Resumen |
|---|---|---|---|
| 1 | Diff vs alcance | **PASS** | 217 archivos: todos bajo `apps/backoffice/**` o `docs/trabajo/2026-12-01-ejec4-portal-ciclo/**`. `clientes/angular` no se tocó (es generado e ignorado). `retiros/` tampoco (ver ítem 4). |
| 2a | typecheck | **PASS** (con entorno) | `yarn typecheck` EXIT 0 — solo después de generar clientes Angular (Gradle). En checkout limpio: EXIT 2, 181 errores TS (ENVIRONMENT, R4-11). |
| 2b | lint | **PASS** | `yarn lint` EXIT 0 («TODO OK»). |
| 2c | unit mesa + rutas | **PASS** | 5 archivos / 29 tests (14 mesa + 11 rutas + 4 a11y). |
| 2d | test:front completo | **PASS** (con entorno) | 203 / 1451, EXIT 0 — tras `packages/simulado` build. Antes: 10 fallos ENOENT `simulado/generado/erp.json` (ENVIRONMENT). |
| 2e | test:a11y | **PASS** | 48 / 102, EXIT 0. |
| 2f | e2e mesa contra doble | **PASS** | 3/3 `--retries=0`. |
| 2g | e2e real (A/B/C, recorrido H2) | **BLOCKED** | No reproducible desde el repo: el proxy multi-servicio usado no está commiteado (`proxy.real-local.json` solo enruta a identidad :8081), y operadores `OP_*` con TOTP y `MESA_*` salen de SQL manual con secretos en el scratchpad de otra sesión. Ver R4-04. |
| 3 | Mesa de entregas (dinero por id, confirmación, step-up, bloqueo, idempotencia, quién autorizó, separación de funciones) | **FAIL** | Confirmación y bloqueo: PASS. Idempotency-Key por contenido: PASS. Importes del fondeo: salen de la respuesta del backend, no del state ni del cliente: PASS. **Autorizar a ciegas** (R4-03), **sin step-up** (R4-12), **separación de funciones solo en la UI y en memoria** (R4-01, viola 95.6.1). «Quién autorizó»: se ve solo en la sesión que autorizó (signal en memoria), no al emitir por enlace. |
| 4 | UX-P-01 retiros | @`4fb3359c` **FAIL** · @`a7cf91f9` **PASS contra doble** con residuos | En `4fb3359c`: 0 importes, sin diálogo, 1 clic = 1 POST. En `a7cf91f9`: la orden se lee de la bandeja del servidor, 4 estados, confirmación con el neto; reproducido por enlace directo sin state. Residuo: más allá de 1000 órdenes afirma «no está esperando» (R4-02). Step-up: la decisión de no simularlo en el cliente es **correcta** (R4-12). UX-P-03..10 y UX-P-06: declarados TODO en el REPORTE de `a7cf91f9`. |
| 5 | ≥20 capturas | **FAIL** | 20 miradas (lista abajo). Defectos: total engañoso, CON_PENDIENTE que invita a autorizar, UUID truncados sin eco en el diálogo, tipografía literal, capturas reales previas a los arreglos. |
| 6 | e2e: locators, waits, consola/red, etiqueta del doble | **FAIL** (parcial) | Locators por rol/etiqueta: PASS. Sin `waitForTimeout`: PASS. Doble etiquetado: PASS. **Consola/red**: se filtran todos los 4xx y la red no se afirma (R4-05). |
| 7 | Importes: decimal exacto + moneda | **PASS** | Sin `parseFloat`/`Number(`/`toFixed` en la mesa; cadena decimal + moneda al `ap-desglose-de-cobro`; total oculto si las monedas difieren (`paso-fondeo.ts:94-99`). |
| 8 | Palabras del reporte vs evidencia | **FAIL** | «mesa `VERIFIED` contra real» sin corrida verde completa de A ni B y con código cambiado después; «A-01 `VERIFIED` contra doble»; H1.S2 en COMPLETADO con M1/M2 A MEDIAS; «sin errores de consola» con 401/422 filtrados (R4-04, R4-05). |

## Salidas literales (recortadas)

```text
$ yarn typecheck            # checkout limpio, sin clientes generados  → evidencia/r4-typecheck-sin-clientes-generados.txt
src/app/rutas/operacion/entregas/dominio/cu22-cu28-mesa-de-entrega.ts … (5 errores, 181 en total)
EXIT 2
$ ./gradlew -q generarClienteAngular   → EXIT 0 · 15 clientes
$ yarn typecheck            → evidencia/r4-typecheck.txt
EXIT 0
$ yarn lint                 → evidencia/r4-lint.txt
TODO OK
EXIT 0
$ npx ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts' --include='…/operacion.routes.spec.ts' --watch=false
 Test Files  5 passed (5)
      Tests  29 passed (29)
EXIT 0
$ yarn test:front           # antes de `packages/simulado` build → r4-test-front-sin-simulado-generado.txt
Error: ENOENT: no such file or directory, open '…/packages/simulado/generado/erp.json'
 Test Files  1 failed | 202 passed (203)   Tests  10 failed | 1441 passed (1451)   EXIT 1
$ yarn test:front           # después → r4-test-front.txt
 Test Files  203 passed (203)
      Tests  1451 passed (1451)
EXIT 0
$ yarn test:a11y            → r4-test-a11y.txt
 Test Files  48 passed (48)
      Tests  102 passed (102)
EXIT 0
$ npx playwright test mesa-de-entrega --retries=0     → r4-e2e-doble.txt
  ✓  1 correcto · fondear → autorizar → emitir …
  ✓  2 límite · sin respuesta el botón queda bloqueado … MISMA clave
  ✓  3 inválido · 422 del contrato va al campo y 403 …
  3 passed (46.8s)  EXIT 0
$ npx playwright test revision-r4 --retries=0          → r4-reproduccion.txt   [CONTRA DOBLE]
montos visibles (Bs): 0
dialogos al enviar: 0 · POST enviados con un solo clic: 1 {"desenlace":"AUTORIZADA"}
  ✓  1 UX-P-01 · retiro por enlace directo: sin importes, sin confirmación, sin step-up
dialogo de autorizar · texto: Autorizar esta entregaLa entrega queda AUTORIZADA a tu nombre y lista para que Tesorería emita la orden de desembolso. Quien autoriza no emite el pago. No se puede deshacer desde acá.Volver sin enviarAutorizar la entrega
dialogo menciona monto/beneficiario/entrega: false
aviso de segregación tras flujo interno: visible; botón deshabilitado = true
aviso de segregación por enlace directo: 0
ordenes emitidas por quien autorizó: 1
  ✓  2 mesa · autorizar a ciegas y emitir por enlace directo tras autorizar (separación solo en memoria)
  2 passed (28.1s)  EXIT 0
```

## Hallazgos

### R4-01 · Alta · Separación de funciones (autoriza ≠ emite) solo en la UI y solo en memoria
- Dónde: `apps/backoffice/src/app/rutas/operacion/entregas/paso-orden.ts:19-21,58,83,117` (`autorizoEstaSesion` compara contra un `signal` de `mesa-de-entrega.ts:67`); backend `servicios/entregas/src/main/java/bo/aportaya/entregas/aplicacion/CU28EmitirDesembolso.java:85-110` solo exige estado `AUTORIZADA`, no compara emisor con autorizador (lectura de código, peldaño DISCOVERED).
- Reproducción (doble): misma sesión (`sujeto = e2e-operador`, permisos EJECUTAR+AUTORIZAR) autoriza → aviso y botón deshabilitado; sale a `/tablero`, vuelve por `/operacion/entregas?paso=emitir&entrega=…` → **aviso 0, orden emitida 1**. Salida arriba; captura `evidencia/capturas/r4-mesa-autoriza-y-emite-misma-persona-1440-light.png`.
- Por qué: regla 95.6.1 / 96.5.1 (la UI no es barrera), 91 (debido control en desembolsos), R-SEG-04. El contrato ya declara `AP-CU22-04 SEGREGACION_INCUMPLIDA`. El ejecutor lo declaró (R1) pero la UI lo presenta como control y el e2e «correcto» corre las tres operaciones con una sola persona.
- Corrección: `entregas` debe rechazar con `AP-CU22-04` cuando `emisor == autorizada_por` (y fondeador == autorizador si aplica); test de API negativo. El front no se integra hasta eso; mientras, el texto `orden.segregacion` no debe sugerir que la pantalla lo impide.

### R4-02 · Media (era Alta en `4fb3359c`) · UX-P-01: corregido en `a7cf91f9`, con residuos
- **Estado en `a7cf91f9`**: ver la Adenda. Lo que sigue describe `4fb3359c`.
- Dónde: `apps/backoffice/src/app/rutas/operacion/retiros/pantalla-de-aprobacion-de-retiro.ts:119` (importes desde `router.currentNavigation()?.extras.state` → `null` en enlace directo), `:150-169` (`enviar()` hace el POST sin paso de confirmación ni step-up). Archivos fuera del diff.
- Reproducción (doble): `/operacion/retiros/<uuid>` sin state → 0 importes, 0 diálogos, 1 POST con un clic. Captura `evidencia/capturas/r4-retiro-autorizado-sin-confirmar-1440-light.png` («Registrando…» sin haber visto monto ni confirmado).
- Además `entregas/dominio/envio-de-mesa.ts:30` afirma «el mismo [ciclo] de la aprobación de retiros: revisar → confirmar», falso: retiros no tiene confirmación.
- Corrección: reusar `EnvioDeMesa` + `ap-dialogo-de-confirmacion` en retiros; mostrar los importes desde el backend por id (pedir lectura de la orden si el contrato no la tiene: DECISION_REQUIRED); step-up si el contrato lo exige. UX-P-03..10/06: el ejecutor debe declarar por ítem aplicado / no aplicado.

### R4-03 · Alta · Se autoriza y se emite «a ciegas»: sin monto, beneficiario ni cuenta
- Dónde: `paso-autorizacion.ts:171-196` (solo un campo UUID), `textos.ts:58-59` (diálogo genérico), `paso-orden.ts:36-43` (resultado sin monto ni destino). Capturas `capturas/07-autorizar-confirmacion-1440-light.png`, `capturas-doble/d4-orden-emitida-1440-dark.png`.
- Reproducción: texto literal del diálogo arriba — no menciona monto, beneficiario ni siquiera el id.
- Por qué: la autorización es «la firma de que alguien revisó que corresponde pagarle» (`textos.ts:53`) y la pantalla no le muestra nada que revisar (fintech-ux, 91.3). Causa raíz: el contrato no publica `GET /entregas/{id}` (R3 del ejecutor).
- Corrección: DECISION_REQUIRED con el dueño de `entregas`: lectura por id (bruto, neto, deducciones, beneficiario enmascarado, cuenta, fondeo, autorizada_por). El front pinta eso en el paso y en el diálogo. Sin esa lectura, el paso de autorizar no debería salir a producción.

### R4-04 · Alta · Peldaño sobre-afirmado y e2e real no reproducible
- «mesa de entrega (front) `VERIFIED` contra identidad + entregas + aportes reales» (`REPORTE.md` línea 6): A solo pasó los pasos 1–9 en `h1-real-e2e-corrida1.txt` (corrida **fallida**, test con otro nombre), B nunca verde completo, C sí. Después de esas corridas se cambió código (selector a 390, estado en palabras, mapeo 409, partición del archivo) → por regla 30.4 el área real vuelve a `WRITTEN`/`TESTED` (doble). Peldaño honesto: **TESTED contra doble + corridas reales parciales**.
- «A-01 `VERIFIED` contra doble»: contra doble el techo es `TESTED` (30.5, 65.4.1). A-01 no tiene cambios de código en el diff: son capturas de componentes existentes.
- `H1.S2` en COMPLETADO («PASS por paso») mientras `H1.S2.M1` y `H1.S2.M2` están A MEDIAS: contradicción (20.6.4).
- No reproducible: `apps/backoffice/proxy.real-local.json` (en `dev`) solo enruta `/api/v1` → identidad :8081; el «proxy por prefijo» usado no está en el repo; `OP_*` (TOTP) y `MESA_*` vienen de SQL manual y secretos del scratchpad de otra sesión; el PLAN no los documenta.
- Corrección: bajar el peldaño en el REPORTE; commitear el proxy multi-servicio y un script de sembrado sintético idempotente (sin secretos) para los operadores y el turno; volver a correr A+B+C verdes en una corrida.

### R4-05 · Alta · Consola y red: los 4xx se tapan y la red no se afirma
- Dónde: `e2e/mesa-de-entrega.e2e.ts:38` (`!/status of 4\d\d/`), `e2e-real/mesa-de-entrega.real.ts:200-201,133,154` y `recorrido-del-ciclo.real.ts:51` (`!e.includes('status of 4')`); `vigilar()` (`e2e-real/apoyo.ts:71-80`) junta `malas` pero solo las imprime.
- Evidencia del ejecutor: `h2-recorrido-real*.txt` muestra en **cada** login `401` y `422` en consola; `h1-real-e2e-C.txt`: `401 POST /api/v1/sesion/refrescar`, `422 POST /api/v1/sesiones`. El REPORTE dice «sin respuestas ≥ 400 propias ni errores de consola nuevos»: no hay explicación de esos 4xx.
- Regla 80.3.9: 4xx/5xx inesperadas hacen fallar el test. Corrección: lista blanca explícita de los 4xx esperados por paso (p. ej. el 422 provocado) y `expect(malas).toEqual(esperadas)`; explicar o corregir el 401/422 del login.

### R4-06 · Media · «Pendiente de cubrir» como total bajo líneas que no suman a él
- Dónde: `paso-fondeo.ts:47` (`[total]="r.pendiente.monto"`) con `lineas` `:100-110`. Capturas `capturas-doble/d1-fondeo-nuevo-390-light.png` (3.000 / 2.500 / 500 / 0 → total 0,00) y `d6-…-390-dark.png`.
- El patrón visual de `ap-desglose-de-cobro` (raya + total en negrita) se lee como suma. Corrección: pozo como cabecera, componentes y pendiente como líneas, o un total que sí cuadre (pozo = confirmado + mutual + empresa + pendiente) sin calcular en el cliente.

### R4-07 · Media · Con pendiente, la pantalla invita a autorizar lo que dice que no se autoriza
- Dónde: `paso-fondeo.ts:49` (botón primario «Seguir con la autorización» siempre), `textos.ts:43` («No se autoriza hasta resolverlo»). Captura `capturas-doble/d6-fondeo-con-pendiente-390-dark.png`.
- Corrección: con `CON_PENDIENTE`, acción secundaria hacia donde se resuelve el faltante; no ofrecer el paso 2 como siguiente.

### R4-08 · Media · Tipografía literal en vez de tokens
- Dónde: `entregas/paso.css:1` («sin literales») y `:4` `font-size: 1.125rem`, `:6,:11` `.875rem`, `:14` `.92em`; `paso-orden.ts:67` `font-weight: 600`. Existen tokens `--t-*` en `@aportaya/tokens`. Regla 95.1.5. El lint no lo detecta (`scripts/verificar_frontend.py:102` solo px/hex). Patrón preexistente (65 `font-size: …rem` en `rutas/`), no excusa.

### R4-09 · Media · Identificadores truncados y diálogos que no los repiten
- Capturas `capturas-doble/d3-orden-formulario-768-light.png`, `d7-…-390-light.png`, `capturas/09-orden-cuenta-invalida-768-dark.png`: el UUID se corta en el campo; los diálogos (`textos.ts:38,59,82`) no repiten entrega/cuenta/proveedor. Se confirma un desembolso sin ver completa la cuenta destino. Corrección: eco de los identificadores (y, con R4-03, de los datos) en el diálogo; campo que no recorte (fuente mono + ancho completo).

### R4-10 · Media · La prueba visual real es anterior a los arreglos
- `capturas/*` (real) se tomaron antes de los arreglos y con la cabecera fija y el velo a media página (`02-…-390-dark`, `03-…-390-light`, `09-…-768-dark`, `11-orden-ya-viva-390-dark` con «3 · Emitir» fuera de la tarjeta). Las posteriores al arreglo son solo contra doble. Para el área real: `VERIFIED_FUNCTIONAL_ONLY` como máximo. Rehacer al re-correr R4-04.

### R4-11 · Media · Gates que dependen de artefactos generados no declarados
- `h4-typecheck.txt` contiene solo `TYPECHECK_EXIT=0` (sin salida). En checkout limpio: typecheck EXIT 2 (181 errores, faltan `clientes/angular/*`) y test:front 10 fallos ENOENT (`packages/simulado/generado`). El REPORTE no dice que hay que correr `./gradlew generarClienteAngular`, `packages/tokens build` y `packages/simulado build`. Clase ENVIRONMENT; corrección: declarar los prerequisitos y pegar la salida real del comando.

### R4-12 · Media · Sin step-up en fondear / autorizar / emitir
- El backend no lo exige (`entregas.yaml` no declara step-up; REPORTE «Decisiones»), y la UI no lo pide. Existe el patrón (`rutas/sistemas/dominio/paso-de-seguridad.ts`). Para una firma que libera plata, DECISION_REQUIRED con seguridad/negocio; si se exige, va en el servidor primero.

### R4-13 · Baja · El e2e real consagra un mensaje equivocado
- `e2e-real/mesa-de-entrega.real.ts:163` afirma «Aportes no respondió… probá de nuevo» para el caso «periodo sin obligaciones», donde reintentar no sirve (B1 del ejecutor). El test vuelve verde un defecto conocido; debería quedar marcado como tal o esperar el código correcto.

### R4-14 · Baja · A-01 y doble con datos viejos
- `capturas-a01/invitacion-qr.movil.light.png`, `invitacion-errores.movil.dark.png`: la leyenda «Activá tu aplicación de autenticación» pisa el borde del bloque (declarado). La invitación del doble «vence el 29 nov 2026» y se muestra activa en capturas de diciembre.

### R4-15 · Baja · Preexistentes vistos en capturas (fuera de alcance, se anotan)
- `packages/ui/src/casilla/casilla.ts:18`: la casilla marcada se dibuja como «−» (parece indeterminada) — `capturas/09`, `d3`.
- Custodia: «Cobertura 1.000000» sin formato (`capturas-ciclo/h2-5-custodia-1440-dark.png`).
- `e2e-real/recorrido-del-ciclo.real.ts:35` usa selector por etiqueta de componente `ap-esqueleto` (80.3.2); `e2e-real/apoyo.ts:38` espera por tiempo en bucle (ventana TOTP, justificable).

## Capturas miradas (20)

| Captura | Fuente | Qué se vio |
|---|---|---|
| `capturas/02-fondeo-errores-por-campo-390-dark` | real | errores por campo OK; selector desbordado; cabecera fija a media página; ayuda de fecha incoherente (pre-arreglo) |
| `capturas/03-fondeo-confirmacion-390-light` | real | diálogo genérico; velo parcial (captura fullPage) |
| `capturas/07-autorizar-confirmacion-1440-light` | real | diálogo sin datos de lo que se autoriza (R4-03) |
| `capturas/09-orden-cuenta-invalida-768-dark` | real | error al campo OK; UUID truncado; casilla «−» |
| `capturas/11-orden-ya-viva-390-dark` | real | 409 traducido; «3 · Emitir» fuera de la tarjeta |
| `capturas-doble/d1-fondeo-nuevo-390-light` | doble | total engañoso (R4-06); selector en 2 filas |
| `capturas-doble/d2-autorizada-390-dark` | doble | «Autorizada por» = UUID crudo |
| `capturas-doble/d3-orden-formulario-768-light` | doble | UUID truncados (R4-09) |
| `capturas-doble/d4-orden-emitida-1440-dark` | doble | sin monto ni destino (R4-03) |
| `capturas-doble/d5-fondeo-enviando-768-dark` | doble | botón bloqueado + spinner OK |
| `capturas-doble/d6-fondeo-con-pendiente-390-dark` | doble | invita a autorizar (R4-07) |
| `capturas-doble/d7-fondeo-error-en-campo-390-light` | doble | 422 al campo, `aria-invalid` OK |
| `capturas-doble/d8-autorizar-sin-acceso-1440-light` | doble | 403 en castellano OK |
| `capturas-ciclo/h2-1-kyc-verificaciones-390-dark` | real | vacío orienta; título truncado en barra |
| `capturas-ciclo/h2-4-grupos-390-light` | real | tabla→tarjetas OK |
| `capturas-ciclo/h2-5-custodia-1440-dark` | real | «1.000000» sin formato |
| `capturas-ciclo/h2-7-tablero-financiero-390-dark` | real | todo «sin datos» (mayor sin asientos) |
| `capturas-a01/invitacion-qr.movil.light` | doble | leyenda pisa borde |
| `capturas-a01/invitacion-errores.movil.dark` | doble | errores por campo OK; foco visible |
| `evidencia/capturas/r4-retiro-autorizado-sin-confirmar-1440-light` (propia) | doble | UX-P-01 sin corregir |

Contraste y foco: el foco visible se ve en `invitacion-errores` (anillo verde); en la mesa no hay captura con foco de teclado
(la prueba e2e afirma foco dentro del modal y restaurado). Sin literales de color/espaciado en el diff (lint OK); sí de tipografía (R4-08).

## No cubierto por esta revisión
- Backend real: no se levantó (ver 2g). Nada de lo reproducido acá es integración real.
- Lector de pantalla y navegación completa por teclado de la mesa (solo se leyó el e2e que lo afirma).
- Capturas no miradas: 46 de `capturas/`, 36 de `capturas-doble/`, 35 de `capturas-ciclo/`, 16 de `capturas-a01/`.
- Asientos del mayor / regla 91.6: la mesa no genera asientos (declarado por el ejecutor); no verificable acá.

## Adenda — cabeza `a7cf91f9` (UX-P-01)

Pedido de la orquestadora: revisar hasta `a7cf91f9` (commit `fix(backoffice): UX-P-01 …`), reproducir el enlace directo sin
state y evaluar la decisión de no agregar step-up en el cliente. Delta `4fb3359c..a7cf91f9`: solo `apps/backoffice/**/retiros/**`,
`e2e/retiro-aprobacion.e2e.ts` y docs de ejec4 (alcance PASS). La mesa de entregas no cambió: R4-01, R4-03..R4-11 siguen igual.

### Gates en `a7cf91f9` (reproducidos)

```text
$ npx ng test --include='src/app/rutas/operacion/retiros/**/*.spec.ts' --watch=false   → evidencia/r4b-unit-retiros.txt
 Test Files  4 passed (4)
      Tests  27 passed (27)
EXIT 0
$ yarn typecheck → EXIT 0 · yarn lint → TODO OK EXIT 0                                     → r4b-typecheck.txt, r4b-lint.txt
$ yarn test:front
 Test Files  204 passed (204)
      Tests  1454 passed (1454)
EXIT 0                                                                                       → r4b-test-front.txt
$ yarn test:a11y
 Test Files  48 passed (48)
      Tests  102 passed (102)
EXIT 0                                                                                       → r4b-test-a11y.txt
$ npx playwright test retiro-aprobacion revision-r4b --retries=0   [CONTRA DOBLE]
  ✓ retiro-aprobacion › correcto: por enlace directo se ve lo que se decide y se confirma con el neto antes de registrar
  ✓ retiro-aprobacion › inválido: una orden que ya no está en revisión no se puede decidir
$ npx playwright test revision-r4b --retries=0   [CONTRA DOBLE, prueba propia: evidencia/revision-r4b.e2e.ts.txt]  → r4b-e2e.txt
pagina 3 · GETs: 4
  ✓ límite · la orden en la página 3 se encuentra por enlace directo
pagina 11 · texto del resumen: Esta orden no está esperando una segunda firma: ya se resolvió, no existe o no la necesita. No hay nada que decidir.…
pagina 11 · GETs: 11 · mensaje: «no está esperando una segunda firma» (falso: sí está, en la página 11)
  ✓ límite · la orden en la página 11 (más de 1000 en revisión) se informa como «no está esperando»
503 · dialogos: 0 · POST: 0 · crudo visible: 0
  ✓ inválido · la bandeja responde 503: error accionable y no se envía nada
  3 passed (41.6s)  EXIT 0
```

(Mi primera versión del doble contaba páginas por número de GET y daba un falso «hallada»; se corrigió para leer el cursor
`despuesDeId`. Lo de arriba es la corrida corregida.)

### Veredicto UX-P-01 en `a7cf91f9`: **PASS contra doble**, con residuos
- Importes del servidor por id, no del state: PASS (`retiros/dominio/cu11-retiros-en-revision.ts:43-56`, enlace directo reproducido).
- Confirmación con el neto antes del POST: PASS (`pantalla-de-aprobacion-de-retiro.ts:88,147-150`; captura `capturas-ux-p-01/r2-confirmacion-390-dark.png`: «Se autoriza el pago neto de Bs 1.496,50…»).
- Cuatro estados: cargando / hallada / no está / error con «Volver a buscar la orden»: PASS (`evidencia/capturas/r4b-retiro-bandeja-503-1440-light.png`; el 503 no muestra el crudo ni abre el diálogo).
- Botón bloqueado mientras se envía: PASS (sin cambios).
- No cubierto: backend real (ningún retiro real se aprobó por esta vía); la cuenta de destino y su titular siguen sin verse (la bandeja no los publica; la tarjeta lo dice).

### Hallazgos nuevos o reclasificados en `a7cf91f9`

**R4-02 (residuo) · Media · Más de 1000 órdenes en revisión ⇒ afirma «no existe»**
- Dónde: `retiros/dominio/cu11-retiros-en-revision.ts:36,47-54` (`PAGINAS_MAXIMAS_DE_BUSQUEDA = 10`, devuelve `null` al agotar) + `textos.ts:39` («ya se resolvió, no existe o no la necesita»).
- Reproducción: doble con la orden en la página 11 → 10 GET de búsqueda, mensaje «no está esperando una segunda firma». Captura `evidencia/capturas/r4b-retiro-pagina-11-no-esta-1440-light.png`.
- Por qué: es una afirmación falsa sobre el estado de una orden con dinero. Corrección: distinguir «no la encontré en las primeras 1000» (estado propio, accionable) de «no está en revisión»; de fondo, `GET /billetera/retiros/{id}` en `nucleo-financiero` (DECISION_REQUIRED, ya lo pide UX-P-01 parte).
- Además el e2e del ejecutor cubre correcto e inválido pero **no el nivel límite** (regla 65.2.3): paginación, tope y error de la bandeja no tienen prueba en `e2e/retiro-aprobacion.e2e.ts`.

**R4-12 (reevaluado) · Media · Step-up: la decisión del ejecutor es correcta; el hueco es del contrato**
- Hecho verificado: `nucleo-financiero.yaml:1242-1253` `EntradaAprobacionRetiro` tiene `additionalProperties: false` y no declara `evidenciaMfa`; `entregas.yaml` no declara step-up en `autorizarEntrega` ni `emitirOrdenDesembolso`.
- El mecanismo existe: `identidad.yaml:501-545` (desafío y evidencia JWT de step-up) y `EntradaRetiro.evidenciaMfa` (`nucleo-financiero.yaml:1193-1199`) ya lo usa para **pedir** el retiro.
- Evaluación: pedir un segundo factor en el cliente sin que el servidor lo verifique sería una barrera que no protege nada (95.6.1) y además rompería el contrato cerrado (mandar `evidenciaMfa` daría 400/422). **Decisión correcta.** Lo que falta es del dueño de `nucleo-financiero` y `entregas`: agregar `evidenciaMfa` a la aprobación del retiro, a `autorizarEntrega` y a `emitirOrdenDesembolso`, y validarlo en el caso de uso (DECISION_REQUIRED con seguridad/negocio). El resumen muestra «Sin segundo factor» del solicitante: con aprobación sin step-up, ninguna de las dos firmas tiene segundo factor en ese caso.

**R4-16 · Baja · Detalles del resumen de retiro**
- La búsqueda hace un GET de más por carga (página 3 → 4 GET; página 11 → 11 GET con 10 de búsqueda). Sin efecto sobre el dinero; cuesta una consulta por apertura.
- `resumen-de-retiro.ts:28` muestra «Pedido por» y «Billetera de origen» como UUID, mientras el comentario de `cu11-retiros-en-revision.ts:14-15` dice que la pantalla no los muestra. O se corrige el comentario o se justifica mostrarlos (respuesta mínima, 90.1.8).
- Con `puedeDecidir=false` (la orden la pidió quien mira), el detalle sigue ofreciendo «Registrar mi decisión»; el servidor la rechaza (AP-CU11-10, mapeado): no es hueco de seguridad, es un botón muerto.

### Capturas miradas en la adenda (3, total 23)
`capturas-ux-p-01/r2-confirmacion-390-dark.png` (neto en el diálogo, OK) · `capturas-ux-p-01/r1-detalle-del-servidor-1440-light.png` (resumen del servidor, UUID de persona visibles) · `evidencia/capturas/r4b-retiro-bandeja-503-1440-light.png` (error accionable).

## Segunda vuelta — `d3bf31bf`

Pedido de la orquestadora: revisar `a7cf91f9..d3bf31bf` (commit `fix(backoffice): correcciones de REV-4 …`) contra cada
R4-NN, reproducir los gates, los e2e contra doble y, si se puede, el e2e real D. Delta: `apps/backoffice/**` (mesa, retiros,
`e2e/apoyo/red.ts`, e2e real) y `docs/trabajo/2026-12-01-ejec4-portal-ciclo/**` (incluye `ensayo/`). Alcance: PASS.

### Reproducción

```text
# Front, sobre d3bf31bf                                  → evidencia/r4c-*.txt
yarn typecheck   EXIT 0
yarn lint        TODO OK · EXIT 0
yarn test:front  Test Files 204 passed (204) · Tests 1454 passed (1454) · EXIT 0
yarn test:a11y   Test Files 48 passed (48) · Tests 102 passed (102) · EXIT 0
npx playwright test mesa-de-entrega retiro-aprobacion --retries=0   [CONTRA DOBLE]
  ✓ mesa correcto · ✓ mesa límite · ✓ mesa inválido · ✓ retiro correcto (Escape → 0 POST, confirmar → 1 POST) · ✓ retiro inválido
  5 passed (55.2s) · EXIT 0
npx playwright test revision-r4b --retries=0   [CONTRA DOBLE, prueba propia]          → r4c-r4b-residuo.txt
pagina 11 · GETs: 11 · mensaje: «no está esperando una segunda firma» (falso: sí está, en la página 11)
  3 passed · EXIT 0

# Backend REAL en este contenedor, siguiendo ensayo/README.md           → r4c-ensayo-db.txt, preparar-2.txt, r4c-real-D-*.txt
docker compose -f despliegue/compose/base.yml up -d --wait postgres kafka   (imágenes por mirror.gcr.io, como dice el README)
aplicar EXIT 0 · generar_semillas EXIT 0 · sembrar EXIT 0 · sembrar_dev EXIT 0
./gradlew :servicios:{identidad,aportes,cumplimiento,organizador,grupos,nucleo-financiero,auditoria,entregas}:bootJar   EXIT 0
operadores.py → UPDATE 1 ×4 · cuenta_servicio.py → INSERT 0 1
lanzar.py ×8 → readiness 8/8 UP
preparar_turno.py (1ª) → fondeo periodo 2: 401 · periodo 3: 401 · verificar cuenta: 401        ← ver R4-04
  causa: ValidadorDeRevocacion (plataforma/comun-web/…/ValidadorDeRevocacion.java:32,56) rechaza «la lista de sesiones
  cerradas todavía no está disponible»: el kafka de base.yml no publica 9092 en el host y el README no da el comando.
  destrabe de la revisora: kafka KRaft con -p 127.0.0.1:9092:9092 + tema aportaya.identidad.revocacion; servicios relanzados.
preparar_turno.py (1ª) → fondeo periodo 2: 201 FONDEADO esNuevo=True · periodo 3: 201 CON_PENDIENTE esNuevo=True · cuenta: 200
preparar_turno.py (2ª) → fondeo periodo 2: 200 FONDEADO esNuevo=False · periodo 3: 200 CON_PENDIENTE esNuevo=False · cuenta: 200
playwright -c playwright.real.config.ts mesa-de-entrega -g "D ·"   (1ª)
  ✘ D · … Error: expect(locator).toBeVisible() failed
    > 222 | await expect(p.getByText('La cuenta de destino no existe, …')).toBeVisible()
    pantalla: «La entrega todavía no está autorizada: primero la autoriza otra persona.»   ← ver R4-04
  destrabe de la revisora: autorizar MESA_ENTREGA por API como USR000009 (Riesgos) → 200 AUTORIZADA
playwright … -g "D ·"   (2ª)  ✓ 1 passed (43.9s) · EXIT 0
playwright … -g "D ·"   (3ª)  ✓ 1 passed (58.5s) · EXIT 0
```

Stack bajado al terminar (servicios, `ng serve`, contenedores). Secretos de ensayo solo en el scratchpad de esta sesión.

### Estado de cada hallazgo

| ID | Sev. | Veredicto 2ª vuelta | Evidencia |
|---|---|---|---|
| R4-01 | Alta (backend) | **front PASS**: la UI ya no finge la separación. `textos.ts` `limitesDelServidor` («el servidor no impide que quien autorizó emita la orden… la separación de funciones la tiene que imponer el servidor») en los pasos 2 y 3 (`paso-autorizacion.ts`, `paso-orden.ts`). El bloqueo en memoria quedó como aviso de comodidad, declarado. Hueco de servidor abierto (EJEC-10). | captura `D09-…-1440-dark`, `D08-…-390-light` |
| R4-02 | Media | **FAIL (residuo)**. Escape → 0 POST y confirmar → 1 POST: PASS (e2e). Pero `cu11-retiros-en-revision.ts` no cambió: más allá de 10 páginas sigue diciendo «no existe»; reproducido de nuevo. El nivel límite (paginación, tope, error de la bandeja) sigue sin prueba en `e2e/retiro-aprobacion.e2e.ts` (regla 65.2.3). El REPORTE solo dice «recorre hasta 10 páginas», sin mencionar el mensaje falso. | `r4c-r4b-residuo.txt` |
| R4-03 | Alta (backend) | **front PASS**: lo declara (`limitesDelServidor`) y muestra el pozo del servidor solo si el fondeo es de esta sesión y de la misma entrega (`paso-autorizacion.ts`); por enlace directo se firma sin datos, declarado. | `capturas-doble/d2-autorizada-768-dark` |
| R4-04 | Media (era Alta) | **PARCIAL**. Peldaños bajados por área: PASS (el camino feliz quedó en `TESTED` + reales parciales). Sin secretos ni PII en `ensayo/`: PASS (las llaves `llave-local-mfa-…` y `pimienta-local-…` ya están en `dev`: `scripts/clave_dev.py`, `scripts/generar_compose.py`; teléfonos sintéticos; claves y TOTP en `$ENSAYO_DIR`). **Reproducible desde el repo en contenedor limpio: FAIL**, dos pasos faltan: (a) Kafka en `127.0.0.1:9092` con el tema de revocaciones es un comentario, no un comando, y `base.yml` no publica el puerto → todo da 401; (b) D exige `MESA_ENTREGA` AUTORIZADA (comentario en `mesa-de-entrega.real.ts:163`, «por A») y ningún script la deja así → D falla en D08. Con esos dos pasos agregados por la revisora: **D verde 2 de 2 contra el real**. Además `operadores.py` reescribe `identidad.factor_mfa` por SQL directo (97.1.5): aceptable en base descartable, mejor como seeder de dev. | `r4c-real-D-1.txt` (rojo), `-2`, `-3` (verdes) |
| R4-05 | — | **PASS (cerrado)**. `e2e/apoyo/red.ts`: cada ≥ 400 declarado con motivo, cada declarado debe ocurrir, la consola solo admite avisos de respuestas declaradas. 401 `/sesion/refrescar`: `nucleo/refresco-de-sesion.ts:37` (restaurar con cookie al arrancar) — bien explicado. 422 `/sesiones`: `identidad.yaml:168` AP-CU04-03 FACTOR_REQUERIDO del primer paso — bien explicado. Debilidad menor en R4-20. D verde con `afirmarRed` prueba que los dos ocurren de verdad. | `red.ts`, `r4c-real-D-2.txt` |
| R4-06 | — | **PASS**: total = pozo del servidor, las cuatro partes suman al pozo, nota que lo explica. | `D05-…-1440-dark` (2.500 + 500 + 0 + 0 = 3.000), `r4c-real-D06-…-768-light` (0 + 0 + 0 + 500 = 500) |
| R4-07 | — | **PASS** en lo pedido: con pendiente no se ofrece autorizar (afirmado en D, real). Ver R4-17 por el botón que lo reemplaza. | `r4c-real-D06-…-768-light` |
| R4-08 | — | **PASS**: sin literales de tipografía en `entregas/` y `retiros/` (`grep font-size\|font-weight\|rem` → solo el breakpoint `64rem`); tokens `--t-titulo-3`, `--t-cuerpo-chico`, `--t-cuerpo-fuerte` existen en `tokens.css`. | grep en la sesión |
| R4-09 | — | **PASS**: los diálogos repiten completos los ids (fondeo: 5 ids; autorizar: entrega; orden: entrega, proveedor, cuenta). El campo sigue recortando a 390, pero el diálogo lo resuelve. | `D03-…-1440-light`, `D09-…-1440-dark` |
| R4-10 | — | **reemplazado por R4-19**: capturas rehechas sobre el código final (las viejas se borraron; quedan en git). Una serie no muestra lo que dice. | ver R4-19 |
| R4-11 | — | **PASS**: `evidencia/h4-prerequisitos.txt` declara tokens, simulado y clientes. | — |
| R4-12 | Media (backend) | sin cambios: no simular el step-up en el cliente es correcto (adenda); falta en los contratos. | — |
| R4-13 | — | **PASS**: el e2e real fija `AP-CU22-06` como DEFECTO CONOCIDO B1, explícito. | `mesa-de-entrega.real.ts` |
| R4-14 | Baja | sin cambios (A-01 fuera del delta). | — |
| R4-15 | Baja | sin cambios (preexistentes; la casilla «−» se ve en `D08`). | — |
| R4-16 | Baja | sin cambios: el GET de más se reproduce (página 3 → 4 GET); comentario de `cu11-retiros-en-revision.ts:14-15` sigue contradiciendo `resumen-de-retiro.ts`. | `r4c-r4b-residuo.txt` |

### Hallazgos nuevos

**R4-17 · Media · «Consultar de nuevo el fondeo» es una escritura sin confirmación**
- Dónde: `entregas/paso-fondeo.ts` (con `CON_PENDIENTE`, botón secundario `(pulsado)="fondear()"` → `POST /entregas/pozo-completo`, sin pasar por el diálogo). Backend: `RegistroDelFondeo.java:92-103`: con fondeo previo no FONDEADO, `fondeos.completar(...)` **reescribe las cifras**, y si quedó completo `destrabar(...)` la entrega y publica `entregas.pozo_fondeado`.
- Por qué: el texto dice «consultar» y la acción cambia el estado de una entrega con dinero (destraba la autorización). Regla 95/fintech-ux: toda escritura de dinero pasa por confirmación que diga qué va a pasar.
- Corrección: llamarla por lo que es («Volver a fondear con lo confirmado ahora») y pasarla por `envio.pedirConfirmacion()`; o, mejor, que el contrato publique una lectura del fondeo.

**R4-18 · Media · Errores locales viejos debajo de campos ya corregidos**
- Dónde: `entregas/paso-fondeo.ts:127,140` (y `paso-orden.ts:107,128`): `erroresLocales` solo se escribe en `revisar()`; `escribir()` limpia el error del servidor pero no el local.
- Reproducción (real): tras «Revisar» con el formulario vacío y llenar UUID válidos, cada campo sigue en rojo con «Ese identificador no tiene el formato 8-4-4-4-12.». Captura `evidencia/capturas/r4c-real-D03-fondeo-confirmacion-con-ids-390-light.png` (y la del ejecutor `D03-…-390-dark/light`).
- Regla 95.3.1: el error asociado al campo tiene que describir lo escrito. Corrección: limpiar `erroresLocales[id]` en `escribir()` (como ya se hace con el del servidor).

**R4-19 · Media · TEST_BUG: la captura D03 a 390/768 no muestra la confirmación**
- Dónde: `e2e-real/mesa-de-entrega.real.ts`, test D: `const r1 = fondear(...)` **sin `await`** y enseguida `capturar(p, 'D03-…')`. Las capturas en 390 se toman mientras el helper todavía llena el formulario (radio sin marcar, fecha vacía, beneficiario vacío en mi corrida); recién la de 1440 muestra el diálogo.
- Reproducido en mi corrida real (2ª), igual que en la del ejecutor: `r4c-real-D03-…-390-light.png` vs `D03-…-1440-light` del ejecutor. El REPORTE las da por «capturas reales miradas».
- Corrección: `await` del llenado y de `expect(dialog)` antes de capturar (devolver la promesa de respuesta aparte). Volver a mirar las seis.

**R4-20 · Baja · La lista blanca de red es gruesa**
- `red.ts` compara estado + método + ruta, no el `codigo`: en `INGRESO_REAL`, un 422 AP-CU04-01 (clave mal) también «coincide»; y una entrada cubre cualquier cantidad de repeticiones (`rechazo(422, ORDEN, 'entrega bloqueada y cuenta inexistente')` admite N 422). Corrección: agregar `codigo` opcional y `veces`.

### Capturas miradas en la segunda vuelta (13, total 36)
Del ejecutor: `D03-…-390-light`, `D03-…-390-dark`, `D03-…-1440-light`, `D05-…-1440-dark`, `D06-…-390-dark`, `D08-…-390-light`, `D09-…-1440-dark`, `D10-…-768-light`, `capturas-doble/d2-autorizada-768-dark`.
Propias (real, `evidencia/capturas/`): `r4c-real-D03-…-390-light`, `r4c-real-D03-…-768-dark` (no abierta en detalle), `r4c-real-D06-…-768-light`; doble: `r4b-retiro-pagina-11-…` (adenda).

### No cubierto en la segunda vuelta
- Tramos reales A y B (siguen A MEDIAS por declaración del ejecutor), C (necesita una orden viva) y `recorrido-del-ciclo` real: no se corrieron.
- Desembolso hasta ENTREGADA y asientos del mayor: fuera del alcance del contrato vigente.
- Lector de pantalla.

### Camino a PASS del front
R4-17 y R4-18 (producto), R4-19 (test + capturas), residuo R4-02 (mensaje y prueba límite) y los dos pasos que faltan en `ensayo/README.md` (Kafka publicado + autorizar `MESA_ENTREGA`). R4-01, R4-03 y R4-12 quedan del backend.

### Adenda de la segunda vuelta — `dc5521bc`

Delta `d3bf31bf..dc5521bc`: solo `retiros/` (dominio, pantalla, textos, spec) y `e2e/retiro-aprobacion.e2e.ts`. **R4-17, R4-18 y
R4-19 no se tocaron** (siguen abiertos).

```text
npx ng test --include='src/app/rutas/operacion/retiros/**/*.spec.ts'   Test Files 4 passed · Tests 29 passed · EXIT 0   → r4d-unit-retiros.txt
yarn typecheck EXIT 0 · yarn lint TODO OK EXIT 0 · yarn test:front 204 / 1456 EXIT 0 · yarn test:a11y 48 / 102 EXIT 0  → r4d-*.txt
npx playwright test revision-r4b retiro-aprobacion --retries=0   [CONTRA DOBLE]                             → r4d-e2e.txt
  ✓ retiro correcto · ✓ retiro inválido · ✓ límite: la orden en la última página se encuentra siguiendo el cursor
  ✓ límite: una bandeja que no termina dentro del tope (10 páginas) no se da por inexistente: «no se pudo ubicar»
pagina 11 · afirma inexistencia: 0 · «no pudimos ubicar»: 1
pagina 11 · dialogos: 0 · POST: 0
  7 passed (48.3s) · EXIT 0
```
(La línea de consola heredada de mi prueba que dice «(falso: sí está…)» es el texto viejo del `console.log`; lo que vale es «afirma inexistencia: 0».)

**R4-02 → PASS (cerrado).** `cu11-retiros-en-revision.ts`: `ResultadoDeBusqueda` con `sinUbicar` cuando se llega al tope con más
páginas; «no está en revisión» solo con la bandeja recorrida entera. La pantalla muestra «No pudimos ubicar esta orden en las
primeras 1000… no la decidas a ciegas» con reintento; `revisar()` no abre la confirmación ni envía. Nivel límite de la regla 65
cubierto en unit (página 10 hallada, página 11 sin ubicar) y e2e (última página por cursor; bandeja sin fin → nunca la 11).
Captura propia `evidencia/capturas/r4d-retiro-pagina-11-sin-ubicar-1440-light.png` (tomada durante la re-búsqueda que dispara
«Registrar mi decisión»: estado cargando, sin diálogo).
- Observación menor (no abre hallazgo): mientras busca, «Registrar mi decisión» sigue habilitado; otro clic dispara otra búsqueda (no envía nada).

## Pasada final — `3a87419b`

Delta `dc5521bc..3a87419b`: mesa (`paso-fondeo.ts`, `paso-orden.ts`, `paso-autorizacion.ts`, `textos.ts`, spec), `e2e/apoyo/red.ts`,
e2e doble y real, y `ensayo/` (`levantar.sh` nuevo, `preparar_turno.py --para-reejecutar`, README). Sin cambios en `servicios/`,
`plataforma/` ni `sql/`. Alcance: PASS.

### Reproducción en contenedor LIMPIO (siguiendo SOLO `ensayo/README.md`)

Estado de partida: 0 contenedores, 0 volúmenes de Docker, sin `servicios/*/build/libs/*.jar`, `ENSAYO_DIR` nuevo y **sin los
artefactos generados e ignorados por git** (`clientes/angular/*` salvo lo versionado, `packages/tokens/generado`,
`packages/simulado/generado`), apartados en el scratchpad. Quedaron solo `node_modules` (el README pide `yarn install`), la caché de
Gradle y las imágenes de Docker ya descargadas.

```text
# 1 · bash ensayo/levantar.sh                                             → evidencia/r4e-levantar.txt
[ensayo] sql/aplicar.sql aplicado · sql/60_semillas/sembrar.sql aplicado · sql/61_dev/sembrar_dev.sql aplicado
[ensayo] kafka en 127.0.0.1:9092 con aportaya.identidad.revocacion
[ensayo] cuentas sintéticas en …/ensayo-limpio
[ensayo] 8 servicios con readiness UP           (8 bootJar compilados por el script)
41 prefijos → …/ensayo-limpio/proxy.json
real 2m53.749s · EXIT 0
# 2 · yarn workspace @aportaya/backoffice ng serve --proxy-config $ENSAYO_DIR/proxy.json   → evidencia/r4e-ngserve-sin-generados.txt
     23 ✘ [ERROR] TS2307: Cannot find module 'clientes/angular/cumplimiento' …
     21 ✘ [ERROR] TS2307: Cannot find module 'clientes/angular/auditoria' …
     19 ✘ [ERROR] TS2307: Cannot find module 'clientes/angular/identidad' …
179 errores · portal 000                         ← FALLA: el README no pide generar clientes ni tokens (R4-04 residual)
   (la revisora restauró los artefactos generados y relanzó: portal 200)
# 3 · python3 preparar_turno.py                                           → evidencia/r4e-preparar.txt
fondeo periodo 2: 201 FONDEADO esNuevo=True · fondeo periodo 3: 201 CON_PENDIENTE esNuevo=True · verificar cuenta: 200
# 4 · eval "$(python3 entorno.py)" · playwright -c playwright.real.config.ts mesa-de-entrega   → evidencia/r4e-real-ABCD.txt
  ✓ A · fondeo rechazado e idempotente, orden sin autorizar, autorización por otra persona, cuenta inválida (39.7s)
  ✓ B · orden emitida a la cuenta verificada y repetida sin duplicar (29.4s)
  ✓ C · la orden ya viva no se duplica: el 409 real se traduce (29.3s)
  ✓ D · re-ejecutable: rechazos reales, fondeo idempotente, con pendiente sin autorizar y autorización rechazada (59.4s)
  4 passed (2.6m) · EXIT 0
playwright -c playwright.real.config.ts recorrido-del-ciclo                → evidencia/r4e-real-H2.txt
  ✓ OP_CUM · ✓ OP_ADM · ✓ OP_TES — 3 passed (1.4m) · EXIT 0
playwright … mesa-de-entrega -g "C ·|D ·"  (repetición sobre la misma base) → evidencia/r4e-real-CD-2.txt
  ✓ C · ✓ D — 2 passed (1.5m) · EXIT 0
# R4-17 contra el REAL (prueba propia temporal, borrada)                  → evidencia/r4e-real-refondeo.txt
dialogo refondeo: Volver a fondear este turno · Esto NO es una consulta: vuelve a registrar el fondeo con lo que aportes confirme ahora. …
tras Escape · POST: 0 · foco restaurado: sí
tras confirmar · estado HTTP: 200 · POST: 1
# Front sobre 3a87419b                                                    → evidencia/r4e-*.txt
ng test entregas+retiros: 8 archivos / 49 tests · typecheck EXIT 0 · lint TODO OK · test:front 204 / 1458 · test:a11y 48 / 102
playwright mesa-de-entrega retiro-aprobacion --retries=0 [CONTRA DOBLE]: 7 passed · EXIT 0
```
Stack bajado al terminar (servicios, `ng serve`, contenedores y volúmenes); las capturas del ejecutor que reescribieron las
corridas se restauraron con `git checkout`.

### Veredicto por hallazgo

| ID | Veredicto | Evidencia |
|---|---|---|
| R4-01 | **front PASS** (la UI no finge: `limitesDelServidor` en pasos 2 y 3; el bloqueo en memoria es solo aviso). Backend abierto (EJEC-10). | `paso-orden.ts`, `textos.ts` |
| R4-03 | **front PASS** (lo declara; muestra el pozo solo del fondeo de esta sesión). Backend abierto. | `paso-autorizacion.ts` |
| R4-04 | **PASS con observación**. A→B→C→D 4/4 y H2 3/3 contra el real en base y Docker limpios con `levantar.sh` (Kafka publicado y tema creados por el script). Residuo: en un clon limpio el paso 2 falla (179 errores TS) porque el README no lista `./gradlew generarClienteAngular` ni `yarn workspace @aportaya/tokens build`; el «limpio» del ejecutor fue en su mismo contenedor, con esos artefactos. Corrección: dos líneas en el README. | `r4e-levantar.txt`, `r4e-ngserve-sin-generados.txt`, `r4e-real-ABCD.txt`, `r4e-real-H2.txt` |
| R4-12 | backend (contratos sin step-up). | — |
| R4-17 | **PASS** contra el real: «Volver a fondear este turno…» abre la confirmación que dice «Esto NO es una consulta…»; Escape → 0 POST y foco de vuelta al botón; confirmar → 1 POST (200). | `r4e-real-refondeo.txt`, `capturas/r4e-real-refondeo-dialogo-1280-{light,dark}.png` |
| R4-18 | **PASS**: `escribir`, `elegirMetodo`, `escribirFecha`, `escribirGlosa` y `marcar` limpian el error local y el del servidor del campo; spec nuevo. D03 sin errores viejos. | `paso-fondeo.ts`, `paso-orden.ts`, `r4e-unit.txt` |
| R4-19 | **PASS**: `await fondear(...)` y `expect(dialog)` antes de capturar. D03 rehechas (ejecutor) y en mi corrida limpia: el diálogo con los 5 ids en 390/768/1440. Nota: `D03-…-390-light` del ejecutor mide 658 px de ancho con la mitad inferior en blanco (artefacto de captura, no del producto). | `capturas/r4e-real-D03-…-390-{light,dark}.png` |
| R4-20 | **PASS**: la lista blanca compara método + ruta + estado + `codigo` del cuerpo; `AP-SES-01` y `AP-CU04-03` existen en `identidad.yaml:203,168`. No cuenta repeticiones (una entrada admite N); aceptable. | `e2e/apoyo/red.ts`, verde en A–D |
| R4-14, 15, 16 | Bajas previas, sin cambios. | — |

### R4-21 · Baja (nuevo) · Copy contradictorio con el refondeo
- `textos.ts` `conPendienteQueHacer` sigue diciendo «cuando se cubra, **consultá de nuevo** el fondeo de este turno», justo encima
  del botón «Volver a fondear…» cuyo diálogo dice «Esto NO es una consulta». Cambiar a «volvé a fondear este turno».
- En `capturas/r4e-real-refondeo-dialogo-1280-dark.png` el botón «Fondear el pozo» del diálogo se ve atenuado; la captura se tomó
  justo después de cambiar el tema y puede ser la transición. Sin verificar; el botón respondió al clic (200).

### Capturas miradas en la pasada final (4, total 40)
`D03-…-390-light` y `D03-…-768-dark` (ejecutor) · `r4e-real-D03-…-390-dark` y `r4e-real-refondeo-dialogo-1280-dark` (propias, real).
