# Plan — EJEC-4: el portal admin cubre su parte del ciclo central del MVP

- Fecha: 2026-12-01 · Repos: PasanakuBackend · Rama: `claude/mvp-ejec4-portal-ciclo` (base `dev`) · Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu
- Predecesores: `2026-12-01-gu-f5` (e2e real contra identidad), `2026-11-26-gu-c-cierre` (A-01 quedó A MEDIAS)
- Resultado observable: un operador de Tesorería, desde `/operacion/entregas` del backoffice, fondea el pozo de un turno, ve el
  detalle línea por línea en decimal exacto con su moneda, otra persona con `ENTREGA_AUTORIZAR` lo autoriza, y quien tiene
  `ENTREGA_EJECUTAR` emite la orden de desembolso, con confirmación, Idempotency-Key, botón bloqueado y errores traducidos.
  Además se recorren y capturan las pantallas del ciclo (KYC, organizador, admisiones, grupos, custodia, cierres, tablero).
- Kill-test: autorizar con un operador SIN `ENTREGA_AUTORIZAR` debe devolver 403 del servidor y la UI decirlo en castellano
  (no el JSON crudo); emitir dos veces el mismo envío no debe crear dos órdenes (mismo `ordenId`, `esNueva=false`).

## Alcance
- IN: `apps/backoffice/**`, `clientes/angular/**` (generados, gitignorados), `docs/trabajo/2026-12-01-ejec4-portal-ciclo/`.
- OUT: `servicios/**` (EJEC-1/2), `apps/movil/**` (EJEC-3), `packages/ui` (reuso, no se toca), `sql/**`, despliegue.
  Bugs de backend se registran con reproducción y se sigue contra un doble declarado (regla 65).

## Hechos del descubrimiento (con ruta)
- `entregas.yaml` (servicios/entregas/src/main/resources/openapi): `POST /entregas` (liquidar) **410 AP-CU22-10**,
  `POST /entregas/{id}/ejecucion` **410 AP-CU22-11** («la entrega queda ENTREGADA al acreditarse el desembolso»),
  `POST /desembolsos/{id}/respuesta` **410 AP-CU28-08**. Vigentes: `POST /entregas/pozo-completo` (`fondearPozo`,
  `ENTREGA_EJECUTAR`, Idempotency-Key), `POST /entregas/{id}/autorizacion` (`ENTREGA_AUTORIZAR`, sin cuerpo, sin clave),
  `POST /desembolsos` (`emitirOrdenDesembolso`, `ENTREGA_EJECUTAR`, Idempotency-Key), `GET /desembolsos`.
- **No existe `GET /entregas` ni `GET /entregas/{id}`**: no hay bandeja de entregas ni detalle de deducciones legible.
  El único detalle con importes es la salida del fondeo (`pozo`, `confirmado`, `cubiertoMutual`, `cubiertoEmpresa`=0,
  `pendiente`, estado `FONDEADO|CON_PENDIENTE`). `DeduccionEntrega` solo aparece en la entrada retirada de `liquidarEntrega`.
- Step-up: `EntregasController`/`DesembolsosController` no lo exigen (solo `@Permiso`).
- Separación de funciones: permisos distintos (`ENTREGA_AUTORIZAR` vs `ENTREGA_EJECUTAR`). La base tiene
  `ck_entrega_segregacion` (autorizada_por ≠ ejecutada_por) pero, retirada la ejecución manual, `CU28EmitirDesembolso`
  no compara al emisor con el autorizador (ver riesgo R1).
- Patrón vecino a copiar: `rutas/operacion/retiros/pantalla-de-aprobacion-de-retiro.ts` (envío con estados
  inactivo/enviando/confirmado/sinConfirmar/rechazado, `contextoIdempotente()`, `ErrorTraducido`).
- Reuso de `@aportaya/ui`: `DesgloseDeCobro`, `DialogoDeConfirmacion`, `BarraDePasos`, `Casilla`, `Campo`, `GrupoRadio`, `Alerta`, `Boton`, `Monto`.
- Entorno: Docker arranca (dockerd), Docker Hub da 429 → imágenes por `mirror.gcr.io`. Yarn 4 por npm (`@yarnpkg/cli-dist`).

## Ambigüedades registradas
- A1. El pedido nombra «ejecutar» como acción: el contrato la retiró (410). Supuesto: **no hay botón de ejecutar**; la UI
  explica que la entrega se cierra al acreditarse el desembolso. Confirmar con Pablo / dueño de `entregas`.
- A2. «Bandeja de entregas»: sin endpoint de lectura no se puede listar. Supuesto: la pantalla trabaja por identificador
  (como la aprobación de retiros) y muestra el detalle que devuelve el fondeo. Se registra la brecha para EJEC-1/2
  (`GET /entregas?estado=` con deducciones). No se inventa contrato.
