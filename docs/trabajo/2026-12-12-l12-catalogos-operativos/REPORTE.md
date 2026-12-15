# Reporte — L12 Catálogos operativos persistentes

> **AVANCE: 13 / 13 — 100,0 %.**

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l12-catalogos-persistentes-20261212` · PR #951 (base `dev`)
- Peldaño de evidencia alcanzado: **backend `VERIFIED`** (servicio real + PostgreSQL real + reinicio + bitácora consultada),
  **frontend `VERIFIED`** (UI real contra el servicio real, capturas en 3 viewports × 2 temas inspeccionadas). La
  regresión del módulo `auditoria` y los specs del carril están en verde; queda sin correr la regresión E2E completa del
  backoffice y el CI del PR (ver «No cubierto»), por eso no se declara `REGRESSION_VERIFIED`.

## Qué cambió y por qué

Antes, `CatalogosOperativosRepositorio` cargaba `catalogos-operativos.json` en un `ConcurrentHashMap`: cada cambio
desde Sistemas → Catálogos operativos vivía en la memoria del proceso y se perdía al reiniciar, y no se podía crear
nada. Ahora:

- **Esquema** (fuente única: el modelo, regla 97.1): `auditoria.catalogo_operativo` y
  `auditoria.elemento_catalogo_operativo` en `docs/entidades/09_auditoria_reportes.puml`; DDL regenerado con
  `scripts/generar_ddl.py`. Baja lógica = `dado_de_baja_en`; control optimista = `version`; código único por catálogo.
- **Semilla** `infra/seeders/minimos/35-catalogos-operativos.json` (→ `sql/60_semillas/35-…sql`), convertida por script
  del JSON anterior, con procedencia y marcada **catálogo INTERNO**; `ON CONFLICT DO NOTHING` (no pisa lo editado).
  El JSON del servicio se borró: una sola fuente de verdad.
- **Backend** (`servicios/auditoria`): repositorio jOOQ con la precondición en el `UPDATE`; caso de uso transaccional
  que escribe el cambio y su fila en `comun.bitacora_evento` (`CREACION`, `ACTUALIZACION`, `CAMBIO_ESTADO`,
  `ELIMINACION_LOGICA`) en la misma transacción, con JSON serializado (antes se concatenaba el motivo dentro del JSON).
  Contrato: `POST …/elementos` (201), `PUT …/elementos/{id}` (con `version`), `POST …/elementos/{id}/baja`; 409
  `AP-CU130-11` código repetido, `-12` versión vieja, `-13` dado de baja. Permiso `CATALOGO_EDITAR`.
- **Frontend** (`rutas/sistemas/catalogos-operativos/**` + `rutas/sistemas/dominio/catalogos-operativos.ts`): botón
  «Agregar elemento», acciones de fila Editar / Activar-Desactivar / Dar de baja; modal de alta/edición con error por
  campo, sin doble envío, lo escrito se conserva ante el rechazo; el modal de estado existente se parametrizó con `modo`
  para la baja (no se copió).

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Dos tablas nuevas en el modelo y DDL generado | `python3 scripts/generar_ddl.py` + `psql -f sql/aplicar.sql` | PASS — `evidencia/esquema-y-semilla.txt` |
| H1.S1.M2 | Semilla idempotente, 8 catálogos / 27 elementos | semilla dos veces | PASS — 2.ª corrida `INSERT 0 0`, 0 huérfanos, 0 duplicados |
| H1.S2.M1 | Lecturas desde la base | `integrationTest --tests '*CatalogosOperativos*'` | PASS — 6/6 `CatalogosOperativosRepositorioTest` |
| H1.S2.M2 | Cambio de estado persistido y auditado | idem + vivo | PASS — otra instancia lo lee; `vivo-http.txt` |
| H1.S2.M3 | Contrato con alta/edición/baja | `./gradlew generateOpenApiClients --no-parallel --no-build-cache` | PASS — exit 0 |
| H1.S2.M4 | Alta 201, código repetido 409 sin duplicar, `CREACION` | `CatalogosOperativosEscrituraRepositorioTest` + vivo | PASS — 6/6; vivo 201 → 409 |
| H1.S2.M5 | Edición con versión, baja lógica, `ACTUALIZACION`/`ELIMINACION_LOGICA` | idem | PASS |
| H1.S2.M6 | Matriz negativa 401/403 en las tres rutas | `webTest --tests '*CatalogosOperativos*'` + vivo | PASS — 16/16 web; vivo 401 y 403 |
| H1.S3.M1 | Dominio del front | `yarn typecheck` | PASS — exit 0 |
| H1.S3.M2 | Modal de alta/edición | `ng test` del carril | PASS — 19/19 (incluye axe del modal con errores) |
| H1.S3.M3 | Baja y acciones de fila | idem | PASS |
| H1.S3.M4 | ≤200 líneas, tokens, cuatro estados | `python3 scripts/verificar_frontend.py backoffice` | PASS — TODO OK |
| H1.S3.M5 | Capturas claro/oscuro × 3 viewports, revisadas | Playwright contra servicio real | PASS — `evidencia/vivo-ui.txt` |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| — | — | Ninguna microtarea pendiente. Ver «Decisiones y ambigüedades» para lo que requiere confirmación de negocio. |

## Evidencia

- `evidencia/esquema-y-semilla.txt` — `aplicar.sql` exit 0, `\d` de la tabla, semilla dos veces (`INSERT 0 8`/`0 27`,
  luego `INSERT 0 0`/`0 0`), huérfanos 0, duplicados 0, permisos de `svc_auditoria` (SELECT, INSERT, UPDATE).
- `evidencia/deriva.txt` — modelo vs base: 26/26 columnas, ninguna ausente, ninguna nulabilidad divergente; regenerar no deja diff.
- `evidencia/backend-pruebas-dirigidas.txt` — web 9 + 7, integración 6 + 6 + 1, todos en verde (PostgreSQL 16 real, Testcontainers).
- `evidencia/backend-regresion-auditoria.txt`:
  ```text
  $ ./gradlew :servicios:auditoria:test :servicios:auditoria:webTest :servicios:auditoria:integrationTest --no-parallel --continue
  BUILD SUCCESSFUL in 1m 15s
  test 69 · webTest 90 · integrationTest 100 — 0 fallos, 0 errores, 0 omitidos
  ```
- `evidencia/vivo-http.txt` — `auditoria` (bootJar) + PostgreSQL 16 + JWKS local, tokens sintéticos (no pegados):
  ```text
  POST sin token → 401 · POST con solo AUDITORIA_LEER → 403 · POST editor → 201 · POST repetido → 409 AP-CU130-11
  POST inválido → 400 con detalle por campo
  KILL-TEST: kill del proceso, nuevo arranque → GET lista el elemento creado
  PUT version 0 → 200 (version 1) · PUT version 0 otra vez → 409 AP-CU130-12 · PATCH desactivar → 200
  POST baja → 200 · POST baja repetida → 409 AP-CU130-13 · listado: ya no aparece · totalElementos 4
  bitácora: CREACION | ACTUALIZACION | CAMBIO_ESTADO | ELIMINACION_LOGICA (antes/después en JSON)
  ```
- `evidencia/vivo-ui.txt` — UI real: alta desde la pantalla → creado; en las 6 combinaciones el 409 aparece en el campo
  Código; baja real desde la pantalla → `CREACION` + `ELIMINACION_LOGICA` en la bitácora. Consola y red: el único error
  es el 409 esperado. Script reproducible: `evidencia/visual-l12.cjs.txt`.
- `evidencia/frontend.txt` — typecheck, 19/19 specs, eslint, `verificar_frontend.py`.
- Capturas (no versionadas, regla 95.7.1): 42 PNG generadas en `.playwright/backoffice/visual/l12/` y publicadas en una
  galería privada: https://claude.ai/artifact/VoUmqKPaYNbaVSd7zXJuDq (hay que compartirla para que otros la abran).

## No cubierto

- **CI del PR**: no lo vi correr; los gates de CI (lint global, E2E contra Prism, guardias) quedan a confirmar en el PR.
- **E2E de regresión completa del backoffice** (`barrido-3x2` y resto): no se corrió; sólo el flujo L12 dirigido.
- **Despliegue en TEST**: las tablas existen recién cuando `despliegue/aplicar-esquema.sh` aplique `aplicar.sql` + semillas.
  Hasta entonces la pantalla en TEST da error al listar (el JSON en memoria ya no existe).
- **400 del servidor con detalle por campo**: el front valida con las mismas reglas antes de enviar; si igual llega un
  400, se muestra un mensaje general accionable, no por campo, porque el interceptor común (`nucleo/errores.interceptor.ts`,
  fuera del carril) descarta `detalle`.
- **Rollback de la transacción si falla la bitácora**: no se forzó el fallo; la atomicidad depende de `@Transactional`.
- `atributos` del elemento: se lee y se conserva, pero no se edita desde la pantalla.
- Prueba con Kafka y con el lector de revocaciones encendido: la corrida en vivo usó `aportaya.revocacion.lector.habilitado=false`.

## Desvíos del plan

- Códigos de error bajo CU-130 (no existe un CU de catálogos operativos).
- Se borró `catalogos-operativos.json` del servicio (dos fuentes de verdad era el riesgo).
- `sinBaseNiActor` se retiró: probaba la mutación en memoria sin base, comportamiento eliminado. La prueba de paginación
  de bitácora se movió intacta a `BitacoraPaginacionRepositorioTest`. La aserción «no hay Editar» de
  `…detalle.estado.spec.ts` se cambió por «hay Editar y Dar de baja, no hay Eliminar», porque el requisito cambió.
- Las dos clases de integración nuevas se nombraron `*RepositorioTest` para que entren en `integrationTest`.

## Riesgos residuales

- Archivos compartidos tocados con cambio mínimo: `AuditoriaController.java` (L6/L7 también usan `auditoria`),
  `auditoria.yaml`, `09_auditoria_reportes.puml`, y los generados `sql/20_claves|30_indices/09_…`, `sql/15_infra/nulabilidad.sql`,
  `sql/aplicar.sql`, `sql/60_semillas/sembrar.sql` y `24-metadata-comentarios.sql`, `scripts/metadata_enriquecida.json`,
  `infra/seeders/minimos/manifiesto.json`. Si otro carril los cambia, el conflicto se resuelve **regenerando**, no a mano.
- `PATCH` de estado no pide `version` (contrato anterior): dos cambios de estado simultáneos ganan por último en llegar.
- El `ResponseStatusException` 422 anterior de este controlador no tenía manejador; ahora la validación la hace el contrato (400).

## Decisiones y ambigüedades

1. **Baja lógica ≠ desactivar** (confirmar con Pablo): la baja saca el elemento del listado y lo cierra para siempre; su
   código no se puede reusar. Desactivar es reversible.
2. **Bases normativas sin procedencia** (confirmar con Cumplimiento): la semilla copia del JSON anterior textos como
   «Circular ASFI/123/2025» sin verificar; quedan marcadas `origen = INTERNO` y con la advertencia en `procedencia`.
3. **Códigos de error AP-CU130-11/12/13** (confirmar con Pablo si catálogos operativos merece un CU propio).
4. **Alta/baja de catálogos completos** (cabeceras) quedó fuera: sólo se administran elementos.
5. Un plan anterior (`docs/trabajo/2026-11-21-plan-correcciones/anexos/ANEXO-L5…`) proponía leer estos datos por API de
   los servicios dueños; la decisión vigente del dueño es persistirlos en `auditoria`.

## Procesos al cerrar

Nada corriendo: servicio, JWKS, `ng serve`, Prism y el contenedor `pg-l12` detenidos y borrados.
