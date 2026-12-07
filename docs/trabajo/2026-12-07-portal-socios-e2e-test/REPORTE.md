> **AVANCE: 6 / 8 — 75,0 %.** (`python3 .claude/hooks/plan_status.py`; `A MEDIAS` cuenta como no hecha. Las dos que faltan son las pruebas contra TEST, que esta sesión no puede correr.)

# Reporte — E2E del portal del socio listo para correr contra TEST

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/portal-socios-e2e-test` (desde `origin/dev`)
- Peldaño de evidencia alcanzado (regla 30), por área: **seed + guion de siembra: `VERIFIED` contra un Postgres efímero y un doble de `docker` (no contra TEST)** · **TOTP: `TESTED`** (vectores RFC) · **pruebas E2E contra TEST: `RUNS`** (compilan y se listan; NO ejecutadas contra el backend real). El del trabajo es el más bajo: **`RUNS`**. Nada de esto está «listo»: falta la corrida real de H2.S4.M5 y H2.S6.M6 (siguen `A MEDIAS` en OLA-2).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Seed `22-socio-e2e-sintetico.json` (usuario `SINT-E2E-SOC`, rol ANUNCIANTE, vínculo ADMIN al socio demo `c47a…a1`), en el manifiesto y registrado en `generar_semillas.py` | `python3 scripts/generar_semillas.py` | EXIT=0, «validadas contra el modelo»; `sql/61_dev/22-…sql` y el bloque del guion generados |
| H1.S1.M2 | El seed aplicado dos veces no cambia nada | `psql -f sql/aplicar.sql` EXIT=0 → minimos 2× → `sembrar_dev.sql` 2× → bloque del guion 2× | 1.ª pasada `usuario=0→1`, `asignaciones 15→16`, `representantes 3→4`; 2.ª pasada idéntica. `evidencia/h1-seed-22-dos-veces.txt` |
| H1.S1.M3 | `despliegue/ensayos/sembrar_socio_test.sh` con la forma de `sembrar_test.sh` (guardas de perfil y de prerrequisitos, Argon2id con pimienta del contenedor sin imprimirla, `CUENTA_SOCIO_CLAVE`, `--estado`, `--retirar`) | `bash -n` + corrida contra Postgres efímero con un `docker` de ensayo | `bash -n` EXIT=0; guarda sin clave EXIT=2; siembra; 2.ª corrida **`cambios: 0`**; `--retirar` y re-siembra. `evidencia/h1-guion-sembrar-socio-ensayo-local.txt`. **Contra doble**: ver «No cubierto» |
| H2.S1.M1 | TOTP RFC 6238 con `node:crypto`, sin dependencias | `node --experimental-strip-types` + `playwright test … totp-rfc6238` | 6/6 vectores; `8 passed`. `evidencia/h2-totp-vectores-node.txt`, `h2-totp-playwright.txt` |
| H2.S1.M2 | `playwright.test-env.config.ts` (sin simulado, `trace/screenshot/video` apagados), `proxy.test-env.js` (destino de `PORTAL_API_TEST`, https sin ruta, `secure: true`), script `test:e2e:test-env` | `playwright test --list -c playwright.test-env.config.ts` | EXIT=0, 15 pruebas listadas sin variables; `ng serve` arrancó con el proxy; el proxy rechaza destino vacío, `http` o con ruta. `evidencia/h2-playwright-list.txt`, `h2-proxy-guarda.txt` |
| H2.S1.M5 | Filas H2.S4.M5 y H2.S6.M6 de OLA-2/PLAN.md con «listo para correr» (siguen `A MEDIAS`); sección en `despliegue/TEST.md` | `git diff` | aplicado |

DoD pedidos y corridos: typecheck `yarn typecheck` EXIT=0 (`h2-typecheck.txt`, ahora incluye `tsconfig.e2e-test.json`) · lint `yarn lint` «All files pass linting» + `verificar_frontend` TODO OK (`h2-lint.txt`) · `yarn test:front` 16 archivos / 122 pruebas pasan (`h2-test-front.txt`).

## A medias
### H2.S1.M3 — E2E perfil + productos + importación (H2.S4.M5)
- Qué anda: `e2e-test/perfil-productos-importacion.e2e.ts` compila, está tipado y listado (4 pruebas: ingreso real; perfil con teléfono inválido → `aria-invalid` en su campo y valor conservado; producto con entrega a 31 días → error al campo, UN solo POST con doble clic, no se crea; importación con fila inválida → error por celda, sin botón de crear, descarte). Sin `page.route`. No cambia datos del socio demo.
- Qué no anda: **nunca se ejecutó contra el backend real** (esta sesión no tiene TEST ni credenciales). Las aserciones salen del contrato (`publicidad.yaml`: teléfono `^\+?\d{7,15}$`, entrega máx. 30) y del código del portal, no de una respuesta observada.
- Qué falta exactamente: correrlo con el comando de abajo; clasificar cada rojo (regla 80.4). Si el servidor no marca el campo con `detalle.campo` en un 400/422 genérico, la prueba de perfil o de producto fallará y eso es un `PRODUCT_BUG` de H2.S4.M5 (el CA lo exige), no un error de la prueba.
- Dónde quedó: `apps/portal-socios/e2e-test/`; compila.

### H2.S1.M4 — E2E retiro con segundo factor, saldo cero (H2.S6.M6)
- Qué anda: `e2e-test/retiro-con-segundo-factor.e2e.ts` compila y está listado (3 pruebas: pantalla Retirar con su motivo accionable; retiro sin evidencia o con evidencia falsa → 4xx con `codigo` y `mensaje`; step-up real: desafío → código TOTP de ventana nueva → evidencia → retiro por un importe que ningún saldo cubre (1 000 000,00 BOB) rechazado, y reintento con la misma `Idempotency-Key`).
- Qué no anda: no corrió contra TEST. **No cubre «botón bloqueado mientras envía» de un retiro real**: con saldo cero la pantalla bloquea el formulario antes de mostrarlo (`vista-de-retiro.ts`, `bloqueo()`), así que ese comportamiento solo se alcanza con saldo liberado y cuenta verificada. No se inventó saldo (regla 91).
- Qué falta exactamente: la corrida real; y, para el botón bloqueado, un saldo liberado legítimo en TEST (lo decide Operaciones/negocio) o aceptar que lo cubren el vitest y el E2E del simulado (`L4/evidencia/h1s6m1-e2e.txt`).
- Dónde quedó: igual que arriba.

**Comando para correr ambas** (desde la raíz del repositorio, con la cuenta sembrada; la clave y la semilla no se imprimen):
`PORTAL_API_TEST=https://api.aportaya.161.97.85.216.sslip.io PORTAL_TEST_CORREO=sint-e2e-soc@example.invalid PORTAL_TEST_CLAVE=… PORTAL_TEST_TOTP_SEMILLA=… yarn workspace @aportaya/portal-socios test:e2e:test-env`
Siembra: `despliegue/TEST.md`, «E2E del portal del socio contra TEST».

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Corrida real en TEST (cierra H2.S4.M5 y H2.S6.M6) | TODO | quien tenga acceso al VPS: sembrar (`sembrar_socio_test.sh`), TOTP (`arrancar_totp_test.sh`), `test:e2e:test-env` |
| Prueba E2E del botón bloqueado de un retiro real | TODO | saldo liberado y cuenta verificada del socio demo en TEST (decisión de negocio) |