- A3. «Deducciones línea por línea»: el contrato vigente no las expone. Supuesto: se muestran las líneas que sí expone
  (pozo, confirmado, cubierto por fondo mutual, cubierto empresa, pendiente). Confirmar con dueño de `entregas`.

## H0 — Entorno real local
**CA:** Dado el repo en `dev`, cuando se levanta Postgres + servicios + portal, entonces un operador sintético entra con TOTP real.
**DoD:** salidas de arranque pegadas en `evidencia/`. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.M1 | Postgres 16 + `aplicar.sql` + semillas base y dev | psql EXIT=0 | `docker exec … psql -f aplicar.sql` EXIT=0 | HECHO |
| H0.M2 | Servicios del ciclo arrancan (bootRun/bootJar) | `/actuator/health` UP | curl health por servicio | TODO |
| H0.M3 | Operadores sintéticos con TOTP (autoriza ≠ emite) y login real en el portal | `/tablero` tras TOTP | e2e-real login PASS | TODO |

## H1 — Mesa de entrega (M-02, S1)
**CA:** Dado un turno con aportes, cuando Tesorería fondea, otra persona autoriza y Tesorería emite la orden, entonces cada
paso persiste, los importes se muestran en decimal exacto con moneda, y ningún error crudo llega a la pantalla.
**DoD:** unit + a11y + e2e dirigido (doble del contrato, 3 niveles) + e2e real si el stack llega + capturas 3×2. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Dominio `dominio/cu22-cu28-mesa-de-entrega.ts` + `envio-de-mesa.ts`: fondear/autorizar/emitir tipados con el cliente generado | spec: rutas, cuerpo, Idempotency-Key por contenido | `ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts'` | HECHO (13/13, `evidencia/h1-unit-mesa.txt`) |
| H1.M2 | Pantalla `mesa-de-entrega` + `paso-{fondeo,autorizacion,orden}` (confirmación, envío bloqueado, errores mapeados, sin «ejecutar») | spec por paso: correcto/límite/inválido | `ng test` (3 specs) | HECHO (13/13 contra doble, `evidencia/h1-unit-mesa.txt`) |
| H1.M3 | Ruta `/operacion/entregas` + entrada de menú por permiso | ruta monta con cualquiera de los dos permisos; no con solo AUDITORIA_LEER | `operacion.routes.spec.ts` | HECHO (11/11, `evidencia/h1-rutas.txt`) |
| H1.M4 | a11y de la pantalla | axe sin violaciones | `ng test --include=…a11y.spec.ts` | HECHO (4/4, `evidencia/h1-a11y-mesa.txt`) |
| H1.M5 | E2E dirigido contra doble del contrato (3 niveles) | PASS | `playwright test mesa-de-entrega` | TODO |
| H1.M6 | E2E/curl contra `entregas` real (fondeo→autorizar→emitir, idempotencia) | 201/200, mismo id | salida curl + BD | TODO |
| H1.M7 | Capturas 390/768/1440 × claro/oscuro, miradas | legibles | `evidencia/capturas/` | TODO |

## H2 — Recorrido del ciclo central contra backend real
**CA:** Dado el stack local, cuando un operador abre cada pantalla del ciclo, entonces carga con datos o vacío explicado, sin errores nuevos de consola.
**DoD:** capturas por pantalla + registro de red. **Estado:** TODO

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H2.M1 | `/cumplimiento/verificaciones` (aprobar KYC) | captura + red | TODO |
| H2.M2 | `/postulaciones-organizador` | captura + red | TODO |
| H2.M3 | `/admisiones` | captura + red | TODO |
| H2.M4 | `/grupos` (lectura) | captura + red | TODO |
| H2.M5 | `/operacion/custodia` | captura + red | TODO |
| H2.M6 | `/operacion/cierres-diarios` | captura + red | TODO |
| H2.M7 | `/tablero/financiero` | captura + red | TODO |

## H3 — A-01 invitación de operador (gu-c H6.S1.M2)
| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H3.M1 | Captura de errores por campo | captura 3×2 mirada | TODO |
| H3.M2 | Captura del paso QR TOTP | captura 3×2 mirada | TODO |
| H3.M3 | Captura del estado de carga | captura 3×2 mirada | TODO |

## H4 — Gates y entrega
| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H4.M1 | lint + typecheck del backoffice | salida EXIT=0 | TODO |
| H4.M2 | unit + a11y del backoffice | salida verde | TODO |
| H4.M3 | REPORTE.md + push + mensaje a la orquestadora | push OK | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| R1 · `emitirOrdenDesembolso` no impide que quien autorizó emita | separación de funciones solo por permisos | se registra para EJEC-1/2; la UI muestra quién autorizó y avisa |
| R2 · Kafka/eventos no levantan: no se llega a un turno con aportes por saga | sin entrega real | fondeo manual por API; si falla, doble del contrato (regla 65) |
| R3 · RAM/CPU con muchas JVM | arranques lentos | se levantan solo los servicios necesarios, de a uno |
