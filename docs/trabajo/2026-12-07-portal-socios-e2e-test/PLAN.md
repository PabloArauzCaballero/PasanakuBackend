# Plan — Dejar listo el E2E del portal del socio contra el backend real de TEST

- Fecha: 2026-12-07 · Repos afectados: este · Predecesor: `docs/trabajo/2026-12-05-marketplace-socios/OLA-2/` (H2.S4.M5, H2.S6.M6)
- Resultado observable: el orquestador, con acceso a TEST, siembra una cuenta sintética de socio con UN guion y corre UN comando
  (`yarn workspace @aportaya/portal-socios test:e2e:test-env`) que inicia sesión real en el portal (correo + clave + TOTP) y
  ejercita perfil, productos, importación y retiro contra el backend real, sin `page.route`.
- Kill-test: `playwright test --list -c playwright.test-env.config.ts` no lista pruebas, o el seed aplicado dos veces no dice `cambios: 0`.
- Esta sesión NO tiene acceso a TEST ni a credenciales: **no corre** la prueba real. Las dos microtareas de OLA-2 quedan `A MEDIAS`.

## Alcance
- IN: `infra/seeders/dev/22-socio-e2e-sintetico.json` (+ su SQL generado, entrada nueva en `scripts/generar_semillas.py`, manifiesto),
  `despliegue/ensayos/sembrar_socio_test.sh`, `apps/portal-socios/playwright.test-env.config.ts`, `proxy.test-env.js`,
  `apps/portal-socios/e2e-test/*`, script `test:e2e:test-env`, fila de OLA-2/PLAN.md, `despliegue/TEST.md` (sección corta), REPORTE.
- OUT: `17-usuarios-e2e-sinteticos.json`, `sembrar_test.sh` (los cambia otra sesión), TEST real, dependencias nuevas, backend.
- Ambigüedades registradas:
  1. El encargo dice «telefono +59170009104 / PORTAL_TEST_TELEFONO»; el portal pide **correo** + clave (`pantalla-de-ingreso.ts`, `EntradaAutenticacion.correo`).
     Supuesto: el usuario conserva el teléfono pedido y el E2E inicia sesión con `PORTAL_TEST_CORREO` (`sint-e2e-soc@example.invalid`). Confirmar: orquestador.
  2. `usuario.codigo_publico` es `VARCHAR(12)`: `SINT-E2E-SOCIO` (14) no entra. Supuesto: `SINT-E2E-SOC`. Confirmar: orquestador.
  3. Existe `28-socios-demo.json` (SINT-SOC-ADM/VEN/ATE, socio `5a5d…a1`, sin credenciales). No se toca; el encargo manda vincular a un socio del 21.
  4. Retiro con saldo: no se inventan asientos (regla 91). El E2E ejercita saldo cero; lo que exige saldo liberado queda declarado «no cubierto».

## H1 — Cuenta sintética de socio sembrable en TEST
**CA:** Dado TEST con 17 y 21 aplicados, cuando se corre `sembrar_socio_test.sh`, entonces existe SINT-E2E-SOC activo, vinculado como ADMIN al
socio demo `c47a…a1`, con rol ANUNCIANTE, credencial Argon2id y (tras `arrancar_totp_test.sh`) TOTP; la segunda corrida dice `cambios: 0`.
**DoD:** seed aplicado dos veces sobre Postgres efímero con el esquema real → segunda pasada sin filas nuevas · `bash -n` del guion · generador sin diff.
**Estado:** HECHO (contra doble en la parte del guion; ver M3)

### H1.S1 — Seed, guion y su prueba idempotente
**CA:** el seed 22 y el guion existen, validan y son idempotentes. **DoD:** los comandos de las filas. **Estado:** HECHO (ver M3: contra doble)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Seed 22 (JSON) + entrada en `generar_semillas.py` + manifiesto | el generador valida y escribe `sql/61_dev/22-…sql` y el bloque del guion | `python3 scripts/generar_semillas.py` EXIT=0 | HECHO — `evidencia/h1-seed-22-dos-veces.txt`: generador «validadas contra el modelo»; el bloque del guion y `sql/61_dev/22-…sql` generados |
| H1.S1.M2 | Aplicar el seed dos veces en Postgres efímero | 2.ª corrida no inserta filas | conteos antes/después iguales | HECHO — `evidencia/h1-seed-22-dos-veces.txt`: Postgres 16 efímero con `sql/aplicar.sql` EXIT=0; 1.ª pasada 0→1 usuario, 2.ª pasada sin cambios; medido: R-SEG-10 rechazó un factor SMS y se quitó del seed |
| H1.S1.M3 | `sembrar_socio_test.sh` con la forma de `sembrar_test.sh` | guardas, `--estado`, `--retirar`, `cambios: 0` | `bash -n` EXIT=0 + prueba local con docker simulado/psql | HECHO contra doble — `evidencia/h1-guion-sembrar-socio-ensayo-local.txt`: `bash -n` EXIT=0; corrido contra Postgres efímero con un `docker` de ensayo (NO el de TEST): guarda sin clave, siembra, 2.ª corrida `cambios: 0`, `--retirar`, re-siembra. La sonda contra identidad real y la pimienta real quedan pendientes de TEST |

