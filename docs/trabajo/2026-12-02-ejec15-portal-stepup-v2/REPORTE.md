# Reporte — EJEC-15 · portal backoffice al step-up v2 (B-59)

> **AVANCE: 14 / 15 — 93,3 %.** Relevo e: merge `--no-ff` de nice-mayer (`393c64bc7`, trae EJEC-13 identidad 1.1.0 y EJEC-14); el plan creció de 11 a 15 microtareas (H6 cliente real, gobierno partido en dominio+diálogo, P-25 partido en dominio+pantalla+visual). Gates finales en curso. P-12 sigue `DECISION_REQUIRED`.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec15-portal-stepup-v2`
- Peldaño de evidencia alcanzado: `VERIFIED` **contra doble** en la UI (E2E con navegador real, red y consola vigiladas, capturas 3 viewports × 2 temas inspeccionadas) para retiro y mesa de entrega; **sin** integración con los servicios reales (regla 65: el doble sustituye la espera, no la verificación final). No es `REGRESSION_VERIFIED`: falta la corrida contra los servicios integrados. Sin prueba visual: `VERIFIED_FUNCTIONAL_ONLY` no alcanzado (ver No cubierto)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `paso-de-seguridad-v2.ts`: el desafío se abre con `proposito=ADMIN` + `audiencia` (derivada del acto) + `acto` + `recurso` + `monto` + `moneda`; atadura fuera de contrato se rechaza sin red; AP-CU04-12 mapeado al campo del código | `yarn ng test --include=src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.spec.ts --reporters=verbose` | PASS 16/16 **contra doble** (correcto ×2, límite ×5 incl. `999999999999.99` y desafío vencido AP-CU04-08, inválido ×9 incl. 422 AP-CU04-12, 401, 403) · `evidencia/h1-paso-de-seguridad-v2.txt` |
| H2.S1.M1 | Dominio CU-11: `ataduraDeRetiro` firma `APROBAR_RETIRO`/`RECHAZAR_RETIRO` + orden + **lo solicitado** (de la orden del servidor); `rechazoDeRetiro` manda AP-CU11-02/07 y AP-CU04-* al campo del código y AP-CU11-17 a un mensaje accionable; `evidenciaMfa` en la entrada | `yarn ng test --include=src/app/rutas/operacion/retiros/dominio/cu11-aprobacion-de-retiro.spec.ts --reporters=verbose` | PASS 10/10 contra contrato-espejo nucleo 1.7.0 · `evidencia/h2-dominio-retiro.txt` |
| H2.S1.M2 | Pantalla CU-11: campo de código (`ap-campo-de-firma` sobre `ap-campo-otp`), firma atada antes de aprobar, sin doble envío (un solo desafío en vuelo), evidencia reusada tras respuesta perdida (misma clave, sin otro desafío), rechazo del segundo factor al campo con código borrado y desenlace/motivo conservados, AP-CU11-17 como aviso | `yarn ng test --include='src/app/rutas/operacion/retiros/**/*.spec.ts' --reporters=verbose` · `yarn typecheck` · `yarn lint` | PASS 45/45 (6 archivos, incl. a11y axe) · typecheck y lint exit 0 · `evidencia/h2-pantalla-retiro.txt`, `evidencia/h2-typecheck-lint.txt` |
| H3.S1.M1 | Dominio de la mesa: `consultar` (`GET /entregas/{id}`, doble de entregas 2.5), `ConsultaDeEntrega` (cargando/hallada/404/503/error), `ataduraDeEntrega` (entrega + **neto**), `autorizar` con `{ evidenciaMfa }`, `EnvioDeMesa.enviarFirmado` (rechazos AP-CU22-13/14, AP-CU28-10/11, AP-CU04-* al código; AP-CU22-22/AP-CU28-14 como aviso) | `yarn ng test --include=src/app/rutas/operacion/entregas/dominio/firma-de-mesa.spec.ts --reporters=verbose` | PASS 14/14 contra doble · `evidencia/h3-dominio-mesa.txt` |
| H3.S1.M2 | Pasos de la mesa: autorizar y emitir traen la entrega del servidor (cuatro estados en `ap-entrega-a-firmar`, neto en el diálogo de confirmación), piden el código (`ap-campo-de-firma`) y firman atado a entrega + neto; el cuerpo de autorizar es `{ evidenciaMfa }` y el de emitir suma `evidenciaMfa`; AP-CU22-14 al código; 503 AP-CU22-20 no firma | `yarn ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts' --reporters=verbose` · `yarn typecheck` · `yarn lint` | PASS 37/37 (5 archivos, incl. a11y axe de la mesa) · typecheck y lint exit 0 · `evidencia/h3-pasos-mesa.txt`, `evidencia/h3-typecheck-lint.txt` |
| H4.S1.M1 | Typecheck y lint del backoffice | `yarn typecheck` · `yarn lint` | exit 0 / «TODO OK» · `evidencia/h4-typecheck-lint-final.txt` |
| H4.S1.M2 | Suite completa del backoffice | `yarn test:front` · `yarn test:a11y` | 1507/1507 y 102/102 · `evidencia/h4-test-front.txt`, `h4-test-a11y.txt`; tras el rótulo visible, 179/179 en las áreas tocadas (`h5-unitarias-tocadas.txt`) |
| H6.S1.M1 | Cliente generado de identidad 1.1.0 (real, EJEC-13 integrado) en lugar del espejo `ContratoV2Pendiente` | `yarn typecheck` · `yarn ng test --include=src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.spec.ts` | EXIT=0 · PASS 16/16 · `evidencia/h6-cliente-real-identidad.txt` |
| H5.S1.M3 | Step-up v2 de los 19 actos de gobierno: `aud=aportaya-identidad`, sin monto, recurso salvo las 3 altas; atadura fuera de contrato rechazada sin red. Se ajustó una fila del spec viejo: `CREAR_ROL` con monto ahora se rechaza por `monto` (antes por `acto`); se agregó un acto desconocido para seguir cubriendo `acto` | `yarn ng test --include='src/app/rutas/sistemas/dominio/paso-de-seguridad-v2*.spec.ts' --reporters=verbose` | PASS 28/28 · `evidencia/h5-m3-gobierno-dominio.txt` |
| H5.S1.M4 | `ap-dialogo-de-acto` exige `atadura` y abre el desafío v2; sus 12 usos (18 actos con pantalla) firman su acto y su recurso (rol, solicitud, usuario, asignación, cuenta de servicio, expediente; sin recurso en las altas). Primera corrida: 13 rojos `TEST_BUG`/`DATA` (cuerpo v1 esperado; fixtures con ids no-uuid); corregidos sin debilitar: el helper ahora verifica la atadura completa | `yarn ng test --include='src/app/rutas/sistemas/**/*.spec.ts' --include='src/app/rutas/cumplimiento/**/*.spec.ts'` · `yarn typecheck` · `yarn lint` | PASS 471/471 · EXIT=0 · TODO OK · `evidencia/h5-m4-gobierno-dialogo.txt` |
| H5.S1.M1 | P-25 dominio **contra doble**: firma `VERIFICAR_CUENTA_DESTINO` (aud entregas, recurso = cuenta, sin monto) y `POST /cuentas-bancarias/{id}/verificacion-operador` con `{decision, motivo, evidenciaMfa}` e `Idempotency-Key`; entrada fuera de contrato detectada sin red; reintento sin respuesta reusa evidencia y clave (200 `esNueva=false`); AP-CU18-04/08/09/10/11/12/13/15/16 y AP-CU04-12 traducidos a su campo | `yarn ng test --include='src/app/rutas/cumplimiento/cuentas-destino/dominio/*.spec.ts' --include='src/app/rutas/sistemas/dominio/paso-de-seguridad-v2*.spec.ts'` | PASS 45/45 (17 P-25 + 28 step-up) **contra doble** · `evidencia/h5-m1-p25-dominio.txt` |
| H5.S1.M5 | P-25 pantalla `/cumplimiento/cuentas-destino` (guardia y pestaña con `VERIFICACION_RESOLVER`): cuenta, decisión, motivo, código; confirmación con lo que provoca; sin doble envío; sin respuesta conserva todo y reusa evidencia; AP-CU18-* a su campo sin texto crudo; aviso sin permiso. **Contra doble** | `yarn ng test --include='src/app/rutas/cumplimiento/cuentas-destino/**/*.spec.ts'` · regresión `cumplimiento/**` + `nucleo/**` · typecheck · lint | PASS 28/28 · 622/622 · EXIT=0 · `evidencia/h5-m5-p25-pantalla.txt` |
| H5.S1.M6 | P-25 E2E dirigido + prueba visual **contra doble**: verificar (con Escape que no registra), 503 → reintento con misma clave y evidencia → «ya estaba registrada», 422 AP-CU18-09 al código; 42 capturas (7 estados × 3 anchos × 2 temas) inspeccionadas; 3 defectos visuales propios corregidos | `PLAYWRIGHT_BROWSERS_PATH=/opt/pw-browsers CI=1 yarn playwright test e2e/verificacion-cuenta-destino.e2e.ts --trace off --retries 0` | 3/3 · `evidencia/h5-m6-p25-e2e-visual.txt`, `capturas-b59-cuenta-destino/` |
| H4.S2.M1 | E2E dirigido + prueba visual: retiro (falta código, confirmación con neto, registrada, evidencia rechazada) y mesa (confirmación con neto, orden emitida, evidencia rechazada, entrega no disponible) | `PLAYWRIGHT_BROWSERS_PATH=/opt/pw-browsers CI=1 yarn playwright test e2e/mesa-de-entrega.e2e.ts e2e/retiro-aprobacion.e2e.ts --trace off --retries 0` | 9/9 con `afirmarRed` (sin 4xx/5xx ni errores de consola no declarados) · `evidencia/h5-e2e-retiro-y-mesa.txt` · capturas inspeccionadas en `capturas-b59-retiro/` y `capturas-b59-mesa/` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H5.S1.M1 | TODO | P-25: falta el contrato (acto `VERIFICAR_CUENTA_DESTINO` en identidad y cuerpo de `POST /cuentas-bancarias/{cuentaId}/verificacion-operador`). Lo destraba EJEC-10 (entregas 2.8.0) + EJEC-13 |
| H5.S1.M2 | TODO · `DECISION_REQUIRED` | P-12: el contrato de EJEC-14 no exige step-up; decidir (coordinadora/Pablo) si la resolución de descargos lo exige y si la pantalla entra en otra tanda |
| H5.S1.M3 | TODO | Los 19 actos de gobierno de identidad al v2: próxima sesión del portal (base lista en `firma-atada.ts`; falta la atadura sin monto con `aportaya-identidad`) |

