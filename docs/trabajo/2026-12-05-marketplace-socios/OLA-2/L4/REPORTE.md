# Reporte — MKT Ola 2 · L4: portal del socio (`apps/portal-socios`)

> **AVANCE: 30 / 34 — 88,2 %.** Arreglos R0 de #637 (H2): los 10 hallazgos tienen arreglo o registro, con test rojo→verde. Faltan la CI del head (H1.S0.M4 = H2.S2.M1), su artifact enlazado (H2.S2.M2), el registro del PR (H1.S6.M4) y el aviso «LISTO PARA R1» (H2.S2.M3). Nada en rojo local.

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola2-L4-portal-socios` (desde `origin/claude/marketplace-ola2-plan`, `dac2ad16b`; con `origin/claude/marketplace-ola2-plan` `8a6e8ab2e` (#620 tras su R0) y `origin/dev` mergeados, sin conflictos)
- Revisión R0: FAIL sobre `2b63f55e6` ([veredicto en #645](https://github.com/PabloArauzCaballero/PasanakuBackend/pull/645), `veredictos/R0-637.md`). Arreglos en H2 del PLAN.
- Peldaño de evidencia: **`TESTED` + `VERIFIED` contra el doble declarado** (regla 65) en frontend. **No** hay integración real: el backend de la Ola 2 responde 501 y no está en TEST. Prueba visual hecha (3 viewports × 2 temas × 3 niveles, capturas miradas).
- Sesiones: este lote se hizo en tres relevos (dos cortes por límite de uso). Lo de los relevos 1–2 que llegó a empujarse está en `git log`; lo perdido se rehizo.

## Actualización CI (relevo 4)

Rojos de `105aab90b` clasificados con su log: (1) «Bóveda, seguridad, carriles…» y «La bóveda y el esquema no divergen» = `verificar_seguridad.py` bloque 4, tokens `tok-sintetico*` → **de este PR**, arreglado (`tok-ejemplo`); (2) «Frontend — Flutter y Angular» = `portal-socios:test:a11y` «No tests found» → **de este PR**, arreglado con 3 specs a11y (4 tests); (3) OSV-Scanner = `minimatch` 11.0.9 en `yarn.lock`, idéntico en `origin/dev` → **de dev**, sin tapar. Segundo merge de `origin/dev` (conflicto solo en un generado, regenerado sin diferencia). Local: `test:front` 122/122, `test:a11y` 4/4, build OK, verificadores OK, E2E+axe+capturas 46/46 (capturas miradas). Evidencia: `evidencia/h2s2m1-*.txt`.

**CI del head `8db5cd927`:** 20 check runs, todos en verde o `skipped` (guardas de `main`) salvo OSV-Scanner (`minimatch` 11.0.9 → 11.0.10, el mismo `yarn.lock` que `origin/dev`; lo arregla otra sesión). Lista: [evidencia/h2s2m1-check-runs-8db5cd9.txt](evidencia/h2s2m1-check-runs-8db5cd9.txt). Capturas reales de CI: [run 47600014124](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/47600014124), artifact `portal-socios-capturas` (id 15966687818, 20 MB).

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S0.M1 | Workspace `@aportaya/portal-socios` compila | `yarn workspace @aportaya/portal-socios build` | PASS · [h1s0m1-build](evidencia/h1s0m1-build.txt) |
| H1.S0.M2 | Núcleo: sesión en memoria, interceptores, errores, idempotencia, roles, socio activo | `… test` | PASS · [h1s0m2](evidencia/h1s0m2-nucleo-vitest.txt) |
| H1.S0.M3 | `verificar_frontend.py portal-socios` y `verificar_rutas_frontend.py --app portal-socios` | ambos | PASS · [h1s0m3](evidencia/h1s0m3-verificadores.txt); ampliado: ahora 34/34 rutas reales (lecturas y escrituras) con contrato · [regresión](evidencia/regresion-final.txt) |
| H1.S1.M1 | Ingreso correo + clave → TOTP, errores al campo, sin doble envío | vitest `ingreso` | PASS · [h1s1m1](evidencia/h1s1m1-ingreso.txt) |
| H1.S1.M2 | Invitación: token del fragmento → QR → clave | vitest `invitacion` + E2E | PASS · [h1s1m2](evidencia/h1s1m2-invitacion.txt), [e2e](evidencia/h1s6m1-e2e.txt) |
| H1.S1.M3 | Shell: menú lateral fijo, cajón en móvil, íconos, sin «Inicio», selector de socio | vitest `shell` | PASS · [h1s1m3](evidencia/h1s1m3-shell.txt) |
| H1.S1.M4 | (hallado por el E2E) la guarda espera la lista de socios en enlace directo | vitest `guardas` + E2E «roles» | PASS · [h1s6m1-guarda](evidencia/h1s6m1-guarda-enlace-directo.txt) |
| H1.S2.M1 | Perfil: protegidos «Lo cambia Operaciones», edición ADMIN, AP-CU146-01 al campo | vitest `perfil` | PASS · [h1s2m1](evidencia/h1s2m1-perfil.txt) |
| H1.S2.M2 | Productos: lista por estado, alta/edición en cajón, imagen, publicar/pausar/reanudar/retirar | vitest `productos` (8) + E2E | PASS · [h1s2m2](evidencia/h1s2m2-productos.txt) |
| H1.S2.M3 | Importar: planilla + ZIP opcional, vista previa por celda, confirmar/descartar | vitest `importacion` (7) + E2E | PASS · [h1s2m3](evidencia/h1s2m3-importacion.txt) |
| H1.S2.M4 | Usuarios (ADMIN): invitar, cambiar rol, revocar; último ADMIN explicado | vitest `usuarios` (6) | PASS · [h1s2m4](evidencia/h1s2m4-usuarios.txt) |
| H1.S3.M1 | Ventas por estado con `ap-monto` | vitest `ventas` | PASS · [h1s3m1](evidencia/h1s3m1-ventas.txt) |
| H1.S3.M2 | Billetera: Disponible / Por liberar / En retiro, movimientos, retiros, «Procesando» | vitest `billetera` + E2E | PASS · [h1s3m2](evidencia/h1s3m2-billetera.txt) |
| H1.S4.M1 | Retirar: solo ADMIN y con retiros habilitados, step-up, mismo `Idempotency-Key` y evidencia al reintentar | vitest `retirar` (9) + E2E + teclado | PASS · [h1s4m1](evidencia/h1s4m1-retirar.txt) |
| H1.S5.M1 | Analítica y sentimiento: tarjetas, sentimiento, estrellas, tendencia, términos, tabla alternativa | vitest `analitica` (8) + E2E | PASS · [h1s5m1](evidencia/h1s5m1-analitica.txt) |
| H1.S5.M2 | Reseñas: sin responder, responder una vez, error al campo; VENTAS solo lee | vitest `resenas` (7) | PASS · [h1s5m2](evidencia/h1s5m2-resenas.txt) |
| H1.S5.M3 | Sugerencias: filtro por estado, marcar leída | vitest `sugerencias` (4) | PASS · [h1s5m3](evidencia/h1s5m3-sugerencias.txt) |
| H1.S6.M1 | E2E «backend simulado», un worker, sin reintentos: 7 recorridos | `… test:e2e e2e/portal.e2e.ts` | PASS 7/7 · [h1s6m1-e2e](evidencia/h1s6m1-e2e.txt) |
| H1.S6.M2 | axe en 10 vistas + ingreso, claro y oscuro (0 serias/críticas); teclado en Productos y Retirar | `… test:e2e -g "accesibilidad"` | PASS 4/4 (dos corridas seguidas) · [h1s6m2](evidencia/h1s6m2-accesibilidad.txt) |
| H1.S6.M3 | 200 capturas (3 viewports × 2 temas × datos/vacío/error + estados internos), sin desborde horizontal, MIRADAS | `… test:e2e e2e/capturas.e2e.ts` | PASS 31/31 · [h1s6m3](evidencia/h1s6m3-capturas.md) |
| H2.S0.M1 | R0 #4: merge de #620 (`8a6e8ab2e`) y `dev` sin conflicto; doble de reseñas adaptado al cliente de publicidad 1.5.0 | `git merge` + `… build` | PASS · [h2s0m1](evidencia/h2s0m1-merge.txt) |
| H2.S1.M1 | R0 #1 (ALTA): la tendencia ubica cada punto por su semana, corta línea y área en los huecos y rotula «sin reseñas» | vitest `grafico-de-tendencia` (3 rojos → verdes) | PASS · [h2s1m1](evidencia/h2s1m1-tendencia-huecos.txt) |
| H2.S1.M2 | R0 #2 (ALTA): billetera sigue `proximoCursor` de movimientos y retiros con «Ver más», carga y error propios, sin perder la 1ª página | vitest `billetera` (3 rojos → verdes) | PASS · [h2s1m2](evidencia/h2s1m2-billetera-cursor.txt) |
| H2.S1.M3 | R0 #2 (ALTA): Ventas, Productos, Reseñas y Sugerencias con «Ver más» (el producto 51 se alcanza) | vitest de las 4 listas (4 rojos → verdes) | PASS · [h2s1m3](evidencia/h2s1m3-listas-cursor.txt) |
| H2.S1.M4 | R0 #3: título de 120 caracteres sin espacios ya no desborda (antes 788/840/584 y 618/665/409 px) | E2E capturas nivel «extremo» (2 rojos → verdes) + capturas miradas | PASS · [h2s1m4](evidencia/h2s1m4-desborde-titulo.txt) |
| H2.S1.M5 | R0 #6: «Opiniones positivas» sin base → «—» y pista | vitest `analitica` | PASS · [h2s1m5-m6](evidencia/h2s1m5-m6-analitica-numeros.txt) |
| H2.S1.M6 | R0 #7: singular, «Sin calificaciones», separador de miles es-BO | vitest `analitica` | PASS · [h2s1m5-m6](evidencia/h2s1m5-m6-analitica-numeros.txt) |
| H2.S1.M7 | R0 #8: sin «Volver a intentar» en 403/404/501 (salida a otra vista + qué hacer); un único error en Billetera | vitest (7 rojos → verdes) + capturas de error miradas | PASS · [h2s1m7](evidencia/h2s1m7-errores-accionables.txt) |
| H2.S1.M8 | R0 #9: medidas de `minmax`, trazo y radio como tokens o propiedades con nombre; `verificar_frontend.py` las detecta en el portal | `python3 scripts/verificar_frontend.py portal-socios` (FALLA → OK) | PASS · [h2s1m8](evidencia/h2s1m8-literales.txt) |
| H2.S1.M9 | R0 #10: el parche de montaje de #633 sigue aplicando sobre L4 (los 6 archivos del portal); riesgo de socio fijo registrado | `git apply --check --exclude=yarn.lock` | PASS · [h2s1m9](evidencia/h2s1m9-coordinacion-633.txt) |

## A medias

### H1.S0.M4 — Job del portal en CI
- Qué anda: el job `portal-socios` está en `.github/workflows/ci.yml` (clientes OpenAPI, yarn, lint, rutas, vitest, build, E2E + axe + capturas, artifacts `portal-socios-capturas` y, si falla, `portal-socios-informe-e2e`). El YAML parsea; los mismos comandos pasan en local ([regresión](evidencia/regresion-final.txt)).
- Qué no anda / no se sabe: el conflicto con `dev` ya no existe (H2.S0.M1). Falta ver la corrida de GitHub sobre el head nuevo.
- Qué falta exactamente: ver en #637 el check `Portal del socio — lint, test, build, E2E y capturas` y corregir rojos reales.
- Dónde quedó: `.github/workflows/ci.yml` en la rama, empujado.

### H1.S6.M4 — Reporte y PR
- Qué anda: este REPORTE y el PLAN al día.
- Qué falta: CI verde de #637 y registrar la corrida (el PR a `dev` y el aviso en #620 ya están hechos).
- Dónde quedó: la rama, empujada.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Despliegue del portal en TEST | fuera de L4 (lo hace la orquestadora) | build listo: `yarn workspace @aportaya/portal-socios build` exit 0 |
| CI de #637 (H1.S0.M4 = H2.S2.M1) | EN CURSO (conflicto resuelto) | la corrida de GitHub sobre el head |
| H2.S2.M2 · artifact de capturas enlazado | TODO | que la CI suba `portal-socios-capturas` |
| H2.S2.M3 · «## LISTO PARA R1» en #637 | TODO | CI toda verde |
| Verificación contra el backend real de la Ola 2 | BLOQUEADO por dependencia (L1–L3 sin desplegar; hoy 501) | L1–L3 en TEST; repetir el E2E sin `page.route` |

## Evidencia

Índice: [`evidencia/`](evidencia/). Regresión local tras los arreglos R0 ([h2-regresion-local.txt](evidencia/h2-regresion-local.txt)):

```text
$ yarn workspace @aportaya/portal-socios lint|test|build → TODO OK · 16 files, 122 tests passed · bundle complete
$ python3 scripts/verificar_rutas_frontend.py --app portal-socios → 34 · con contrato: 34 · TODO OK
$ yarn playwright test --trace off (1 worker, backend SIMULADO) → 46 passed (3.0m); 224 capturas (200 + 24 «extremo»)
$ python3 scripts/verificar_criterios.py → Sin divergencias entre la boveda y el codigo. EXIT=0
$ ./gradlew testBarrido --no-parallel (PostgreSQL 16 en Docker) → BUILD SUCCESSFUL
```

Regresión final de H1 ([regresion-final.txt](evidencia/regresion-final.txt)):

```text
$ yarn workspace @aportaya/portal-socios lint        → TODO OK, exit=0
$ yarn workspace @aportaya/portal-socios test        → Test Files 15 passed (15) · Tests 103 passed (103), exit=0
$ yarn workspace @aportaya/portal-socios build       → Application bundle generation complete, exit=0
$ python3 scripts/verificar_frontend.py portal-socios → TODO OK
$ python3 scripts/verificar_rutas_frontend.py --app portal-socios → 34 · con contrato: 34 · sin contrato: 0 · TODO OK
$ yarn workspace @aportaya/portal-socios test:e2e    → Running 42 tests using 1 worker · 42 passed (2.8m), exit=0
```

Capturas: no se versionan (`scripts/ci/sin_capturas.sh`); en CI quedan en el artifact **`portal-socios-capturas`** del
job del portal. Lo visto y lo corregido está en [h1s6m3-capturas.md](evidencia/h1s6m3-capturas.md).

### Doble declarado (regla 65), tres niveles
- Componentes: `pruebas/doble/{comunes,publicidad,nucleo}.ts` (datos, vacío, error/501 y 4xx/5xx del contrato).
- E2E: `e2e/apoyo/doble.ts` sobre `@aportaya/simulado`: `datos` · `vacio` (colecciones vacías, saldo cero) · `error`
  (501 `AP-CU00-01`); escrituras fijadas por prueba (incluye 409, 422, 503 y respuestas lentas para el doble envío).
- Todo sintético: socios, personas, cuentas y montos inventados; ningún dato real.

### Seguridad (90.6) — cambio sensible (dinero, identidad, roles)
| Amenaza | Control (archivo) | Prueba | Resultado |
|---|---|---|---|
| Doble retiro / doble alta por reintento o doble clic | `ClaveDeOperacion` + botón bloqueado (`rutas/retirar/dominio/flujo-de-retiro.ts`, `nucleo/clave-de-operacion.ts`) | vitest retirar «503 → misma Idempotency-Key y misma evidencia»; E2E «UN solo retiro» y «una sola petición» al publicar | PASS |
| Token en almacenamiento accesible por script / en la URL | sesión en memoria + refresco por cookie (`nucleo/sesion.ts`, `refresco-de-sesion.ts`); token de invitación sacado del fragmento | vitest núcleo e invitación; E2E «no queda token= en la URL» | PASS |
| Mostrar a un rol lo que no le toca (incl. enlace directo) | guarda `paraRol` que espera la lista de socios (`nucleo/guardas.ts`) | vitest `guardas`; E2E «roles» | PASS (la barrera real es el servidor: 95.6.1) |
| Filtrar el texto crudo del backend | catálogo `nucleo/errores.ts` | cada spec afirma que «texto del servidor» no aparece | PASS |
| Float en dinero | importes como cadena; comparación en centavos con `BigInt` (`rutas/retirar/dominio/retiro.ts`); `ap-monto` para pintar | vitest «monto mayor al disponible» y cuerpo `'500.00'` cadena | PASS |
- Riesgo residual: nada de esto prueba el servidor (403/404, idempotencia, step-up reales): queda para L1–L3 en TEST.

### Dinero (91.6)
El portal no genera asientos ni calcula saldos: los muestra tal como los entrega el mayor (núcleo financiero). Los
puntos 91.6.1–5 (asientos, cuadre, reversa, redondeo) **no aplican a este lote** y quedan en L2/L3. Lo que sí aplica:
idempotencia del retiro (probada contra el doble) y cero aritmética de importes en el cliente.

## No cubierto

- **Integración real**: todo se verificó contra el doble; ningún endpoint de la Ola 2 se llamó de verdad.
- axe corrió sobre el nivel `datos` de cada vista; los niveles vacío y error y la pantalla de invitación no pasaron por axe (sí por capturas).
- Lector de pantalla real (NVDA/VoiceOver): no se probó; sí nombres accesibles, foco y teclado.
- De las 200 capturas se miraron las hojas listadas en h1s6m3; el resto lo cubren el chequeo de desborde y axe.
- «Ver más»: se probó la 2ª página y su error; una 3ª página y el cambio de socio con una página extra en vuelo (la respuesta tardía se descarta en `nucleo/mas-por-cursor.ts`) no tienen spec propio.
- El nivel «extremo» del E2E cubre analítica, productos, ventas y billetera; reseñas y sugerencias no tienen título largo en el doble.
- Un solo navegador (Chromium); sin smoke cross-browser.

## Desvíos del plan

- H2.S1.M5 y H2.S1.M6 (mismo archivo) se cerraron en un solo commit; la evidencia muestra el paso intermedio (solo H6 aplicado: 3 rojos de H7).
- H2.S1.M7: los specs previos de analítica, ventas, perfil y usuarios exigían «Volver a intentar» tras 501/403/404, que es el defecto de R0 #8; se reescribieron para exigir lo contrario más una salida (el reintento de 503 sigue probado).
- H2.S1.M8: el primer intento de formatear conteos usó `Intl.NumberFormat` en `dominio/` y el verificador lo rechazó; se movió a `nucleo/formatear-conteo.ts`, excepción que la guarda ya prevé. No se tocó ninguna guarda de `scripts/ci/`.
- H2.S1.M9: no se comentó en #633 (el encargo solo pide comentar en #637); la coordinación va en este REPORTE y en el comentario de #637.

- Se agregó **H1.S1.M4** (bug de la guarda hallado por el E2E) — regla 20.6.6.
- `verificar_rutas_frontend.py` se amplió para resolver las rutas reales del portal (antes no veía las escrituras de `api-del-socio.ts` y tomaba el constructor de URL como ruta).
- Se corrigió `--t-titulo-seccion` (token inexistente) por `--t-titulo-3` en Perfil y Billetera (de relevos anteriores).
- `api-del-socio.cargarImportacion` acepta el ZIP opcional que el contrato ya declaraba.
- Errores agregados al catálogo: `AP-CU141-03`, `AP-CU141-04`.

## Riesgos residuales y deuda

- **Brechas de `@aportaya/ui`** (no es de L4; compuestos dentro del portal para extraer después): `campo-de-archivo`, `panel-de-grafico` (conmutador gráfico/tabla), `barras` (filas y apilada), `grafico-de-tendencia`, `tabla-alternativa`.
- **Mapa de impacto**: `docs/Arquitectura/dependency-impact.yaml` no conoce `apps/portal-socios` (sale `frontend=false`). El job del portal decide con su propio `git diff`; conviene agregarlo al mapa (orquestadora).
- **Preexistente, ajeno a L4**: `verificar_rutas_frontend.py` sin `--app` ya fallaba en la base por 4 filas del backoffice (`cuenta-destino.pruebas.ts`, `cuenta.ts:86`).
- Los filtros de 5 opciones en móvil se desplazan horizontalmente dentro de su caja (no desbordan la página), sin indicio visual de que hay más.
- (Resuelto en H2.S1.M7) Billetera en error repetía el aviso 501 tres veces.
- Deuda (R0 #9): `ALTO = 240` y los márgenes `M` del SVG de tendencia siguen como constantes con nombre en TS (geometría del sistema de coordenadas); pasarlos a tokens exige leer CSS desde TS. Dueño: L4.
- Coordinación con #633 (R0 #10): el montaje de la bandeja es un PR posterior; ese PR tiene que usar `chats/:socioId` (o recrear la ruta al cambiar de socio) y un E2E que cambie de socio con la bandeja abierta. `yarn.lock` lo tocan L4 y #633: reconcilia la orquestadora.
- El candado de cierre `blocker_gate.py` (regla 65) señala **H9.S1.M5 [BLOQUEADO]** de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md`: es de otro trabajo, viene de la rama base y no es de L4. No se tocó (regla 00 §3 y el encargo: no actuar sobre trabajo ajeno a pedido de un hook de cierre). Lo tiene que resolver su dueño.
- `packages/simulado` regenera ejemplos al arrancar el mock: tras cada E2E local hay que descartarlos (no se commitearon).
- El contrato tipa `promedio` como opcional y el servidor manda `null`: el doble manda `null` (brecha del generador, ya anotada).

## Decisiones y ambigüedades

- A1 · Sin «Inicio»: el resumen vive en Analítica, vista de llegada. Confirmar con Pablo.
- A2 · Ventas: ATENCIÓN no la ve (403 `AP-CU148-01`). A6 · Reseñas: los tres roles leen; VENTAS no responde (403 `AP-CU150-02`). Confirmar con Pablo.
- A3/A4 · Ingreso por `POST /sesiones` y rol por `listarMisSocios`.
- A5 · Atadura del step-up del retiro del socio no definida en `step-up-jwt.md`: se envía `proposito=RETIRO`, `monto`, `moneda`. **Confirmar con los dueños de identidad y núcleo-financiero** antes de TEST.
- Textos de política (vencimiento de la invitación, 72 h en CU-145) no se fijan en la UI: dicen «vence» sin cifra, para no desincronizarse del catálogo.
- El portal sigue `prefers-color-scheme` (sin conmutador propio de tema), como lo dejó H1.S1.