## H2 — E2E contra el backend real, listo para correr
**CA:** Dado `PORTAL_API_TEST`, `PORTAL_TEST_CORREO`, `PORTAL_TEST_CLAVE`, `PORTAL_TEST_TOTP_SEMILLA`, `test:e2e:test-env` levanta solo `ng serve`
con proxy al API de TEST, inicia sesión con TOTP calculado (RFC 6238) y cubre el CA de H2.S4.M5 y H2.S6.M6 sin `page.route`; nunca imprime credenciales.
**DoD:** typecheck y lint del portal · `yarn test:front` verde · `playwright test --list -c playwright.test-env.config.ts` lista las pruebas · TOTP verificado con vectores RFC 6238.
**Estado:** A MEDIAS

### H2.S1 — Config, TOTP y pruebas contra TEST
**CA:** config + pruebas listadas, tipadas y sin secretos impresos. **DoD:** los comandos de las filas. **Estado:** A MEDIAS (falta la corrida real, M3 y M4)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | TOTP RFC 6238 con `node:crypto` + su prueba con los vectores del RFC | los 6 vectores SHA1 coinciden | prueba del helper PASS (Playwright y node) | HECHO — `evidencia/h2-totp-vectores-node.txt` 6/6 y `evidencia/h2-totp-playwright.txt` 8 passed |
| H2.S1.M2 | Config `playwright.test-env.config.ts` + proxy desde `PORTAL_API_TEST` + script yarn | sin `webServer` del simulado; trace off | `--list` EXIT=0 | HECHO — `evidencia/h2-playwright-list.txt` (15 pruebas, sin variables) y `h2-totp-playwright.txt` (`ng serve` arrancó con el proxy) · `h2-proxy-guarda.txt` |
| H2.S1.M3 | E2E perfil + productos + importación (errores del servidor al campo) | CA de H2.S4.M5 | `--list` + typecheck | HECHO — 2026-12-09 contra el stack LOCAL real (8 servicios + publicidad + almacén S3 MinIO real, Postgres 16, Kafka; sintético): `yarn playwright test -c playwright.local-env.config.ts e2e-test/perfil-productos-importacion e2e-test/retiro-con-segundo-factor` → 7 passed (perfil con error al campo, productos con rechazo del servidor, importación con fila inválida con el error por fila, retiro con segundo factor). El ENVIRONMENT de la sesión anterior (sin MinIO: `quay.io` 401) se destrabó con `bitnamilegacy/minio` del espejo; el objeto de la planilla quedó en `socios/<uuid>/catalogo/<uuid>` del bucket. Corrida literal en `docs/trabajo/2026-12-07-portal-socios-e2e-test/evidencia/H2S1M3-importacion-local-real.txt`; pasos en `docs/trabajo/2026-12-09-dec3-cierres/ensayo/README.md`. No cubierto: TEST real (necesita el acceso de Pablo/CI), otras imágenes de MinIO (la del compose es la de `quay.io`), móvil. |
| H2.S1.M4 | E2E retiro con segundo factor (saldo cero; botón bloqueado; error accionable) | CA de H2.S6.M6 | `--list` + typecheck | HECHO — 2026-12-09, stack local real: los 3 casos de `retiro-con-segundo-factor.e2e.ts` PASS (menú «Retirar» según contrato, el servidor exige segundo factor, step-up real con error accionable); trazas y corrida en `2026-12-09-dec2-recorridos/evidencia/portal-socios/`. No cubierto: un retiro con saldo liberado real (el socio sembrado tiene saldo cero; lo decide Operaciones) y TEST. |
| H2.S1.M5 | Fila de OLA-2/PLAN.md «listo para correr» (sin marcar HECHO) + TEST.md | filas M5 y M6 con el comando | `git diff` | HECHO — filas M5 y M6 de OLA-2/PLAN.md con «listo para correr» (siguen `A MEDIAS`); `despliegue/TEST.md` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Aserciones escritas sin ver el backend real | falso rojo en la corrida | aserciones sobre contrato (roles, etiquetas, códigos), nada de textos del servidor; documentado en «No cubierto» |
| `SINT-E2E-SOC` ya existe/otro dato | seed no aplica | `ON CONFLICT DO NOTHING` + `--estado` |
