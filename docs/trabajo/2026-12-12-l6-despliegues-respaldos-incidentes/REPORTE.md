# Reporte — L6 · Despliegues, Respaldos e Incidentes con fuente real

> **AVANCE: 24 / 24 — 100 %.** Regresión de auditoria (274 pruebas) y del front (1650) en verde. Quedan sin cubrir el host real de TEST y el paso por Kong (ver «No cubierto»).

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l6-despliegues-respaldos-incidentes-20261212` · PR #948 a `dev`
- Peldaño de evidencia alcanzado:
  - Backend (auditoria `/plataforma`): `TESTED` + camino real del receptor **verificado** (script del host → servicio real → PostgreSQL 16 real), ver H1.S3.
  - Scripts del host: `ensayo_restauracion.sh` **verificado** (corrida completa, `ENSAYO: PASS`, registró en auditoria real); `reconstruir-si-cambio.sh` solo `RUNS` (sintaxis + shellcheck): no hay host de TEST aquí.
  - Front: `TESTED` + `VERIFIED_FUNCTIONAL_ONLY`→visual: E2E Playwright contra un **doble declarado** de auditoria, con capturas 3×2 inspeccionadas. No se ejercitó el front contra el backend real (necesita identidad/JWKS).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | `auditoria.despliegue_registrado` y `auditoria.respaldo_registrado` en el modelo (`.puml` clases + relacional, ficha `.md`), *append-only*, `UNIQUE(clave_evento)` | `python3 scripts/generar_ddl.py` · `verificar_boveda.py` | «Sin pendientes a nivel de datos.» · `TODO OK` — `evidencia/h1s1m1-generadores.txt` |
| H1.S1.M2 | Esquema aplicado en PostgreSQL 16 real; `svc_auditoria` solo `INSERT,SELECT`; triggers append-only; humo con 69 tablas selladas | `psql -f sql/aplicar.sql` + `prueba_humo.sql` | rc=0, 0 líneas FALLA — `evidencia/h1s1m2-esquema-aplicado.txt` |
| H1.S2.M1 | Contrato `/plataforma` en `auditoria.yaml` (6 operaciones) → `PlataformaApi` generada | `./gradlew :servicios:auditoria:compileJava` | rc=0 |
| H1.S2.M2 | `FirmaDeRegistro`: HMAC-SHA256 en tiempo constante, sin secreto rechaza todo, ventana ±10 min | `FirmaDeRegistroTest` | 5/5 PASS (incluye vector conocido calculado con `openssl`) |
| H1.S2.M3 | Registro idempotente por `clave_evento` (`ON CONFLICT DO NOTHING`), lecturas con orden determinista y restauración derivada por sha256 | `OperacionDePlataformaRepositorioTest` (Testcontainers) | 6/6 PASS — `evidencia/h1h2-pruebas-backend-dirigidas.txt` |
| H1.S2.M4 | `PlataformaController`: receptores `@Publico` 201/200/401; GET con `TABLERO_SISTEMAS_VER`/`AUDITORIA_LEER`; matriz negativa | `PlataformaWebTest` | 7/7 PASS |
| H1.S2.M5 | Kong: ruta `/plataforma` con `jwt` y dos rutas públicas (`POST …/registros`) con `rate-limiting` | `python3 scripts/generar_gateway.py --verificar` | rc=0 — `evidencia/verificadores-ci.txt` |
| H1.S3.M1 | `despliegue/host/registrar-operacion.sh` firma con openssl y envía con timeout; nunca corta a quien lo llama | corrida contra auditoria real | 201 nuevo, 200 reintento (1 fila), 401 con otro secreto, sin secreto no envía — `evidencia/h1s3-e2e-script-receptor-base.txt` |
| H1.S3.M2 | Autodespliegue: `pg_dump` antes del esquema + registro de respaldo; registro de despliegue por servicio al final (éxito o falla) | `bash -n` + `shellcheck -S warning` | sintaxis OK; sin advertencias nuevas (las 4 existentes son previas) |
| H1.S3.M3 | El ensayo registra su volcado sintético y su restauración probada (mismo sha256) | `ensayo_restauracion.sh` completo con registro | `ENSAYO: PASS`, 2× `201` — `evidencia/h1s3m3-ensayo-registra.txt` |
| H2.S1.M1 | Permiso `INCIDENTE_GESTIONAR` para `ADMIN_PLATAFORMA`, `SYSTEMS_ADMIN`, `SUPER_ADMIN` | `generar_ddl.py` + grep semilla | 4 menciones en `sql/60_semillas/10-roles-y-permisos.sql` |
| H2.S1.M2 | Contrato `declararIncidente`/`avanzarEtapaDeIncidente` con `Idempotency-Key`; CU-159 en la bóveda | `compileJava` · `verificar_criterios.py` | rc=0 · «Sin divergencias entre la boveda y el codigo.» |
| H2.S1.M3 | `EtapaDeIncidente`: un paso hacia adelante; post mortem exige causa raíz | `EtapaDeIncidenteTest` | 4/4 PASS |
| H2.S1.M4 | `CU159GestionarIncidente`: `UPDATE` con la etapa vista como precondición, bitácora encadenada en la misma transacción; 422/409/404 con su código | `CU159Test` (Testcontainers) | 7/7 PASS (incluye R-AUD-01 sobre la bitácora) |
| H2.S1.M5 | Rutas de incidentes: 201/200, 403 con solo ver el tablero, 403 otro rol, 401 sin sesión | `PlataformaWebTest` | PASS |
| H3.S1.M1 | Adaptadores reales `despliegues.ts` y `respaldos.ts`; producción ya no usa `adaptadorFuenteNoDisponible` para ninguno | `ng test` sistemas | 59 suites / 274 PASS — `evidencia/h3-front-lint-y-ng-test.txt` |
| H3.S1.M2 | Historial tipo Grafana: línea de tiempo por servicio + barras apiladas por servicio y día, leyenda color+forma, tabla accesible | `historial-de-despliegues.spec.ts`, `pantalla-despliegues.spec.ts` | PASS |
| H3.S1.M3 | Interruptores simulados retirados; aviso «no disponibles» | `pantalla-despliegues.spec.ts` | PASS |
| H3.S1.M4 | Respaldos: archivo, tamaño, huella, resultado; vencimiento con el instante real | `respaldos.spec.ts` | PASS |
| H3.S2.M1 | Gestión de incidentes: POST con clave por contenido; `AP-CU159-02` al campo causa raíz | `gestion-de-incidentes.spec.ts` | PASS |
| H3.S2.M2 | Formulario declarar + diálogo avanzar: sin doble envío, datos preservados ante fallo, error por campo | `formulario-declarar-incidente.spec.ts`, `dialogo-avanzar-etapa.spec.ts` | 12/12 PASS |
| H3.S3.M1 | Prueba visual 3 viewports × 2 temas, contraste axe y desborde | `npx playwright test e2e/sistemas-l6-plataforma.e2e.ts …` | 3 + 13 PASS, consola sin errores — `evidencia/h3s3-playwright-visual.txt` |

| H4.S1.M1 | Regresión completa de auditoria y del front del backoffice | `./gradlew :servicios:auditoria:test webTest integrationTest --rerun-tasks` · `yarn test:front` | 78 + 90 + 106 PASS · 230 suites / 1650 PASS — `evidencia/h4s1m1-regresion-*.txt` |
| H4.S1.M2 | Reporte escrito y PR #948 listo para revisión | este archivo | — |

## A medias

ninguna

## Pendiente

ninguno (24/24 en `HECHO`).

## Evidencia

Índice de `evidencia/`: `h1s1m1-generadores.txt`, `h1s1m2-esquema-aplicado.txt`, `h1h2-pruebas-backend-dirigidas.txt`,
`verificadores-ci.txt` (12 verificadores del CI, todos rc=0), `h1s3-e2e-script-receptor-base.txt`, `h4s1m1-regresion-auditoria.txt`, `h4s1m1-regresion-front.txt`,
`h1s3m3-ensayo-registra.txt`, `h3-front-lint-y-ng-test.txt`, `h3s3-playwright-visual.txt`.

```text
$ bash despliegue/host/registrar-operacion.sh despliegues '<carga sintetica>'   (contra auditoria real :18080)
registrar-operacion: despliegues registrado (201)
registrar-operacion: despliegues registrado (200)        <- reintento, misma fila
registrar-operacion: despliegues NO registrado (HTTP 401) <- otro secreto
 servicio |   sha    | resultado |     origen     | filas
 aportes  | f8b6d617 | EXITOSO   | AUTODESPLIEGUE |     1