## Evidencia
- `evidencia/h1-paso-de-seguridad-v2.txt` — salida verbose del spec del step-up v2.
- `evidencia/h2-dominio-retiro.txt` — salida verbose del dominio CU-11.
- `evidencia/h2-pantalla-retiro.txt` — los 6 specs de retiros (45 pruebas).
- `evidencia/h2-typecheck-lint.txt` — typecheck y lint del backoffice.
- `evidencia/h3-dominio-mesa.txt` — dominio de la firma de la mesa (14 pruebas).
- `evidencia/h3-pasos-mesa.txt` — los 5 specs de la mesa (37 pruebas).
- `evidencia/h3-typecheck-lint.txt` — typecheck y lint tras H3.
- `evidencia/h4-test-front.txt`, `h4-test-a11y.txt`, `h4-typecheck-lint-final.txt`, `h5-unitarias-tocadas.txt`, `h5-e2e-retiro-y-mesa.txt`.
- `evidencia/capturas-b59-retiro/` (r1, r1b falta el código, r2 confirmación, r2b registrada, r3, r4, r5 evidencia rechazada) y
  `evidencia/capturas-b59-mesa/` (d1–d10), cada una en 390/768/1440 × claro/oscuro. Inspeccionadas: r1b-1440-light,
  r5-390-dark, r2-768-light, d9-1440-dark, d10-390-light.
