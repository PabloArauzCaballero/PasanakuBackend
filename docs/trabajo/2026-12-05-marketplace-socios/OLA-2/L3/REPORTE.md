# Reporte — MKT Ola 2 · L3: credenciales del socio, cribado y alta en el backoffice

> **AVANCE: 21 / 22 — 95,5 %.** (R1: 6 de 7 microtareas H6 en HECHO; H6.M3 = L3-A10 sigue BLOQUEADO por decisión de negocio)  
> _Línea histórica de la sesión anterior:_ 15 / 15 (microtareas del lote en HECHO; el hito H3 queda A MEDIAS por un rojo AJENO en la regresión del backoffice y porque el front corre contra backend SIMULADO — ver «A medias»)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola2-L3-identidad-cumplimiento-backoffice` (base `origin/claude/marketplace-ola2-plan`, PR #620 sin mergear) · PR a `dev` sin merge.
- Sesiones: tres (las dos primeras cortadas por el límite de uso; esta retomó desde `37e2be26c`). `git merge origin/claude/marketplace-ola2-plan` fue no-op las tres veces («Already up to date»).
- Peldaño de evidencia (regla 30), por área:
  - identidad (CU-145): **TESTED** — DoD completo del hito en verde contra PostgreSQL 16 real (Testcontainers).
  - cumplimiento (CU-143): **TESTED** — ídem; las listas restrictivas son un DOBLE DECLARADO (A2-11).
  - backoffice (pantallas CU-143/144/145): **VERIFIED_FUNCTIONAL_ONLY + prueba visual mirada, contra BACKEND SIMULADO** — no hay integración real con publicidad/núcleo (L1/L2 en paralelo).
  - Peldaño del lote = el más bajo: **TESTED / simulado**. No se declara `REGRESSION_VERIFIED` (ver rojo ajeno y «No cubierto»).

## Cierre de R1 (arreglos sobre `e6d300d8e`, merge con `origin/dev`)

| Hallazgo | Estado | Evidencia |
|---|---|---|
| R1-1 representante sin cotejar | cerrado en cumplimiento (cotejo + AP-CU143-12); **falta publicidad** que envíe nombre/documento (L3-A11) | cumplimiento integrationTest 394, webTest 121 |
| R1-2 promesa de alerta | cerrado (contrato corregido) | catálogo regenerado |
| R1-3 camino al oficial | abierto: L3-A10 (decisión de Pablo/orquestadora) | — |
| R1-4 501/503 | cerrado | web tests, generadores sin diff |
| R1-5 conflicto con dev | cerrado | merge sin conflicto pendiente |
| R1-6 / R1-7 | cerrados (front) | test:front 1617, a11y 105, E2E 15/15, capturas miradas |

Conteos: cumplimiento test 44 · webTest 121 · integrationTest 394; identidad test 217 · webTest 197 · integrationTest 347; 0 fallos y 0 omitidos. Detalle en [evidencia/R1-cierre.txt](evidencia/R1-cierre.txt). Peldaño: **TESTED** (sin integración real entre servicios ni caída de dependido).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| L3.H1.M1 | Publicidad invita al usuario del socio: ANUNCIANTE + UN correo con enlace al portal (token en el fragmento, solo hash); interno → 422 AP-CU145-07; clave de otra invitación → 422 AP-CU145-08; URL del portal vacía fuera de local → no arranca | `integrationTest --tests '*CU145Invitar*'` + `test --tests '*UrlDelPortalDeSocios*'` | PASS 8/8 + 4/4 · [evidencia](evidencia/H1-M1-cu145-invitar.txt) |
| L3.H1.M2 | Aceptación con `INVITACION_SOCIO` y TOTP obligatorio; vencido/usado/otro propósito → AP-CU09-04 | `integrationTest --tests '*CU145*Aceptacion*'` | PASS 6/6 · [evidencia](evidencia/H1-M2-cu145-aceptacion.txt) |
| L3.H1.M3 | Revocar quita ANUNCIANTE y cierra sesiones; idempotente; inexistente 404 | `integrationTest --tests '*CU145*Revoc*'` | PASS 4/4 · [evidencia](evidencia/H1-M3-cu145-revocacion.txt) |
| L3.H1.M4 | Matriz web completa de `UsuariosDeSocioController` (401/403/201/204/400/422) | `webTest --tests '*UsuariosDeSocio*'` | PASS 11/11 · [evidencia](evidencia/H1-M4-web-usuarios-de-socio.txt) |
| L3.H1.M5 | (nueva) El contexto completo de identidad arranca: `UrlDelPortalDeSocios` tenía dos constructores sin `@Autowired` | DoD completo de identidad | PASS test 207 · webTest 248 · integrationTest 347 · [evidencia](evidencia/H1-dod-identidad.txt) |
| L3.H2.M1 | «Ñandú S.R.L.» = «nandu srl»; cotejo exacto, difuso (umbral inclusivo) y por NIT; lista caída → falla cerrado | `test --tests '*CotejoDeCribados*'` | PASS 14/14 · [evidencia](evidencia/H2-M1-cotejo.txt) |
| L3.H2.M2 | Cribar idempotente (secuencial y concurrente), no persiste nombre ni NIT, lista caída sin fila; resolver una vez (409 AP-CU143-10 / -11, dos oficiales a la vez → uno gana), outbox `cumplimiento.cribado_resuelto` sin fundamento; R-UIF-14 en la base | `integrationTest --tests '*CU143*'` (PG real) | PASS 15/15 · [evidencia](evidencia/H2-M2-cu143-cribado.txt) |
| L3.H2.M3 | Matriz web completa de `CribadosController` (BFLA: publicidad no resuelve; oficial no criba; 503 con Retry-After; 400) | `webTest --tests '*Cribados*'` + DoD completo | PASS 12/12; módulo: test 38 · webTest 111 · integrationTest 382 · [web](evidencia/H2-M3-web-cribados.txt) · [DoD](evidencia/H2-dod-cumplimiento.txt) |
| L3.H3.M1 | Bandeja (cursor opaco, filtro de estado en el servidor, 4 estados de vista) y ficha (datos, faltantes, representante/KYC, cribado sin motivo, documentos con tipo real y avance, cuenta registrar/verificar, decisión con motivo y confirmación); rutas + menú con PUBLICIDAD_ANUNCIANTES | `yarn ng test --include socios/**` | PASS · [evidencia](evidencia/H3-M1-M3-vitest-socios.txt) |
| L3.H3.M2 | Importación con vista previa por celda (ícono + texto, resumen sin desplazar), confirmar solo sin errores, descartar | ídem | PASS |
| L3.H3.M3 | «Enviar credenciales» al primer ADMIN: doble clic → un pedido; 409 AP-CU145-02 explicado; AP-CU145-07 al campo correo | ídem | PASS (39 de socios + 4 de rutas) |
| L3.H3.M4 | E2E del alta completa contra backend SIMULADO (aceptado/límite/inválido, consola limpia) + 24 capturas 3 viewports × 2 temas MIRADAS | `yarn playwright test e2e/socios --workers=1 --retries=0` | PASS 15/15 · [e2e](evidencia/H3-M4-e2e-socios.txt) · [visual](evidencia/H3-M4-visual-socios.md) |
| L3.H4.M1 | Los 5 ejemplos del simulado validan contra su esquema | `yarn vitest run pruebas/ejemplos-contra-esquema.spec.ts` | PASS 409/409 · [evidencia](evidencia/H4-M1-simulado-dod.txt) |
| L3.H4.M2 | Gates `verificar_pruebas_web`, `verificar_criterios`, `verificar_boveda`, `verificar_seguridad` | los 4 scripts | EXIT=0 (seguridad tras corregir 3 patrones de L3) · [evidencia](evidencia/H4-M2-gates.txt) |
| L3.H4.M3 | Este REPORTE y el PR a `dev` (sin merge) | `gh api repos/…/pulls` | PR #639 (abierto, base `dev`, no draft); aviso en #620 |

## A medias

### H3 (hito) — backoffice del alta del socio
- **Qué anda:** las 4 microtareas: lint + `verificar_frontend.py` EXIT=0, 39 vitest de socios, `yarn build` EXIT=0, E2E 15/15 y prueba visual mirada.
- **Qué no anda:** (1) la regresión completa `yarn test:front` tiene **1 rojo AJENO**: `src/app/nucleo/matriz-de-roles.spec.ts:67` espera 37 roles y el catálogo trae 38 (el rol global `ANUNCIANTE` que sembró la orquestadora en `dae991d98`). (2) Las pantallas nunca hablaron con publicidad ni núcleo reales.
- **Qué falta exactamente:** (1) la orquestadora agrega `ANUNCIANTE` a `ESPERADO` de `matriz-de-roles.spec.ts` (decidir qué ve en el backoffice: nada, es rol del portal) — archivo fuera de la lista de L3. (2) Cuando L1/L2 mergeen, correr `e2e/socios/alta-de-socio.e2e.ts` sin `instalarDoble` contra el stack real.
- **Dónde quedó:** `apps/backoffice/src/app/rutas/publicidad/socios/**`, `e2e/socios/**`; compila (build EXIT=0).

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| L3-A7 · alta de cuenta NUEVA de socio (correo sin cuenta) | `DECISION_REQUIRED` (identidad responde 501 sin escribir) | Pablo/orquestadora: que el contrato transporte teléfono y fecha, o que la base admita cuentas de socio sin esos campos |
| Integración real del backoffice | Bloqueado por L1 (publicidad) y L2 (núcleo) | Sus PR mergeados; doble declarado en 3 niveles mientras tanto (regla 65) |

## Evidencia

Índice de `evidencia/` (salidas literales): `H1-M1…M4`, `H1-M2-M3-rojo-y-causa.txt`, `H1-dod-identidad.txt`,
`H2-M1-cotejo.txt`, `H2-M2-cu143-cribado.txt`, `H2-M3-web-cribados.txt`, `H2-dod-cumplimiento.txt`,
`H3-M1-M3-vitest-socios.txt`, `H3-M4-e2e-socios.txt`, `H3-M4-visual-socios.md`, `H4-M1-simulado.txt`,
`H4-M1-simulado-dod.txt`, `H4-M2-gates.txt`.

```text
$ ./gradlew :servicios:identidad:spotlessApply :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest --no-daemon
BUILD SUCCESSFUL · test 207 · webTest 248 · integrationTest 347 · 0 fallos
$ ./gradlew :servicios:cumplimiento:spotlessApply :servicios:cumplimiento:test :servicios:cumplimiento:webTest :servicios:cumplimiento:integrationTest --no-daemon -q
EXIT=0 · test 38 · webTest 111 · integrationTest 382 · 0 fallos   (re-corrida tras el fix de seguridad)
$ yarn playwright test e2e/socios --workers=1 --retries=0 --trace off
15 passed (1.3m)
$ yarn test:front --watch=false   (backoffice completo)
Test Files 1 failed | 221 passed (222) · Tests 1 failed | 1608 passed (1609)  ← nucleo/matriz-de-roles.spec.ts, AJENO
```

Microtareas en rojo durante la sesión y su clase (regla 80.4): `AutorizacionNegativaWebTest`/`SeguridadWebTest` de
cumplimiento e identidad sin los nuevos casos de uso mockeados (TEST_BUG → D1); `UrlDelPortalDeSocios` sin
`@Autowired` (PRODUCT_BUG → L3.H1.M5); `assertThat` ambiguo (TEST_BUG); cursor codificado en el doble HTTP y
`****4321` vs nombre accesible de `ap-cuenta-enmascarada` (TEST_BUG); 3 patrones prohibidos en `verificar_seguridad`
(PRODUCT_BUG, corregidos y re-verificados).

## No cubierto
- **R0 H6 / L3-A10 (BLOQUEANTE para producción, no cerrado en L3):** una `COINCIDENCIA_POTENCIAL` no llega a ningún oficial: no hay
  alerta, listado de pendientes ni pantalla. El camino operativo del debido proceso (91.4) **no existe**; se registra con el contrato
  exacto en el PLAN (L3-A10). Lo destraba Pablo/orquestadora (contrato `cumplimiento.yaml`) y el dueño de cumplimiento.

- **Integración real** backoffice ↔ publicidad/núcleo: todo el front está verificado contra `doble-del-alta.ts` y
  `HttpTestingController` (dobles declarados). Ninguna afirmación de este reporte vale para el servicio real.
- **Listas restrictivas reales**: el cribado coteja contra `FuenteDeListasDoble` con registros sintéticos (A2-11);
  `versiones_listas` lo marca (`DOBLE-DECLARADO-A2-11`). El umbral 0,9 es PROPUESTO por L3, sin fuente (regla 97.5.4).
- **Alerta CU-44** por coincidencia de contraparte: no se levanta (L3-A3); la fila COINCIDENCIA_POTENCIAL es el pendiente.
- **Esquema `cumplimiento.cribado_resuelto.json`** no existe (L3-A4): el evento sale por outbox sin validación de esquema.
- Cross-browser (solo Chromium), lector de pantalla real y axe sobre las pantallas nuevas: no se corrieron. Teclado: solo
  lo que ejercitan los E2E (selects, botones, inputs de archivo).
- Avance de subida (`ap-progreso`) solo visto en unitario indirecto: el doble responde sin progreso intermedio.

## Desvíos del plan

- **D1 — archivos fuera de la lista (cambio mínimo, sin tocar aserciones):** 3 `@MockitoBean` de CU-143 en
  `servicios/cumplimiento/.../web/AutorizacionNegativaWebTest.java` y `SeguridadWebTest.java`, y +1 tipo
  (`InvitacionesDeSocio`) en `servicios/identidad/.../web/SeguridadWebTest.java`. Sin ellos esas sábanas de contexto
  completo no levantaban por el cambio de L3 (los controladores dejaron de ser 501).
- Esta sesión trabajó sola (sin subagente para el backoffice como decía el relevo anterior).
- La bandeja no usa `ap-barra-de-lotes` (dice «Cargar 100 más» fijo; este contrato pagina de a 50, L3-A9).
- Entorno: `repo.yarnpkg.com` responde 403 en el proxy de la sesión → yarn 4.18.0 vía corepack con
  `COREPACK_NPM_REGISTRY=https://registry.npmjs.org`. Lo que el build del simulado regeneró fuera de L3 se descartó.

## Riesgos residuales

- Contrato de errores del shell (L3-A8): `erroresInterceptor` no conserva `campo`/`detalle`; el mapeo al campo se
  deduce del código estable. Un código nuevo sin entrada en `socios/dominio/rechazos.ts` cae arriba del formulario.
- El `<input type=file>` conserva el botón nativo del navegador (idioma del navegador); no hay átomo de archivo en `@aportaya/ui`.
- Los tipos del contrato están copiados en `socios/dominio/tipos.ts` porque `clientes/angular` todavía no los genera;
  si el contrato cambia sin regenerar, divergen en silencio (reemplazar por los generados cuando existan).

## Decisiones y ambigüedades

Las del [PLAN](./PLAN.md#ambigüedades-y-brechas-registradas-supuesto--a-quién-confirmar) (L3-A1…A9), con a quién
confirmarlas. Las nuevas de esta sesión: **L3-A8** (interceptor sin `campo`/`detalle` → dueño del shell) y **L3-A9**
(`ap-barra-de-lotes` de 100 → dueño de publicidad). **Contrato:** cumplimiento responde **503** en `cribarContraparte`
con listas caídas (falla cerrado) y `cumplimiento.yaml` 1.2.0 congelado no lo declara → la orquestadora lo agrega.