## Evidencia
`docs/trabajo/2026-12-07-portal-socios-e2e-test/evidencia/`: `h1-seed-22-dos-veces.txt`, `h1-guion-sembrar-socio-ensayo-local.txt`, `h2-typecheck.txt`, `h2-lint.txt`, `h2-test-front.txt`, `h2-playwright-list.txt`, `h2-totp-vectores-node.txt`, `h2-totp-playwright.txt`, `h2-proxy-guarda.txt`.
Hallazgo medido: al aplicar el seed con un factor SMS, la base respondió `R-SEG-10: SMS no es un segundo factor admisible para un usuario con rol operativo; use TOTP` (psql: `22-socio-e2e-sintetico.sql:32`). Por eso el seed solo lleva un TOTP marcador y el real viene de `arrancar_totp_test.sh`.

## No cubierto
- Nada de esto corrió contra TEST ni contra los servicios Java reales: el guion se ejercitó con un `docker` de ensayo que enruta a un Postgres efímero. **Sin verificar contra el colaborador real**: la pimienta real del contenedor de identidad, la sonda `POST /sesiones` con `correo`, el vínculo (`representante_socio_comercial`) leído por publicidad y nucleo-financiero, el login con TOTP, y las 7 pruebas contra el backend.
- El reloj: los códigos TOTP exigen que runner y servidor estén dentro de ±30 s; no se midió.
- Un reinicio del worker de Playwright reinicia el registro de «ventana TOTP ya usada» (`apoyo/sesion.ts`) y podría repetir una ventana: el servidor lo rechazaría. Improbable con 1 worker y sin reintentos.
- Mensajes exactos del servidor: no se asertan (solo código y mensaje presentes, estado 4xx, `aria-invalid`).
- Capturas por viewport y tema: no aplican (no hay cambio visual); no hay a11y nueva.
- No se verificó deriva de esquema contra la base de TEST (no se toca esquema: solo un seed; el esquema efímero salió de `sql/aplicar.sql`).