- Entorno: `packages/simulado/generado/` faltaba (ENOENT `erp.json`, clase `ENVIRONMENT`); `yarn workspace @aportaya/simulado build`
  lo generó y además tocó ejemplos versionados (`ejemplos/identidad/asignarRolesUsuarioInterno.json` y 4 nuevos de aportes),
  que se revirtieron por estar fuera de alcance.
- Clientes: `./gradlew generateOpenApiClients --no-parallel --no-build-cache` exit 0 (como el CI). Efecto colateral: modifica
  6 clientes Dart versionados (`clientes/dart/*`, +70 líneas); se restauraron con `git checkout -- clientes/dart` porque
  están fuera de alcance (anotado como deuda: los Dart commiteados no coinciden con su contrato).
- Tokens: `yarn workspace @aportaya/tokens build` (genera `tokens.css`, gitignored) necesario para compilar las pruebas.
- Entorno: `yarn install --immutable` exit 0 con `COREPACK_NPM_REGISTRY=https://registry.npmjs.org` (corepack no
  resuelve `repo.yarnpkg.com` desde la nube: `getaddrinfo ENOTFOUND repo.yarnpkg.com`).

## No cubierto
- **Integración real** con identidad (EJEC-13), núcleo y entregas (EJEC-10): todo corre contra dobles (`page.route`, `HttpTestingController`).
  Pendiente: repetir `retiro-aprobacion.e2e.ts` y `mesa-de-entrega.e2e.ts` contra los servicios cuando se integren.
