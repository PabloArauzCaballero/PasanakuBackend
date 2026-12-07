# Reporte — Ola 2 del marketplace: orquestadora (contrato primero)

> **AVANCE: 58 / 60 — 96,7 %.** (microtareas HECHO / total del [PLAN.md](./PLAN.md) de la Ola 2; #636 (L2) y #639 (L3) ya mergeados a `dev`, sus 13 microtareas pasan a HECHO con la evidencia de cada línea. A medias: 2, ambas por «falta E2E contra TEST». Salida de `plan_status.py` antes (44/60) y después en `evidencia/plan-al-dia-v2.txt`.)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Lotes: [LOTES-OLA-2.md](./LOTES-OLA-2.md) · Rama: `claude/marketplace-ola2-plan`
  → PR #620 a `dev`. Ola 1 (#613) y #609 ya están en `dev`: la rama los trae por **merge** de `origin/dev` (`978ffb386`).

### Arreglos de la revisión R0 de #620 (H2.S8) — veredicto FAIL en `claude/mkt-rev-620:…/veredictos/R0-620.md`

| Hallazgo | Arreglo | Commit | Evidencia | Peldaño |
|---|---|---|---|---|
| H1 ALTA · R-BIL-35 no regía en base existente | `generar_ddl.py` borra el UQ compuesto si existe sin `NULLS NOT DISTINCT` antes del `CREATE` | `dc536176f` | `r1-h1-indice-nnd.txt` | VERIFIED (PG16 real, dev → head) |
| H2 ALTA · `ck_representante_socio_comercial_rol` faltaba en base existente | `generar_ddl.py` emite DROP/ADD del CHECK de toda columna agregada | `d3fb0f604` | `r1-h2-check-agregada.txt` | VERIFIED |
| H3 CRÍTICA · retiros del socio encendidos en production | compose `:-false` + `SOCIOS_RETIROS_DICTAMEN_L11` + `GuardiaDeRetirosDeSocio` (no arranca prod+on sin dictamen) | `e3e93ac5c` | `r1-h3-retiros-produccion.txt` | TESTED (contexto Spring + `docker compose config`; no desplegado) |
| H4 MEDIA · R-PUB-12 se deshacía (MU1, MU2) | expediente terminal + socio ACTIVO ⇒ expediente APROBADO + trigger del socio en INSERT | `ce72af145` | `r1-h4-rpub12.txt` | VERIFIED |
| H5 MEDIA · aprobar sin `cribado_id` (MU3) | `ck_expediente_kyb_socio_aprobado` exige `cribado_id` | `f99aa279b` | `r1-h5-cribado-id.txt` | VERIFIED |
| H6 MEDIA · cribado resuelto reescribible (MU5, MU6) | CHECK coincidencias⇔resultado + trigger de transición única | `ae2861e8b` (+ catálogo `8e1de74ee`) | `r1-h6-cribado.txt` | VERIFIED |
| H7 MEDIA · cuenta del negocio sin step-up | `evidenciaMfa` en `EntradaCuentaBancariaDeSocio` (obligatoria para usuario del socio, AP-CU11-02/07), CU-149 1e + gherkin, prompt de L2 | `3fa43c8b8` | `r1-h7-step-up-cuenta.txt` | WRITTEN/RUNS (contrato; la verificación la implementa L2) |
| H8 BAJA | `nit` con `minLength/maxLength`; D14 vs CU-150, términos PROPUESTOS activos e `Idempotency-Key` de `marcarSugerenciaLeida` → A2-R1-3/4/5 | `3fa43c8b8` | este REPORTE | — |

### Arreglos de la revisión R1 de #620 (H2.S9)

| Hallazgo | Arreglo | Evidencia | Peldaño |
|---|---|---|---|
| F1 MEDIA · la guardia de H3 se evadía con `1`/`on`/`yes` y no cubría `staging` | `GuardiaDeRetirosDeSocio` lee la bandera con `@Value boolean` (misma conversión que el consumidor) y se activa en `production` y `staging`; 13 casos nuevos | `evidencia/r1-f1-f3-guardia-y-contrato.txt`: 20/0 con el arreglo; 7 fallan con el código viejo | TESTED |
| F2 MEDIA · `cumplimiento.cribado_resuelto` sin contrato | Pacto `contratos/pactos/cumplimiento-publicidad-cribado-resuelto.json` (doble declarado, regla 65). El esquema JSON lo extrae `registrar_esquemas.py` del código del productor (L3); a mano quedaría en deriva | mismo archivo | WRITTEN (el consumidor y el productor lo prueban L1/L3) |
| F3 BAJA · `cribarContraparte` sin 503 | 503 `AP-CU143-08` declarado; Postman regenerado | mismo archivo; cumplimiento 128/0 | TESTED |
| F4 BAJA · informativo | Sin cambio: el orden del expediente lo prueba el caso de uso de L1 (H2.S1.M5) | — | — |

- Deriva preexistente de dev (no de este PR): `registrar_esquemas.py extraer --verificar` → 3 con deriva en
  `nucleo_financiero.{pago_a_aliado_asentado,retencion_ejecutada,retencion_liberada}`, idéntico en `origin/dev`.
- `GuardiaDeCuentasLogicas` tiene el mismo patrón `@ConditionalOnProperty` (preexistente, anotado, no tocado).

- Peldaño de evidencia alcanzado, por área:
  - **Esquema, semillas e invariantes de base: VERIFIED** contra PostgreSQL 16 real recién creada (aplicar EXIT=0 en base
    vacía y en segunda aplicación, humo 0 FALLA, verificaciones EXIT=0, 2.ª corrida de semillas 0 filas, 37 invariantes en
    tres niveles 37 PASS / 0 FAIL, semillas de demo EXIT=0).
  - **Contratos y capa web: TESTED.** Cuatro contratos aditivos, clientes regenerados, los cuatro servicios compilan con
    jOOQ introspectando la base real; webTest 532/0 (incluye las 24 pruebas nuevas de las matrices transitorias y la
    sábana de seguridad de cada servicio), test 358/0, integrationTest de nucleo-financiero 577/0 y de publicidad 81/0 tras
    corregir un TEST_BUG. Las 44 operaciones nuevas responden **501 a propósito**: no hay comportamiento de negocio que
    verificar todavía (lo cierran L1–L4).
  - **Bóveda: verificador sin fallas; criterios sin divergencias.**
  - **CI del PR: pendiente** al escribir esto (se completa en el comentario final del PR).

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H2.S0.M1 | PLAN de la Ola 2 con H2 en 7 subtareas y 38 microtareas con CA, DoD y lote | `test -f OLA-2/PLAN.md` | PASS |
| H2.S0.M2 | ADR-065 (saldo por socio, retiro como retiro de billetera, roles por socio, KYB, portal) con 6 secciones e índice | `python3 -I scripts/verificar_boveda.py` | EXIT=0 · `evidencia/h2-boveda.txt` |
| H2.S0.M3 | CU-143…CU-150 (13 secciones, errores correlativos, ≥ 4 flujos alternativos, ≥ 3 gherkin, «Ver también» recíproco) e índice (129 casos) | `verificar_boveda.py` + `verificar_criterios.py` | EXIT=0 / EXIT=0 · `evidencia/h2-boveda.txt` |
| H2.S0.M4 | Modelo en la fuente de verdad: M14 (5 tablas nuevas + 3 columnas del socio + `rol` del representante), M10 (`socio_comercial_id` en cuenta, retención e instrumento; tipo `SOCIO_COMERCIAL`; `instrumento_fondeo.usuario_id` NULL), M12 (`cribado_contraparte`); fichas de negocio; DDL generado | `python3 scripts/generar_ddl.py` | 380 tablas · «Sin pendientes a nivel de datos» · `sin_resolver: []` · `evidencia/h2-esquema-aplicar.txt` |
| H2.S0.M5 | R-PUB-12/13/14, R-BIL-34/35, R-UIF-14 en `Restricciones.md` → `restricciones.sql` | `psql -f evidencia/h2-invariantes.sql` | 37 PASS / 0 FAIL · `evidencia/h2-invariantes.txt` |
| H2.S0.M6 | Semillas: política `INVITACION_SOCIO`, permiso `PORTAL_SOCIO` al rol `ANUNCIANTE`, rol de servicio `SERVICIO_NUCLEO_FINANCIERO`, 24 términos de sentimiento PROPUESTOS | `psql -f sembrar.sql` dos veces | 1.ª 1143 filas, 2.ª **0** · conteos 1/1/1/24 · `evidencia/h2-esquema-aplicar.txt` |
| H2.S0.M7 | Contratos aditivos: publicidad 1.4.0 (`/socios`, 32 operaciones), nucleo-financiero 1.10.0 (`/billeteras-de-socio`, 7 + `EntradaRetencion.socioComercialId`), identidad 1.3.0 (`/usuarios-de-socio`, 2), cumplimiento 1.2.0 (`/cribados`, 3); clientes Dart/Angular/TS, Postman y catálogo de operaciones regenerados | `./gradlew generateOpenApiClients --no-parallel --no-build-cache` | EXIT=0 · `evidencia/h2-clientes-generados.txt` |
| H2.S0.M8 | Prefijos nuevos en `modelo.PREFIJOS` (y `/billeteras-de-socio` en rutas sensibles de Kong); Kong regenerado (81 rutas) | `python3 scripts/generar_gateway.py --verificar` | EXIT=0 · `evidencia/h2-gates-ci-locales.txt` |
| H2.S0.M9 | Controladores 501 transitorios con `@Permiso`/`@PermisoAlternativo` en los 4 servicios + matriz web mínima; los 4 compilan | `./gradlew …spotlessCheck compileTestJava testBarrido webTest` | EXIT=0 · webTest 532/0 · `evidencia/h2-gradle-web.txt`, `h2-gradle-test.txt`, `h2-integration.txt` |
| H2.S0.M10 | Guiones de la CI en local sobre el árbol final | 21 guiones | 21 × EXIT=0 · `evidencia/h2-gates-ci-locales.txt` |
| H2.S0.M11 | `LOTES-OLA-2.md`: L1–L4 con archivos exactos, CA, DoD y prompt completo; propiedades y compose de TEST declarados por la orquestadora para que ningún lote toque despliegue | `python3 -I evidencia/h2-s0-m11-disjuncion.py` | 0 choques entre lotes ni contra la Ola 1 · `evidencia/h2-s0-m11-disjuncion.txt` |
| H2.S0.M12 | PR #620 a `dev` con la CI verde completa (sin merge: lo hace la mergeadora) | `gh api …/commits/2ba993ae2/check-runs` | 12 success · 6 skipped por diseño · mergeable clean · `evidencia/h2-ci.txt` |
| H2.S8.M1 | Merge de `origin/dev`; conflictos de fuente resueltos a mano, generados regenerados; versiones de contrato que chocaban con dev: identidad 1.4.0, publicidad 1.5.0 | generadores + `git status --porcelain` | PASS — limpio; `evidencia/r1-gates-locales.txt` |
| H2.S8.M2 | H1: R-BIL-35 rige en base existente | `r1-deriva-existente.sh sql` + `h2-invariantes.sql` | PASS — R-BIL-35 5/5 en vacía y existente; `evidencia/r1-h1-indice-nnd.txt` |
| H2.S8.M3 | H2: CHECK de columna agregada en base existente | `r1-deriva-existente.sh sql` | PASS — `diff EXIT=0`, invariantes 37/0 en las dos; `evidencia/r1-h2-check-agregada.txt` |
| H2.S8.M4 | H3: retiros del socio apagados en production | `PERFIL_SPRING=production docker compose … config` + `GuardiaDeRetirosDeSocioTest` + 2 mutantes | PASS — `"false"`; 6/0; mutantes mueren; `evidencia/r1-h3-retiros-produccion.txt` |
| H2.S8.M5 | H4: R-PUB-12 no se deshace | `r1-mutantes.sql` + `h2-invariantes.sql` | PASS — MU1 y MU2 mueren; `evidencia/r1-h4-rpub12.txt` |
| H2.S8.M6 | H5: aprobar exige `cribado_id` | `r1-mutantes.sql` | PASS — MU3 muere; `evidencia/r1-h5-cribado-id.txt` |
| H2.S8.M7 | H6: cribado resuelto no se reescribe | `r1-mutantes.sql` + `h2-invariantes.sql` | PASS — MU5 y MU6 mueren; 54/0 en vacía y existente; `evidencia/r1-h6-cribado.txt` |
| H2.S8.M8 | H7: step-up al registrar la cuenta del negocio (contrato) | `generateOpenApiClients` + `compileTestJava` | PASS — EXIT=0, el modelo generado trae `evidenciaMfa`; `evidencia/r1-h7-step-up-cuenta.txt` |
| H2.S1.M1–M5, H2.S2.M1–M4, H2.S3.M4–M5, H2.S4.M1–M3, H2.S5.M4–M5, H2.S7.M1–M3 | Lote L1 (PR #641, mergeado): cada una con su DoD y su salida literal en `L1/evidencia/` (según su `L1/PLAN.md`); las que cruzan servicios quedaron contra dobles en 3 niveles (identidad, cumplimiento, nucleo-financiero) | `gradle test/integrationTest/webTest` de L1 | PASS · `L1/evidencia/H2.S*.txt` · `L1/evidencia/L1.M22-gradle.txt` |
| H2.S4.M4, H2.S5.M6, H2.S7.M4 | Lote L4 (PR #637, mergeado): portal del socio; vitest, axe y capturas 3×2 miradas | `yarn workspace @aportaya/portal-socios test` + `test:e2e` | PASS · `L4/evidencia/h1s1m*.txt`, `h1s3m*.txt`, `h1s5m1-analitica.txt`, `h1s6m2-accesibilidad.txt`, `h1s6m3-capturas.md` (contra backend simulado) |
| H2.S8.M9 | Suites del veredicto sobre el head arreglado | `./gradlew …:{test,webTest,integrationTest}` (4 servicios) | PASS — BUILD SUCCESSFUL; 0 fallas; `evidencia/r1-gradle.txt` |
| H2.S8.M10 | Comentarios a los PR de los lotes y «LISTO PARA R1» en #620 | `gh api …/issues/{n}/comments` | PASS — #641, #636, #639, #637 y #620 |
| H2.S1.M6 (L3) | Cribado idempotente, cotejo normalizado, resolución única (PR #639) | `integrationTest --tests '*CU143*'` | PASS 15/15 PG real, listas = doble declarado · [cotejo](L3/evidencia/H2-M1-cotejo.txt), [cribado](L3/evidencia/H2-M2-cu143-cribado.txt) |
| H2.S1.M7, H2.S2.M5 (L3) | Backoffice: expediente, importación con vista previa (PR #639) | `yarn ng test --include socios/**` + capturas 3×2 | PASS 43/43, contra backend simulado · [vitest](L3/evidencia/H3-M1-M3-vitest-socios.txt), [visual](L3/evidencia/H3-M4-visual-socios.md) |
| H2.S3.M1–M3 (L3) | Invitar, aceptar con `INVITACION_SOCIO`, revocar (PR #639) | `integrationTest --tests '*CU145*'` | PASS 8/8, 6/6, 4/4 · [M1](L3/evidencia/H1-M1-cu145-invitar.txt), [M2](L3/evidencia/H1-M2-cu145-aceptacion.txt), [M3](L3/evidencia/H1-M3-cu145-revocacion.txt) |
| H2.S5.M1–M3 (L2) | Retención con socio, pago al socio con asiento cuadrado, billetera (PR #636) | `integrationTest` CU148* | PASS 4/4, 7/7, billetera; contra doble de publicidad · [M1](L2/evidencia/H1.S1.M1-retencion-con-socio.txt), [M2](L2/evidencia/H1.S1.M2-pago-al-socio.txt), [M3](L2/evidencia/H1.S1.M3-billetera-del-socio.txt) |
| H2.S6.M1–M5 (L2) | Cuenta del negocio, verificación, retiro, bandera, listado (PR #636) | `integrationTest` CU149* + `webTest` | PASS 11/11, 8/8, CU-11 86/86; contra dobles de segundo factor y proveedor · [M1–M2](L2/evidencia/H1.S2.M1-M2-cuenta-del-negocio.txt), [M3](L2/evidencia/H1.S2.M3-retiro-del-socio.txt), [M4](L2/evidencia/H1.S2.M4-bandera.txt), [M5](L2/evidencia/H1.S2.M5-listar-retiros.txt) |

## A medias

### H2.S4.M5 — Portal: perfil y productos
- Qué anda: vitest de perfil, productos e importación (`L4/evidencia/h1s2m1-perfil.txt`, `h1s2m2-productos.txt`, `h1s2m3-importacion.txt`) y E2E contra backend simulado (`L4/evidencia/h1s6m1-e2e.txt`).
- Qué no anda: el DoD exige E2E contra TEST; no se ejercitó.
- Qué falta exactamente: desplegar `apps/portal-socios` en TEST y correr el E2E contra el backend real.
- Dónde quedó: PR #637 mergeado; compila y sus tests pasan contra el doble.

### H2.S6.M6 — Portal: retirar con segundo factor
- Qué anda: vitest de retirar (`L4/evidencia/h1s4m1-retirar.txt`) y E2E del retiro con segundo factor contra backend simulado.
- Qué no anda: E2E contra TEST; el despliegue a TEST todavía no ocurrió (el backend de retiros, #636, ya está en dev).
- Qué falta exactamente: desplegar el portal en TEST y correr el E2E.
- Dónde quedó: PR #637 mergeado; compila y sus tests pasan contra el doble.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| L1.R0.M15 (BAJA-4, invitar a un usuario ya activo) | BLOQUEADO (`DECISION_REQUIRED`) | Orquestadora / Pablo: cambio del contrato de identidad (ver `L1/REPORTE.md`) |
| Despliegue de `apps/portal-socios` en TEST (compose/Coolify/Kong de un front nuevo) | TODO | Orquestadora o despachadora tras L4 (no es de ningún lote para no compartir `generar_compose.py`) |
| Reclasificación del saldo histórico de `OBLIGACION_ALIADOS` a las cuentas de socio | BLOQUEADO (`DECISION_REQUIRED`) | Contabilidad decide si se reclasifica y con qué contra-asiento (ADR-065, Consecuencias) |
| Retiros del socio en producción | BLOQUEADO (`DECISION_REQUIRED`, legal) | Dictamen L-11 (D4, ADR-057); hasta entonces la bandera queda apagada por omisión |
| Pedidos de L2 (#636) a la orquestadora: glob de `verificar_criterios` (`CU{nn}(?!\d)`), `@MockitoBean` en `SeguridadWebTest`, B-L2-1 (`instrumento_fondeo.registrado_por`, `numero_cifrado`), `AP-CU148-03/04`, variables de compose B-L2-3 | TODO | Orquestadora en un turno propio: no son hallazgos de R0 y quedaron fuera de estos arreglos |
| Pedidos de L3 (#639): `ANUNCIANTE` en `matriz-de-roles.spec.ts`, 503 de `cribarContraparte`, esquema `cumplimiento.cribado_resuelto.json`, `INVITACION_SOCIO` en `VIGENTE`, L3-A7 | TODO / `DECISION_REQUIRED` (L3-A7) | Orquestadora en un turno propio; L3-A7 lo decide Pablo |
| Pedido de L4 (#637): `dependency-impact.yaml` sin `apps/portal-socios`; despliegue del portal en TEST | TODO | Orquestadora |
| Encender `SOCIOS_RETIROS_HABILITADOS=true` en las variables de Coolify de TEST (H3) | TODO | Quien opera TEST; sin eso los retiros del socio quedan apagados también en TEST (fallo seguro) |
| D14 vs CU-150 (¿ATENCIÓN responde reseñas?) | BLOQUEADO (`DECISION_REQUIRED`) | Pablo (A2-R1-3) |
| Contenido real de las listas restrictivas para el cribado | BLOQUEADO (`DECISION_REQUIRED`) | Fuente y licencia de los datasets (UIF/ONU/OFAC) a confirmar por cumplimiento (A2-11); L3 trabaja contra un doble declarado en tres niveles |

## Evidencia

- `evidencia/plan-al-dia.txt`: salida de `plan_status.py` antes (22/60) y después (44/60) de esta actualización.

Todo en `evidencia/` de esta carpeta (texto; no hay capturas: esta sesión no tiene cambio visual).

| Archivo | Qué demuestra |
|---|---|
| `h2-esquema-aplicar.txt` | PG16 recién creada: `generar_ddl` EXIT=0, `aplicar.sql` EXIT=0 en vacía y sembrada, humo 0 FALLA, verificaciones EXIT=0, semillas 1143 → 0, tablas y columnas nuevas presentes con su nulabilidad, demo EXIT=0 |
| `h2-invariantes.sql` / `h2-invariantes.txt` | R-PUB-12/13/14, R-BIL-34/35, R-UIF-14 y el CHECK del rol en tres niveles: 37 PASS / 0 FAIL (y la corrida anterior 35/2 con su causa) |
| `h2-boveda.txt` | `verificar_boveda` EXIT=0 (129 casos · 380 tablas · 355 entidades · 217 restricciones · 63 ADR) y `verificar_criterios` EXIT=0 |
| `h2-clientes-generados.txt` | `generateOpenApiClients` EXIT=0 |
| `h2-gradle-web.txt` | spotlessCheck, compileTestJava, testBarrido y webTest de los 4 servicios: EXIT=0; 46 + 142 + 240 + 104 pruebas web, 0 fallas |
| `h2-gradle-test.txt` | `test` de los 4 servicios: 19 + 112 + 203 + 24, 0 fallas |
| `h2-integration.txt` | integrationTest publicidad (81, 1 falla → TEST_BUG corregido) y nucleo-financiero (577/0); ArranqueTest de los 4 en verde tras la corrección |
| `h2-gates-ci-locales.txt` | 21 guiones de la CI, todos EXIT=0 |
| `r1-deriva-existente.sh` | Base vacía (head) contra base existente (`origin/dev` → head): aplica, siembra y compara índices, restricciones y triggers (corrida «Ola 1 → Ola 2» que pidió R0) |
| `r1-mutantes.sql` | Los mutantes del anexo del veredicto (u1/u2 = usuarios sintéticos de la semilla dev; MU8 con la columna real) |
| `r1-h1-indice-nnd.txt` … `r1-h7-step-up-cuenta.txt` | Antes/después de cada hallazgo (ver la tabla del encabezado) |
| `r1-gates-locales.txt` | 16 guiones de la CI EXIT=0, generadores sin diff, `aplicar.sql` dos veces y semillas 2.ª corrida 0 INSERT con filas |
| `r1-gradle.txt` | `test`, `webTest` e `integrationTest` de los 4 servicios sobre el head arreglado |
| `h2-s0-m11-disjuncion.py` / `.txt` | Lotes disjuntos: L1 45, L2 20, L3 24, L4 6 entradas; 0 choques entre sí y con L1–L4 de la Ola 1 |
| `h2-ci.txt` | Check-runs del PR #620 en `2ba993ae2`: verde completa; rojos corregidos en el camino y el E2E con re-ejecución |

```text
$ psql -f evidencia/h2-invariantes.sql
 pass | fail
   37 |    0
$ psql -f 60_semillas/sembrar.sql   # corrida 2
filas insertadas: 0
$ python3 -I scripts/verificar_boveda.py
          cifras vigentes: 129 casos de uso · 380 tablas · 355 entidades · 217 restricciones · 63 ADR
EXIT=0
$ ./gradlew …webTest (4 servicios)
BUILD SUCCESSFUL · publicidad 46/0 · nucleo-financiero 142/0 · identidad 240/0 · cumplimiento 104/0
```
- Artifact de capturas: ninguno (sin cambio visual en esta sesión).

## No cubierto

- **Comportamiento de negocio de las 44 operaciones nuevas**: todas responden 501; nada de KYB, catálogo, billetera ni
  retiro está implementado (lo hacen L1–L4). Las matrices web solo fijan 401/403/existencia de la ruta.
- **Regla 91.6 (asientos, idempotencia, cuadre, reversa, redondeo)**: no aplica todavía porque no se movió un centavo; es
  DoD obligatorio de L2.
- **Regla 98.8 (saltos, contrato, duplicado, caída del dependido, traza)**: no ejercitada; es DoD de L1 y L2.
- `integrationTest` completo de identidad y cumplimiento: solo se corrió su ArranqueTest; el resto lo corre la CI.
- `contractTest` y `sagaTest` de los servicios: los corre la CI.
- La bóveda de entidades **ajenas** desfasada en la base (ver Riesgos): no se regeneró.

- **R1 de #620:** el verificador de step-up de `registrarCuentaBancariaDeSocio` (H7) no está implementado en esta rama
  (controlador 501): lo hace L2. La guardia de H3 se probó con el contexto de Spring y con `docker compose config`, no
  con un despliegue real en Coolify. La deriva «base existente» se midió contra el esquema de `origin/dev` aplicado en
  PG16, no contra un volcado de TEST. `contractTest` y `sagaTest` los corre la CI.

## Desvíos del plan

- **El retiro del socio va por nucleo-financiero, no por `entregas`.** El encargo listaba «entregas (desembolsos)» para
  leer; el descubrimiento mostró que nucleo ya tiene el retiro de billetera completo (CU-11: `orden_retiro`,
  `instrumento_fondeo` con enfriamiento, step-up, retención primero). ADR-065 lo justifica; `entregas` queda para el canje
  de ADR-057. El PLAN compartido (H2.S6) decía «retiros a cuenta verificada con 72 h…» sin fijar servicio: no lo contradice.
- **La bóveda generada se commitea en parte.** `generar_boveda.py` reescribe todo `docs/Modelos/`, y en la base había notas
  de **otras** sesiones sin regenerar (p. ej. `evidencia_step_up_consumida`, `etapa`, `subasta_cupo`) cuyas entidades no
  tienen caso de uso: regenerarlas pone en rojo el verificador por algo ajeno. Se commitearon solo las notas nuevas de las
  6 entidades de la Ola 2, sus relaciones y los fragmentos de notas existentes que nombran lo nuevo (filtrado por hunks del
  diff generado, no editado a mano).
- **R-BIL-35 se apoya en el índice existente** en vez del índice propio que se escribió primero (ver Decisiones A2-12).
- **`ArranqueTest` de los 4 servicios**: se agregaron los prefijos nuevos a su copia de `modelo.PREFIJOS` (TEST_BUG; no
  estaba previsto en el plan).
- **Variables de compose de TEST** (`SOCIOS_RETIROS_*`, `PORTAL_SOCIOS_URL`) y sus propiedades en `application.yml` las
  declaró la orquestadora para que L2 y L3 no compartan `generar_compose.py`.
- **`publicidad.yaml`**: además de agregar las operaciones al final, se subió `info.version` a 1.4.0 con su nota de cambios
  (regla 98.1.3) y se agregaron dos líneas de comentario en el bloque de errores nuevo para los códigos que devuelven
  identidad y cumplimiento (los exige `verificar_criterios.py` en el contrato del servicio dueño del CU).

- **R1 de #620:** casos de `h2-invariantes.sql` reordenados o completados (TEST_BUG de orden, sin debilitar ningún
  requisito): el «segundo expediente del mismo socio» pasa a un socio POSTULADO (sobre uno ACTIVO lo corta antes el
  trigger nuevo) y los inválidos de aprobación llevan `cribado_id` para que cada uno aísle su motivo.
- **R1 de #620:** el `DROP INDEX` que rehace un UQ sin `NULLS NOT DISTINCT` corre dentro de la transacción de
  `aplicar.sql` (no puede ser `CONCURRENTLY`); `instrumento_fondeo` es chica, el bloqueo es corto (97.3.3 declarado).

## Riesgos residuales

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Conflictos de merge con la orquestadora de la Ola 1 (PR #613 sin mergear) en `14_publicidad_campanas.puml`, `Restricciones.md`, `modelo.py`, `generar_ddl.py`, `publicidad.yaml`, `sql/**` generado, Postman y catálogos | merge manual | Solo se agregaron bloques; esta rama sale de la de la Ola 1. Lo generado se regenera tras el merge |
| Números CU-143…150 / ADR-065 también tomados por la Ola 3 (en paralelo) | verificador en rojo al mergear la segunda | Reservados en PLAN y LOTES (A2-9); renumera la segunda en entrar |
| Bóveda de entidades ajenas desfasada en la base (11 entidades sin nota ni caso de uso: `evidencia_step_up_consumida`, `evidencia_step_up_entrega`, `solicitud_recuperacion_acceso`, `pedido_refondeo`, `puja_subasta`, `subasta_cupo`, `turno_del_grupo`, `verificacion_cuenta_destino`, `desbloqueo_etapa`, `etapa`, `disponibilidad_servicio_dia`) | la próxima sesión que regenere la bóveda completa la encuentra en rojo | Fuera de alcance (regla 00 §3): registrado acá para sus dueños |
| Clave basura preexistente en `publicidad.yaml` (Ola 1): `AliadoDelCatalogo.logoUrl` tiene una coma dentro de un mapa de flujo y crea la propiedad `si lo tiene` | un cliente estricto podría generar un campo raro | Avisar a la orquestadora de la Ola 1; no se tocó (archivo de la Ola 1) |
| E2E `catalogo-gobierno.e2e.ts:151` (backoffice, `aportes/pago`, fuera del diff): `Promise.all(document.getAnimations().map(a => a.finished))` rechaza con `AbortError` si una animación se cancela; falló una vez en #620 y pasó en la única re-ejecución | rojo intermitente en cualquier PR | Hipótesis (no demostrada): la espera del test no tolera animaciones canceladas; la corrección (`Promise.allSettled`) es del dueño del backoffice, fuera de alcance |
| Retiro de billetera sin instrucción automática al proveedor en producción (`validar_flujos` H8-01) | un retiro del socio quedaría AUTORIZADO sin pagarse fuera de TEST | Hereda el hueco de CU-11 (F3.S5.M2); L2 lo declara; además la bandera está apagada en producción |
| `PORTAL_SOCIOS_URL` vacía en TEST si nadie la carga en Coolify | enlaces de invitación rotos | L3 hace que identidad no arranque con la URL vacía fuera de local (CA de L3) |
| Consulta sincrónica nucleo → publicidad para autorizar | si publicidad cae, el socio no ve su saldo | Falla cerrado declarado (503) — preferible a mostrar o mover dinero sin saber quién pide (98.2.4) |

## Decisiones y ambigüedades

| # | Decisión o supuesto | Confirma |
|---|---|---|
| A2-1 | Paquete KYB de D11 con los documentos obligatorios como configuración | Legal |
| A2-2 | 72 h de enfriamiento, sin comisión ni mínimo, solo saldo liberado: configuración | Cumplimiento |
| A2-3 | «Versión inicial lista» = socio ACTIVO + al menos una publicación cargada | Pablo |
| A2-4 | Los productos del socio pasan por la moderación existente (CU-112) | Pablo |
| A2-5 | Rol global `ANUNCIANTE` + rol por socio en el vínculo; sin catálogo de roles paralelo | Pablo |
| A2-6 | Segundo factor del retiro = step-up TOTP existente | — |
| A2-7 | 24 términos de sentimiento: catálogo interno PROPUESTO, no oficial | Pablo |
| A2-8 | Solo ADMIN retira | — (D14) |
| A2-9 | Reserva de CU-143…150 y ADR-065 | Mergeadora |
| A2-10 | Protegidos: NIT, razón social, matrícula, domicilio legal, representante legal | Pablo |
| A2-11 | Cribado contra un doble declarado hasta importar los datasets de listas desde su fuente | Cumplimiento |
| A2-12 | Una cuenta bancaria es de un solo negocio (el índice existente lo impone) | Cumplimiento |
| — | Rol de servicio nuevo `SERVICIO_NUCLEO_FINANCIERO` solo para `consultarRepresentacion`; su credencial se aprovisiona en el entorno | Quien opera TEST |
| A2-R1-1 | Reverificar a un socio ACTIVO exige suspenderlo antes, en la misma transacción (la base no admite expediente sin aprobar con socio ACTIVO) | Pablo |
| A2-R1-2 | El step-up al registrar la cuenta del negocio lo exige solo a un usuario del socio; el operador del KYB no | Cumplimiento |
| A2-R1-3 | D14 («ATENCIÓN solo chats») contradice CU-150 (responde reseñas): `DECISION_REQUIRED`, no se tocó | Pablo |
| A2-R1-4 | Los 24 términos PROPUESTOS siguen `activo=true` en mínimos: riesgo aceptado y declarado hasta el OK de A2-7 | Pablo |
| A2-R1-5 | `marcarSugerenciaLeida` sigue sin `Idempotency-Key` («idempotente por estado», como `marcarSugerenciasLeidas` tras R0 #613) | Revisión R1 |
| — | Datos de prueba: todos SINTÉTICOS (socios «Socio sintetico … SRL», NIT `SINT-000n`, correos `ejemplo.invalid`); ningún dato de persona real | — |