## Desvíos del plan
- El encargo pedía `PORTAL_TEST_TELEFONO` y un usuario `SINT-E2E-SOCIO`. El portal inicia sesión con **correo** (`pantalla-de-ingreso.ts`; `EntradaAutenticacion.correo`) → `PORTAL_TEST_CORREO`; el teléfono `+59170009104` se sembró igual. `codigo_publico` es `VARCHAR(12)` → `SINT-E2E-SOC`. Ambos son supuestos a confirmar con el orquestador.
- El seed no incluye el factor SMS de A y B (R-SEG-10, medido). Lleva un TOTP MARCADOR (`enc:v1:demo-…`, no autentica nada) porque `scripts/verificar_seguridad.py` exige TOTP en todo operador de dev (CI lo marcó en rojo en `1ec94a76b`); `sembrar_socio_test.sh` lo desactiva para que `arrancar_totp_test.sh` siembre el real. `evidencia/h1-fix-totp-marcador.txt`.
- Se tocó `scripts/generar_semillas.py` (una entrada en `SIEMBRAS_DE_TEST`) para que el bloque SQL del guion sea generado, no escrito a mano (97.1). No se editaron `17-…json` ni `sembrar_test.sh`.
- Se agregó `tsconfig.e2e-test.json` y se sumó al script `typecheck` para que las pruebas nuevas se tipen (antes `e2e/` no se tipaba).

## Riesgos residuales
- El vínculo de la cuenta es una fila sintética (no hay KYB ni invitación CU-145 detrás): simula el estado, no reemplaza el flujo (declarado en el seed).
- Bloqueo por intentos de identidad (30 min): cada ingreso con TOTP suma un intento fallido; documentado en `TEST.md`.
- Dependencia de orden: el seed exige el 17 (`SINT-E2E-0`) y el 21; el guion lo verifica y aborta antes de escribir.
- Existe también `28-socios-demo.json` (SINT-SOC-ADM/VEN/ATE, sin credenciales); no se usó porque el encargo pedía vincular al socio del 21. Podría unificarse luego.

## Decisiones y ambigüedades
- Ver «Desvíos». A confirmar con el orquestador: (1) correo vs. teléfono como credencial de entrada del E2E; (2) código `SINT-E2E-SOC`; (3) si el retiro real con saldo debe cubrirse en TEST (qué saldo, quién lo libera).
- Sin datos sensibles en este reporte: la clave, la semilla TOTP y la pimienta no aparecen en ninguna salida pegada (la pimienta del ensayo local es un texto sintético).