- La suite `e2e-real/` y el resto de los E2E del backoffice no se corrieron (solo los dos dirigidos).
- Smoke cross-browser: no corrido (solo chromium).
- Lector de pantalla: no probado (sí axe y el campo con etiqueta accesible + error vinculado por `aria-describedby`).
- P-25, P-12 y los 19 actos de gobierno: sin empezar (ver Pendiente).
- `ANULAR_DESEMBOLSO` (anulación de orden, R10-18/B6 de EJEC-10): el portal no tiene pantalla de anulación en esta rama; no se migró.

## Desvíos del plan
- H2.S1.M2: se extrajeron `firma-atada.ts` y `campo-de-firma.ts` (tope de 200 líneas del verificador; segundo uso real en H3) y el spec del retiro se partió en `.step-up.spec.ts` (se movió la prueba «respuesta perdida», no se borró ni se debilitó).
- Las pruebas preexistentes del retiro se adaptaron al requisito nuevo (B-59: sin código no hay firma): cada envío pasa por el desafío atado con aserción exacta del cuerpo; las aserciones de cuerpo se volvieron más estrictas (`toEqual` con `evidenciaMfa`).

## Riesgos residuales
- **Orden de despliegue (A3):** este portal manda `evidenciaMfa` y el desafío v2; contra el núcleo/entregas/identidad de
  nice-mayer (sin EJEC-10/13) la aprobación de retiros falla con 400 (campo no declarado) y `GET /entregas/{id}` no existe.
  Desplegar primero EJEC-13 + EJEC-10, después este portal.
- Los tipos-espejo (`ContratoV2Pendiente`, `VistaDeEntregaParaFirmar`, `evidenciaMfa` en las entradas) hay que borrarlos al
  integrar y regenerar el cliente; si el contrato final cambia un nombre, los dobles quedan desalineados.
- La captura `fullPage` con el diálogo abierto deja el final de la página sin velo (artefacto de la captura con capa fija,
  preexistente: ya ocurría en las capturas de EJEC-4).
- Los clientes Dart versionados (`clientes/dart/*`) no coinciden con lo que genera `generateOpenApiClients` hoy (+70 líneas en 6
  archivos): deuda fuera de alcance, no tocada.

## Decisiones y ambigüedades
- A1–A5 del PLAN (supuestos tomados y a quién confirmarlos).
- Monto de la atadura: retiro = **solicitado** (nucleo 1.7.0); autorizar/emitir = **neto** de la entrega (entregas 2.5.0, R10-03).
- Sin respuesta del servidor la evidencia se reusa (no se abre otro desafío) para que el reintento sea idéntico y la clave de
  idempotencia por contenido no duplique; un rechazo la descarta y pide código nuevo.
- `ANULAR_DESEMBOLSO` no se migró: el portal no tiene pantalla de anulación en esta rama.