```

- Artifact de capturas: **ninguno publicado**. Las 24 capturas se tomaron y se inspeccionaron en la sesión (fuera del
  repo, regla 95.7.1), pero esta sesión no puede adjuntarlas al PR. Se reproducen con
  `CAPTURAS_DIR=<dir> npx playwright test e2e/sistemas-l6-plataforma.e2e.ts` desde `apps/backoffice`.

## No cubierto

- `reconstruir-si-cambio.sh` no corrió en el host real de TEST: el `pg_dump` vía `docker run postgres:16` con el
  entorno del job de esquema, la red `aportaya-interna` y el registro al final están escritos y sin ejercitar.
- El receptor a través de **Kong** (las rutas públicas y su `rate-limiting`): se verificó el config generado y el
  receptor directo; no se levantó Kong.
- El front contra el backend real: las GET de `/plataforma` exigen JWT verificado contra identidad; el E2E usó un doble
  declarado. La forma del contrato la cubren `PlataformaWebTest` y los specs de adaptadores.
- Contraste/teclado del historial con lector de pantalla real: solo axe y el orden de foco natural (la gráfica es
  `aria-hidden` y la tabla es la lectura accesible).
- El webhook nativo de Coolify (no firma; ver decisiones).

## Desvíos del plan

- **Rutas en `/plataforma` en vez de `/indicadores/operacion/…`.** El generador OpenAPI (7.14.0, sin `useTags`) agrupa
  por primer segmento de ruta (verificado en el bytecode de `SpringCodegen.addOperationToGroup`): bajo `/indicadores`
  las operaciones caen en `IndicadoresApi`, que implementa `IndicadoresController` (de L7, prohibido editarlo). Un
  segundo controlador con las mismas rutas daría mapeo ambiguo. Se agregó el prefijo `/plataforma` a auditoria
  (`scripts/modelo.py` → `PREFIJOS`) con su propio `PlataformaController`.
- La bitácora de incidentes usa `comun.bitacora_evento` existente (vía `BitacoraRepositorio`) en vez de una tabla nueva.
- Nombres de pruebas distintos de los del plan (`OperacionDePlataformaRepositorioTest`, `PlataformaWebTest`,
  `CU159Test`): el runner de integración elige por nombre (`*RepositorioTest`, `CU*Test`).
- Se creó **CU-159** (no estaba en el plan): los códigos de error `AP-CU<NN>-nn` exigen un caso de uso y
  `verificar_criterios.py` exige criterios Gherkin con prueba del mismo nombre.
- Archivos fuera del lote nombrado que hubo que tocar (generados o verificados por el CI): `sql/**` generado,
  `sql/50_verificacion/prueba_humo.sql` (67→69 tablas selladas), cifras de `README.md` y `docs/planes/*` (380→382
  tablas, 134→135 CU), `docs/CasosDeUso/_CasosDeUso.md`, `infra/seeders/minimos/10-roles-y-permisos.json`,
  `postman/**`, `catalogo-operaciones.json` de auditoria y `apps/backoffice/.../operaciones/dominio/operaciones.json`
  (generados), `apps/backoffice/e2e/sistemas-sin-contrato.e2e.ts` (despliegues/respaldos ya tienen fuente),
  `dominio/puertos.ts`, `dominio/incidentes.ts`, `dominio/produccion-honesta.spec.ts`.
- No se regeneró `docs/Modelos/**` ni `docs/Index.md`: en `dev` ya están desfasados (la regeneración tocaba ~160 notas
  ajenas); se sigue la práctica vigente.

## Riesgos residuales

- **Secreto**: `APORTAYA_OPERACION_SECRETO_DE_REGISTRO` no está en el compose/Coolify (es del carril L4). Sin él, el
  servicio arranca y el receptor rechaza todo (avisa una vez en el log). Desvío consciente de 90.3.4 (no falla el
  arranque) para no tumbar TEST antes de que exista la variable. En el host: `/opt/aportaya/registro.env` (600).
- `openssl dgst -hmac` recibe la clave por argumento: visible en `ps` del host durante milisegundos.
- Conflictos de merge probables en archivos generados compartidos (Kong, `sql/aplicar.sql`, semillas, Postman,
  catálogos) si otro carril también regenera: se resuelven regenerando.
- La restauración probada que hoy se registra es la del volcado **sintético** del ensayo: los respaldos reales del
  despliegue van a aparecer como «nunca probada» (vencidos) hasta que el ensayo restaure uno real.

## Decisiones y ambigüedades

1. **Coolify no firma sus webhooks** (documentación «Notifications › Webhook › setup»: no agrega firma ni secreto
   compartido; payload sin sha ni inicio). Decisión: receptor genérico HMAC llamado por el autodespliegue. Si se quiere
   el webhook de Coolify, hace falta un relevo que firme. **Confirmar con Pablo.**
2. Paso de respaldo nuevo en el autodespliegue: si `pg_dump` falla se registra `FALLIDO` y **no frena** el despliegue.
   **Confirmar con Pablo** si debe frenar.
3. «Última restauración probada» = restauración exitosa más reciente con el mismo sha256. **Confirmar con Pablo.**
4. `INCIDENTE_GESTIONAR` a `ADMIN_PLATAFORMA`, `SYSTEMS_ADMIN`, `SUPER_ADMIN`. **Confirmar con Pablo.**
5. Etapas: solo un paso hacia adelante; post mortem exige causa raíz; resuelto fija `resuelto_en`.
6. Prefijo nuevo `/plataforma` (ver desvíos). **Confirmar con Pablo / L7.**
7. Dependencias de otros carriles: `docker-compose.coolify.yml` y Coolify (variable del secreto, L4);
   `textos.ts` y el título de la ruta en `sistemas.routes.ts` siguen diciendo «Despliegues e interruptores» (no tocados).
