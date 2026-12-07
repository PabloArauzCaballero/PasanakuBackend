> **AVANCE: 52 / 55 — 94,5 %.**

# Reporte — Ola 3 del marketplace: chat cliente ↔ socio (orquestadora)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Lotes: [LOTES-OLA-3.md](./LOTES-OLA-3.md)
- Rama: `claude/marketplace-ola3-plan` (desde `origin/claude/marketplace-ola1-plan`, porque #613 no está mergeado) · PR #619 a `dev`, sin merge
- Peldaño de evidencia alcanzado: **H3.S0 (orquestadora) en `TESTED`** — esquema aplicado e invariantes probadas en
  PostgreSQL 16 real, esqueleto compilado y arrancado con pruebas dirigidas en verde. La CI del PR se registra en
  H3.S0.M9. Las subtareas H3.S1–H3.S5 (lotes) están en `UNKNOWN`: no se empezaron.
- **Arreglos R0 (H3.S6, 2026-12-05):** veredicto R0 FAIL sobre `3fd76d94c` → H-1…H-9 aplicados en commits propios
  (`6f6fd61c2` merge de `dev`, `bffd7d8d9`, `e9eff6ecd`, `017ff5424`, `087ee236c`); esquema e invariantes en `VERIFIED`
  contra PostgreSQL 16 real (72 PASS / 0 FAIL, 18/18 mutantes muertos); servicio y contratos en `TESTED`; H-7 es
  documental (lo ejercita L2). CI de GitHub sobre `3d9511d4e`: 14 success / 5 skipped / 0 rojos (un intermitente preexistente de `nucleo-financiero` clasificado y re-ejecutado).
- **Arreglos R1 (H3.S7, 2026-12-05):** veredicto R1 FAIL sobre `03e2c98cc` (N-1 MEDIA bloqueante, N-2…N-4 BAJA).
  Merge de `origin/dev` (#613 y #609) en `051cdcbc1`; N-1 `75d8a3736`, N-2 `40a67a427`, N-3 `4b2eb0544`, N-4 `caf564d59`.
  Esquema e invariantes R-CHT-01/07 en `VERIFIED` contra PostgreSQL 16 real (dos conexiones reales para la carrera;
  81 PASS / 0 FAIL; M19–M21 muertos); servicio y contratos en `TESTED`. N-4 es documental (lo ejecuta L1).
- **Plan al día (2026-12-06):** H3.S1, S3 y S4 reflejan los PR mergeados a `dev` (#638 L1, #640 L3, #633 L4) con la evidencia de cada línea; H3.S2 sigue TODO porque su PR #642 (L2) está abierto. L3 y L4 se verificaron contra dobles declarados (regla 65), no contra TEST ni Firebase real: peldaño de esas áreas `TESTED`, no `VERIFIED`. Antes/después de `plan_status.py` en `evidencia/plan-al-dia.txt`.
- **Plan al día v2 (2026-12-06):** #642 (L2) está mergeado a `dev` (`gh api …/pulls/642 --jq .merged` → `true`). H3.S2.M1–M7 pasan a `HECHO` con la evidencia literal de `L2/evidencia/` (cada ruta verificada con `git cat-file -e origin/dev:<ruta>`); H3.S2 queda `HECHO` (regla 20 §6.4). H3.S2.M7 es `HECHO` contra el doble declarado de `ProveedorDePush`, no contra FCM/APNs reales: la entrega real vive en H3.S5.M1. El avance sube de 44/55 a 51/55 (`evidencia/plan-al-dia-v2.txt`). Peldaño de L2: `VERIFIED` contra dobles declarados (socket, Kafka, PostgreSQL y Kong reales), no `REGRESSION_VERIFIED`: la CI del head de #642 (H3.S2.R11) y la purga de `boleto_tiempo_real` (H3.S2.R9b, `DECISION_REQUIRED`) siguen abiertas en el plan de L2.
- Cálculo del avance: `python3 .claude/hooks/plan_status.py --path …/OLA-3/PLAN.md` → `evidencia/h3-avance.txt`.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S0.M1 | ADR-070 (servicio, justificación 98.7) y ADR-071 (protocolo WebSocket), indexados en `_Arquitectura.md` | `python3 -I scripts/verificar_boveda.py` | PASS, 0 fallas · `evidencia/h3-verificar-boveda.txt` |
| H3.S0.M2 | CU-151…158 con 13 secciones, ≥ 4 flujos alternativos, errores correlativos y ≥ 3 escenarios gherkin; índice (129 CU) | `python3 -I scripts/verificar_boveda.py` | PASS, 0 fallas · `evidencia/h3-verificar-boveda.txt` |
| H3.S0.M3 | Modelo `17_conversaciones.{puml,md}` (12 tablas), `modelo.py` (módulo 17, esquema, prefijo, FK, append-only), R-CHT-01…05 en `Restricciones.md`, DDL regenerado | `python3 scripts/generar_ddl.py && git diff --exit-code -- sql/ scripts/ despliegue/` | PASS, «Sin pendientes», EXIT=0 sin diff · `evidencia/h3-deriva.txt` |
| H3.S0.M4 | Esquema aplicado en PostgreSQL 16 real; R-CHT y unicidades en tres niveles | `psql -f aplicar.sql` · `psql -f evidencia/h3-invariantes.sql` | PASS, EXIT=0 · 44 PASS / 0 FAIL · `evidencia/h3-esquema-aplicar.txt`, `evidencia/h3-invariantes-resultado.txt` |
| H3.S0.M5 | Contrato `conversaciones.yaml` 0.1.0 (27 operaciones, códigos de error en el encabezado) y `protocolo/tiempo-real-v1.md`; interfaz de servidor generada | `./gradlew :servicios:conversaciones:compileJava` | PASS, EXIT=0 · `evidencia/h3-esqueleto-gradle.txt` |
| H3.S0.M6 | Esqueleto `servicios/conversaciones` por `nuevo_servicio.py`: puertos congelados, cinco `Rutas*` 501 con `@Permiso`, controlador; pruebas de esqueleto por lote | `./gradlew :servicios:conversaciones:spotlessCheck test webTest integrationTest testBarrido` | PASS: ArquitecturaTest 5/5, SeguridadWebTest 6/6, EsqueletoWebTest 48/48, EsqueletoDeTiempoRealWebTest 6/6, ArranqueTest 2/2 (arranca, sondas 200 UP), BarridoTest 2/2 · `evidencia/h3-esqueleto-gradle.txt`, `evidencia/h3-esqueleto-arranque.txt` |
| H3.S0.M7 | Cableado generado: Kong (16 servicios), compose de Coolify, catálogo de operaciones y de datos, postman, inventario, metadata, carriles; permiso `CONVERSACIONES_MODERAR` sembrado | `generar_gateway.py --verificar`, `test_generar_gateway.py`, `verificar_limites_compose.py`, `inventario_endpoints.py --check`, `verificar_carriles.py`, `verificar_pruebas_web.py`, `verificar_seguridad.py` | PASS, todos EXIT=0 · `evidencia/h3-cableado-kong-compose.txt`, `evidencia/h3-cableado-catalogos.txt`, `evidencia/h3-gates-ci-locales.txt` |
| H3.S0.M8 | `LOTES-OLA-3.md`: L1–L4 con archivos exactos, contratos entre lotes (puertos y eventos), CA, DoD y prompt completo | script de «Verificación de disjunción» | PASS: `{'L1': 36, 'L2': 25, 'L3': 19, 'L4': 4} repetidos: {} … cruce con la Ola 1: []` · `evidencia/h3-s0-m8-disjuncion.txt` |

| H3.S6.M1 | H-1: `origin/dev` (con `kyc`, módulo 16) mergeado sin rebase; 28 conflictos: fuentes por unión, generados regenerados; `PREFIJOS`/matriz a 17 | generadores + `:plataforma:comun-pruebas:contractTest` | PASS, EXIT=0 sin diff; contractTest 22/22 · `evidencia/r0-arreglos-h1-merge.txt`, `evidencia/r0-arreglos-regresion.txt` |
| H3.S6.M2 | H-2: CU-150…157 → CU-151…158 y `AP-CU15n-xx` +1 (la Ola 2 conserva CU-143…150) | `git grep -nE "CU-?150\|AP-CU150"` · `verificar_boveda/criterios/narrativas` | PASS: sólo quedan el texto de la decisión y dos notas de evidencia; verificadores EXIT=0 · `evidencia/r0-arreglos-h2-renumeracion.txt` |
| H3.S6.M3 | H-3: `./--verificar` y `errores-reglas.properties` fuera del repo | `git ls-files \| grep -c "^--\|^errores-reglas"` | PASS → 0 · `evidencia/r0-arreglos-h3-h4-h9.txt` |
| H3.S6.M4 | H-4: ADR-071 y PLAN con los códigos del contrato (`AP-CU152-01/03/04/05`) | `git grep -n "AP-CU152-0"` | PASS · `evidencia/r0-arreglos-h3-h4-h9.txt` |
| H3.S6.M5 | H-5: purga sólo con `retener_hasta` vencido y sin denuncia `ABIERTA`; `ck_mensaje_chat_retencion` | `psql -f h3-invariantes.sql` + mutantes M12–M14 | PASS: 72/0; 3 mutantes muertos · `evidencia/r0-arreglos-h5-h6-h8-invariantes.txt` |
| H3.S6.M6 | H-6: R-CHT-06, conversación sólo en carpeta del mismo socio; carpeta no cambia de socio | ídem + M15–M16 | PASS · ídem |
| H3.S6.M7 | H-7: autorización por conversación en cada marco y evento; `AP-RT-02` con `escribiendo`; cierre 4403; CA en H3.S2.M2 | `verificar_boveda.py`, `verificar_seguridad.py` | PASS (documental; runtime en L2) · `evidencia/r0-arreglos-h7-autorizacion-marcos.txt` |
| H3.S6.M8 | H-8: R-CHT-07, boleto de un uso y vigencia ≤ 5 min | `psql -f h3-invariantes.sql` + M17–M18 | PASS · `evidencia/r0-arreglos-h5-h6-h8-invariantes.txt` |
| H3.S6.M9 | H-9: ADR-070/071 `estado: propuesta` | `verificar_boveda.py` (y mutante `borrador` → FALLA) | PASS · `evidencia/r0-arreglos-h3-h4-h9.txt` |

| H3.S6.M10 | Regresión local del servicio, contratos y verificadores; CI del head R0 sin rojos atribuibles; aviso a L1–L4 | `./gradlew :servicios:conversaciones:test webTest integrationTest` · `contractTest` · check-runs | PASS: 5/5 · 60/60 · 2/2 · 22/22; CI 14 success / 0 rojos · `evidencia/r0-arreglos-regresion.txt`, `evidencia/r0-arreglos-ci.txt`, `evidencia/r0-arreglos-avisos-lotes.txt` |
| H3.S0.M9 | PR #619 contra `dev`, MERGEABLE, CI sin rojos atribuibles | check-runs del head | PASS · `evidencia/r0-arreglos-ci.txt` |
| H3.S2.M1 | Boleto de tiempo real (hash, un uso, 60 s): reusado → cierre 4401 | `:servicios:conversaciones:integrationTest --tests '*CU153Boleto*'` | PASS, PR #642 · `L2/evidencia/H3.S2.M1.txt` |
| H3.S2.M2 | Manejador WebSocket `aportaya.chat.v1` (marco inválido, > 64 KB, ajeno → `AP-RT-02`) | `integrationTest --tests '*CU153Socket*'` + `webTest` | PASS, PR #642 · `L2/evidencia/H3.S2.M2.txt` |
| H3.S2.M3 | Reanudación por versión: 100 aplicados, 0 perdidos, 0 duplicados | `integrationTest --tests '*CU153Reanudacion*'` | PASS, PR #642 · `L2/evidencia/H3.S2.M3.txt` |
| H3.S2.M4 | Fan-out entre réplicas por Kafka real; Kafka pausado → se guarda y la reanudación completa | `integrationTest --tests '*CU153DosReplicas*'` | PASS, PR #642 · `L2/evidencia/H3.S2.M4.txt` |
| H3.S2.M5 | Entregado/visto con preferencia selectiva | `integrationTest --tests '*CU153Lectura*'` + `webTest` | PASS, PR #642 · `L2/evidencia/H3.S2.M5.txt` |
| H3.S2.M6 | Ruta WebSocket en Kong sin `jwt` de borde; upgrade 101 y 429 por límite | `python3 scripts/test_generar_gateway.py` + humo contra Kong en docker | PASS, PR #642 · `L2/evidencia/H3.S2.M6.txt` |
| H3.S2.M7 | Push: consumidor + puerto `ProveedorDePush`; silenciada → ninguno; token inválido → marcado, sin reintento infinito (contra el doble declarado, no FCM/APNs reales) | `./gradlew :servicios:notificaciones:test webTest integrationTest` | PASS, PR #642 · `L2/evidencia/H3.S2.M7.txt` |

| H3.S7.M0 | Merge de `origin/dev` (#613, #609); conflictos de prosa solo de cifras (se conserva 387 tablas), generados regenerados | `generar_ddl`·`inyectar_metadata`·`catalogo_de_datos --escribir` · `verificar_boveda.py` | PASS, EXIT=0, `git status` limpio · `evidencia/r1-arreglos-merge.txt` |
| H3.S7.M1 | N-1: `tg_denuncia_mensaje_bloquea_purga` (FOR UPDATE sobre el mensaje) serializa la denuncia con la purga | `bash evidencia/r1-n1-carrera-purga-denuncia.sh` (dos conexiones) y `MUTANTE=1` | PASS en los dos órdenes; mutante → FAIL en los dos (`purgado=true denuncias_abiertas=1`) · `evidencia/r1-arreglos-n1-carrera.txt` |
| H3.S7.M2 | N-2: el boleto no se consume vencido ni se emite con fecha futura (margen 5 s) | `psql -f h3-invariantes.sql` · `r1-mutantes.py` | PASS 81/0; M19, M20, M21 muertos · `evidencia/r1-arreglos-n2-boleto.txt` |
| H3.S7.M3 | N-3: salida literal restaurada en `h3-cableado-catalogos.txt` y `h3-gates-ci-locales.txt` | `diff <(git show 3fd76d94c:…) <(tail -n +2 …)` | PASS: IDENTICO · `evidencia/r1-arreglos-n3-evidencia-literal.txt` |
| H3.S7.M4 | N-4: multipart 10 MB / 11 MB y caso 10 MB + 1 B → 422 en LOTES L1 y DoD de H3.S1.M3 | `grep -n max-file-size LOTES-OLA-3.md PLAN.md` | PASS · `evidencia/r1-arreglos-n4-multipart.txt` |

| H3.S7.M5 | Regresión local del servicio, contratos, verificadores y generadores; CI del head R1 sin rojos | `:servicios:conversaciones:test webTest integrationTest` · `contractTest` · check-runs | PASS: 5/5 · 60/60 · 2/2 · 22/22; humo 0 FALLA en base nueva; CI `0e8f38a1a` 14 success / 5 skipped / 0 rojos · `evidencia/r1-arreglos-regresion.txt`, `evidencia/r1-arreglos-ci.txt` |
## A medias

### H3.S1.M3 — Adjuntos en MinIO (L1, PR #638)
- Qué anda: tipo real por contenido, topes exactos, `.exe` como `.jpg` → 422 `AP-CU152-03`, multipart 10/11 MB, URL temporal con `registro_acceso_datos` — contra `AlmacenDeEnsayo` (doble en tres niveles). Evidencia: `L1/evidencia/L1.M3-adjuntos.txt`, `L1/evidencia/L1.R0.M1-multipart.txt`.
- Qué no anda: no se ejercitó MinIO real; `AlmacenS3Adaptador` con ámbito CHAT sin probar.
- Qué falta exactamente: `integrationTest` con MinIO (Testcontainers) para los tres tamaños del DoD; las imágenes de MinIO estaban bloqueadas en el entorno de L1 (L1-A5).
- Dónde quedó: mergeado en `dev` por #638; compila y los tests dirigidos contra el doble pasan.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S5.M1 | BLOQUEADO — `DECISION_REQUIRED` | El proyecto Firebase de Pablo ya existe (`pasanaku-4ca43`), la app tiene Firebase en el PR #685 y el alta del token del dispositivo se está haciendo. Sigue bloqueado hasta que Pablo entregue la clave APNs y la cuenta de servicio. Mientras tanto el push corre contra el doble declarado de L2 (regla 65) |
| H3.S5.M2 | HECHO | Pantalla de moderación de denuncias en el backoffice: PR #691 mergeado en dev (11bd773df); reporte `docs/trabajo/2026-12-06-moderacion-backoffice/REPORTE.md` (11 / 11) |
| H3.S5.M3 | TODO | TestFlight de la Ola 3, después de L1–L4 en TEST |

## Evidencia (arreglos R0)

```text
$ git merge --no-commit origin/dev            → 28 CONFLICT; resueltos (fuentes por unión, generados regenerados)
$ python3 scripts/generar_ddl.py               → sql/ generado: 387 tablas · 772 claves foráneas · 909 índices · 616 CHECK · Sin pendientes
$ python3 -I scripts/verificar_boveda.py       → TODO OK · 129 CU · 387 tablas · 349 entidades · 218 restricciones · 64 ADR
$ psql -f evidencia/h3-invariantes.sql         →  pass | fail  =  72 | 0
$ python3 mutantes.py (M1–M18)                 → mutantes vivos: 0 de 18
$ ./gradlew :servicios:conversaciones:spotlessCheck test webTest  → BUILD SUCCESSFUL · 5/5 · 6+48+6 = 60/60
$ ./gradlew :servicios:conversaciones:integrationTest :plataforma:comun-pruebas:contractTest → BUILD SUCCESSFUL · ArranqueTest 2/2 · contractTest 22/22
$ python3 -I scripts/verificar_criterios.py / verificar_narrativas.py → EXIT=0 / EXIT=0
```

Índice R0: `r0-arreglos-h1-merge.txt` · `r0-arreglos-h2-renumeracion.txt` · `r0-arreglos-h3-h4-h9.txt` ·
`r0-arreglos-h5-h6-h8-invariantes.txt` · `r0-arreglos-h7-autorizacion-marcos.txt` · `r0-arreglos-regresion.txt` ·
`r0-arreglos-ci.txt` · `r0-arreglos-avisos-lotes.txt`.

## Evidencia (orquestadora)

```text
$ python3 scripts/generar_ddl.py && git diff --exit-code -- sql/ scripts/ despliegue/   # 2.a corrida
sql/ generado: 386 tablas · 776 claves foráneas · 908 índices · 616 CHECK
Sin pendientes a nivel de datos.
EXIT=0

$ psql … -f aplicar.sql   # PostgreSQL 16 real
EXIT=0

$ psql … -f evidencia/h3-invariantes.sql   # datos sintéticos, ROLLBACK
 pass | fail
   44 |    0

$ ./gradlew :servicios:conversaciones:spotlessApply :servicios:conversaciones:spotlessCheck :servicios:conversaciones:test :servicios:conversaciones:webTest :servicios:conversaciones:testBarrido --no-daemon
BUILD SUCCESSFUL in 29s
bo.aportaya.conversaciones.ArquitecturaTest tests 5 f 0 e 0 s 0
bo.aportaya.conversaciones.web.SeguridadWebTest tests 6 f 0 e 0 s 0
bo.aportaya.conversaciones.web.EsqueletoWebTest tests 48 f 0 e 0 s 0
bo.aportaya.conversaciones.web.EsqueletoDeTiempoRealWebTest tests 6 f 0 e 0 s 0
bo.aportaya.conversaciones.BarridoTest tests 2 f 0 e 0 s 0

$ ./gradlew :servicios:conversaciones:integrationTest :servicios:conversaciones:testBarrido --no-daemon
BUILD SUCCESSFUL in 41s
bo.aportaya.conversaciones.ArranqueTest tests 2 f 0 e 0 s 0

$ python3 -I scripts/verificar_boveda.py
TODO OK
EXIT=0
```

Índice de `evidencia/`: `h3-esquema-aplicar.txt` · `h3-invariantes.sql` · `h3-invariantes-resultado.txt` · `h3-deriva.txt` ·
`h3-verificar-boveda.txt` · `h3-esqueleto-gradle.txt` · `h3-esqueleto-arranque.txt` · `h3-cableado-kong-compose.txt` ·
`h3-cableado-catalogos.txt` · `h3-gates-ci-locales.txt` · `h3-s0-m8-disjuncion.txt` · `h3-avance.txt`.

## Evidencia (arreglos R1)

```text
$ bash evidencia/r1-n1-carrera-purga-denuncia.sh
PASS orden 1 (purga primero, denuncia en paralelo) → purgado=true denuncias_abiertas=0
PASS orden 2 (denuncia primero, purga en paralelo) → purgado=false denuncias_abiertas=1
EXIT=0
$ MUTANTE=1 bash evidencia/r1-n1-carrera-purga-denuncia.sh
FAIL orden 1 (purga primero, denuncia en paralelo) → purgado=true denuncias_abiertas=1 (evidencia de una disputa abierta purgada)
FAIL orden 2 (denuncia primero, purga en paralelo) → purgado=true denuncias_abiertas=1 (evidencia de una disputa abierta purgada)
EXIT=1
$ python3 -I evidencia/r1-mutantes.py …
M19 boleto: consumo sin mirar vence_en: pass|fail = 80|1 → MUERTO
M20 boleto: sin tg_boleto_tiempo_real_emision: pass|fail = 79|2 → MUERTO
M21 denuncia: sin tg_denuncia_mensaje_bloquea_purga: pass|fail = 80|1 → MUERTO
```
Índice: `r1-arreglos-merge.txt` · `r1-arreglos-n1-carrera.txt` · `r1-arreglos-n2-boleto.txt` ·
`r1-arreglos-n3-evidencia-literal.txt` · `r1-arreglos-n4-multipart.txt` · `r1-arreglos-regresion.txt` · `r1-arreglos-ci.txt`.

## Evidencia (arreglos R2)

- **R2 H-1 (MEDIA, bloqueante):** `tg_denuncia_mensaje_bloquea_purga` ahora es `BEFORE INSERT OR UPDATE`. El UPDATE rechaza cambiar mensaje, denunciante o motivo y reabrir una denuncia resuelta (la purga confía en que una ABIERTA solo nace por INSERT). Sin camino de reapertura no queda la versión concurrente del hallazgo. Fuente `docs/Restricciones.md`, regenerado con `generar_ddl`. Evidencia: `evidencia/r2-arreglos-h1-denuncia-update.txt` (88 PASS / 0 FAIL; M21–M24 muertos; carrera de dos conexiones PASS con el trigger y FAIL con `MUTANTE=1`).

## No cubierto

- El esqueleto no tiene comportamiento: ninguna regla de negocio del chat está implementada ni probada de punta a punta.
- Las R-CHT se probaron con SQL directo como `pasanaku` (dueño), no a través del servicio con `svc_conversaciones`;
  los permisos del rol sí se comprobaron (`has_table_privilege`), su uso real lo ejercita L1.
- El arranque se probó en el `ArranqueTest` (Spring Boot real en puerto aleatorio, sondas por HTTP), no en el compose
  ni detrás de Kong. La ruta de Kong del WebSocket todavía no existe (lote L2).
- Los ejemplos del simulado de `conversaciones` no se generaron (el script necesita `yarn install` con Yarn 4 por
  corepack); quedan en la lista de L3. La CI no los exige.
- `registrar_esquemas.py extraer --verificar` da 3 derivas de `nucleo_financiero`: **preexistentes** (las mismas en
  `origin/claude/marketplace-ola1-plan`), fuera de alcance. Conversaciones todavía no emite eventos.

- **R0:** H-7 no tiene superficie ejecutable en este PR (esqueleto 501); queda verificado sólo como texto de contrato.
  El comportamiento («miembro desactivado → 0 eventos», 4403) lo tiene que demostrar L2.
- **R0:** las invariantes nuevas se probaron como `pasanaku` (dueño), igual que las anteriores; el trabajo de retención
  real (L1) todavía no existe para ejercitarlas por el servicio.
- **R0:** los lotes L1–L4 no tienen PR abierto: el aviso de renumeración y contratos se dejó como comentario en el commit
  de cabeza de cada rama, no en un PR.

- **R1:** la prueba de carrera N-1 corre con `psql` como superusuario, no con el rol `svc_conversaciones` ni a través del servicio
  (el servicio es esqueleto 501; el endpoint de denuncia es de L1). El `FOR UPDATE` exige `UPDATE` sobre `mensaje_chat`, que
  `svc_conversaciones` tiene; no se ejercitó con ese rol.
- **R1:** el candado `blocker_gate` señala `H9.S1.M5` de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md` (BLOQUEADO). Es un trabajo ajeno que entró con el merge de `dev` (`ce8de62fe`); está fuera del alcance de este lote y no se tocó.
- **R1:** N-4 no se ejecutó: `application.yml` es del lote L1; quedó el pedido exacto en LOTES y en el DoD de H3.S1.M3.
- **R1:** `prueba_humo.sql` no es re-ejecutable sobre la misma base (27 `duplicate key` en una segunda corrida); se
  verificó sobre una base nueva (0 FALLA). Preexistente, no se tocó.

## Desvíos del plan

- **R0 · subtarea `H3.S6` (no `H3.S0R`):** `plan_status.py` sólo cuenta IDs `H<n>.S<n>.M<n>`.
- **R0 · H-6 con trigger (R-CHT-06) y no con FK compuesta:** `generar_ddl.py` no emite FK compuestas; el veredicto
  admite las dos vías. El trigger también impide que una carpeta cambie de socio.
- **R0 · H-9:** `verificar_boveda.py` sólo aceptaba `aceptada|rechazada|superada`; se agregó `propuesta` (y a la
  plantilla de `decisiones-adr`). Probado en tres niveles (propuesta OK, aceptada OK, `borrador` FALLA).
- **R0 · evidencias viejas renumeradas:** `h3-cableado-catalogos.txt` y `h3-gates-ci-locales.txt` llevan una nota al
  principio que declara que sus números de CU se cambiaron después de la corrida; el resto es literal.
- **R0 · datos del script de invariantes:** los teléfonos sintéticos pasaron a `+5917009990x` (los `+5917000000x` ya
  los usan semillas de `dev`) y cinco casos de unicidad/contenido usan `retener_hasta = now() + 730 días` para no
  chocar con el nuevo `ck_mensaje_chat_retencion` antes que con el control que prueban (TEST_BUG, sin debilitar).
- **R0 · cifras:** 387 tablas y 218 restricciones en README, planes y `docs/Seguridad.md` (lo exigen los verificadores).

- **Prefijo de restricciones `R-CHT` en vez de `R-CON`:** `R-CON` ya existía (Consumidor financiero). Se corrigió en el
  modelo, la ficha, el PLAN y `Restricciones.md` antes del primer commit.
- **Permiso `CONVERSACIONES_MODERAR`** (no `MODERAR_CONVERSACIONES`): sigue el patrón de `PUBLICIDAD_MODERAR`.
- **Esqueleto web partido en dos archivos** (`EsqueletoWebTest` de L1 y `EsqueletoDeTiempoRealWebTest` de L2) para
  que ningún archivo de prueba sea de dos lotes.
- **Configuración de los servicios dueños** con el patrón existente `aportaya.servicios.publicidad` (`URL_PUBLICIDAD`),
  no un bloque propio.
- **Cifras de la bóveda actualizadas** en `README.md`, `docs/Seguridad.md` y nueve planes (tablas, CU, restricciones,
  ADR), porque `verificar_boveda.py` y `verificar_seguridad.py` las controlan.

## Riesgos residuales

- **Choque de generados con #596 (`kyc`):** resuelto en R0 (merge de `dev`, 17 servicios). Vuelve a pasar con cada
  PR que mergee a `dev` antes que este (#613 de la Ola 1 incluido): regenerar, nunca a mano.
- **Intermitente preexistente `CU11ServidorRealTest.rechazoDelProveedor`** (`nucleo-financiero`): el simulador respondió
  `OPERACION_NO_ENCONTRADA` 404 al resolver una orden recién despachada (carrera despacho→simulador). No es de este PR; en
  local pasa 3/3 y en `dev` está verde. Queda para el dueño de `nucleo-financiero` (regla 80.5.3: sin reintentos para taparlo).
- **Ola 2 (#620) y la numeración:** si la Ola 2 usa algún CU ≥ 151 antes de mergear, vuelve a chocar; hoy reserva
  CU-143…150.
- **Lotes L1–L4 ya arrancados sobre el head viejo:** tienen que mergear esta rama y renumerar lo propio (aviso dejado).
- **Contrato de miembros del socio (Ola 2) inexistente:** la autorización del lado del socio corre contra un doble;
  hasta que la Ola 2 publique el evento de miembros con rol y versión, la bandeja del socio no puede declararse verificada.
- **Tokens de dispositivo:** viven en `identidad.dispositivo`; `notificaciones` no puede leerlos (98.1.1). L2 tiene que
  resolver el contrato o dejarlo como brecha.
- **Teselas de OpenStreetMap:** la política de uso del servidor público no admite tráfico intenso; si el chat crece,
  hace falta un proveedor de teselas con ADR.
- **PR sobre la rama de #613:** el diff contra `dev` incluye los commits de la Ola 1 hasta que #613 se mergee.

- **R2 H-2 (BAJA, deuda):** `scripts/modelo.py` (763→776 líneas), `scripts/inyectar_metadata.py` (355→361) y `scripts/nuevo_servicio.py` (564→565) ya pasaban de 300 líneas en `dev`; este PR las hace crecer por el alta de registro del servicio. Partirlos queda fuera de alcance.

## Decisiones y ambigüedades

| # | Decisión o supuesto | Confirma |
|---|---|---|
| Reservas | Módulo 17, CU-151…159, ADR-070/071, prefijo `R-CHT` (para no chocar con `kyc` y la Ola 2) | Pablo / orquestadora Ola 2 |
| C1 | Atienden chats ADMIN y ATENCIÓN; VENTAS no | Pablo / Ola 2 |
| C2 | Carpetas del socio, compartidas por su equipo | Pablo |
| C3 | Visto apagado recíproco | Pablo |
| C4 | Push sin texto ni nombre | Pablo / legal |
| C5 | Retención 730 días y ventana de borrado `PT1H` como configuración | Legal |
| C6 | Moderación por `MODERADOR_CONTENIDO` con `CONVERSACIONES_MODERAR`, viendo solo el mensaje y su contexto | Pablo / cumplimiento |
| C7 | Nombre visible = nombre de pila + inicial | Pablo / identidad |
| C8 | 30 mensajes y 10 adjuntos por minuto | Pablo |
| C9 | Imagen JPEG/PNG/WebP ≤ 10 MB; audio M4A/AAC/Ogg ≤ 5 MB y ≤ 5 min | Pablo |
| C10 | Mapa con teselas OSM y atribución; ubicación `DECIMAL(8,5)` | Pablo |
| ADR | ADR-070 y ADR-071 quedan en `propuesta` hasta la confirmación de Pablo (R0 H-9, decisión de la coordinadora) | Pablo |
| R0-H2 | La Ola 2 conserva CU-143…150; la Ola 3 pasa a CU-151…158 (decisión de la coordinadora) | Coordinadora / Pablo |
| R0-H5 | La retención sigue siendo configuración (C5): la base no fija los 730 días, exige que la purga respete el `retener_hasta` que se grabó al enviar y que no haya denuncia abierta | Legal |
| R1-A1 | La denuncia sobre un mensaje **ya purgado** se rechaza (`R-CHT-01 … ya fue purgado y no admite denuncia`), porque no queda evidencia que revisar. Si Pablo prefiere aceptarla sin evidencia, alcanza con quitar el `RAISE` de `fn_cht_denuncia_bloquea_purga` y dejar el `FOR UPDATE`. L1 debe mapear ese rechazo a un 409/422 del contrato (hoy no hay código; brecha para el PR de contrato) | Pablo |
| R1-N2 | Margen de reloj de 5 s para `emitido_en` del boleto (propuesta del veredicto R1) | Pablo / L2 |
