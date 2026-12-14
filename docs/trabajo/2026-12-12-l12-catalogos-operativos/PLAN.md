# Plan — L12 Catálogos operativos persistentes

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend · Rama: `claude/l12-catalogos-persistentes-20261212` · Base: `dev`
- Resultado observable: en Backoffice → Sistemas → Catálogos operativos → ficha de un catálogo, una persona con
  `CATALOGO_EDITAR` puede **agregar**, **editar**, **activar/desactivar** y **dar de baja (lógica)** un elemento; el
  cambio sobrevive a un reinicio del servicio `auditoria` y queda en `comun.bitacora_evento`.
- Kill-test: crear un elemento, reiniciar `auditoria`, volver a listar → si no aparece, no está hecho.

## Descubrimiento (hechos)
- Backend: `servicios/auditoria/.../infraestructura/CatalogosOperativosRepositorio.java` carga
  `resources/catalogo/catalogos-operativos.json` en `ConcurrentHashMap`; el PATCH de estado muta memoria y sólo
  escribe la bitácora. Todo cambio se pierde al reiniciar.
- Esquema: dirigido por modelo (`docs/entidades/*.puml` → `scripts/generar_ddl.py` → `sql/`), aplicado por
  `despliegue/aplicar-esquema.sh` (no hay Flyway). Ésa es la "migración" del servicio (regla 97.1).
- Acceso a datos: jOOQ con `DSL.field` por nombre (sin clases generadas), igual que `BitacoraRepositorio`.
- Bitácora: `ck_bitacora_evento_accion` admite `CREACION`, `ACTUALIZACION`, `CAMBIO_ESTADO`, `ELIMINACION_LOGICA`.
- Contrato: `servicios/auditoria/src/main/resources/openapi/auditoria.yaml`, rutas `/auditoria/catalogos/**`,
  interfaz generada `AuditoriaApi` (implementada en `AuditoriaController`, compartido con otros carriles).
- Front: `apps/backoffice/src/app/rutas/sistemas/catalogos-operativos/**` y `rutas/sistemas/dominio/catalogos-operativos.ts`.

## Alcance
- IN: tablas `auditoria.catalogo_operativo` y `auditoria.elemento_catalogo_operativo` (modelo + DDL generado),
  semilla idempotente desde el JSON actual, repositorio jOOQ, operaciones crear/editar/baja en el contrato,
  pantalla de detalle con alta/edición/baja, pruebas.
- OUT: alta/baja de **catálogos** (cabeceras) desde la pantalla; otros carriles (L6 incidentes/despliegues/respaldos,
  L7); `configuracion/*`; `sistemas/textos.ts` (los textos nuevos van en un archivo del carril).
- Ambigüedades registradas:
  1. "Baja lógica" vs "desactivar": se modela baja como `dado_de_baja_en` (el elemento sale del listado y no se
     puede reactivar), distinta de activo/inactivo. Confirmar con Pablo.
  2. El JSON trae referencias normativas (p. ej. "Circular ASFI/123/2025") sin procedencia verificada. La semilla
     las copia tal cual con procedencia "recurso del servicio auditoria" y se marca catálogo **interno**, no oficial.
     Confirmar con Cumplimiento.

## H1 — Los elementos de catálogo operativo se persisten y se administran desde la pantalla
**CA:** Dado un catálogo, cuando alguien con `CATALOGO_EDITAR` agrega, edita o da de baja un elemento, entonces el
cambio persiste en PostgreSQL, queda en la bitácora y el listado lo refleja tras recargar.
**DoD:** pruebas de integración del repositorio contra PostgreSQL real en verde · pruebas web de autorización en
verde · specs del front en verde · `verificar_frontend.py` en verde · capturas claro/oscuro.
**Estado:** HECHO

### H1.S1 — Esquema y semilla
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Entidades en `docs/entidades/09_auditoria_reportes.puml` + DDL regenerado | `sql/10_tablas/09_auditoria_reportes/` tiene las dos tablas | `python3 scripts/generar_ddl.py` exit 0 + `git diff --stat sql/` | HECHO — evidencia/esquema-y-semilla.txt |
| H1.S1.M2 | Semilla idempotente `infra/seeders/minimos/35-catalogos-operativos.json` → `sql/60_semillas/35-…sql` | 2.ª corrida inserta 0 filas | `psql -f aplicar.sql && sembrar` dos veces, conteos pegados | HECHO — 8/27, 2.ª corrida INSERT 0 0 |

### H1.S2 — Backend
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Repositorio lee de base (listar, detalle, elementos) | Mismos resultados que antes contra base sembrada | `./gradlew :servicios:auditoria:integrationTest --tests '*CatalogosOperativos*'` | HECHO — evidencia/backend-pruebas-dirigidas.txt |
| H1.S2.M2 | Cambio de estado persiste (UPDATE con precondición) + bitácora | Tras el PATCH el estado se lee de base | idem | HECHO — idem + evidencia/vivo-http.txt |
| H1.S2.M3 | Contrato: POST crear, PUT editar, POST baja | `generateOpenApiClients` exit 0 | comando pegado | HECHO — generateOpenApiClients exit 0 |
| H1.S2.M4 | Crear: 201; código duplicado 409; bitácora `CREACION` | prueba verde | idem integración | HECHO — EscrituraRepositorioTest + vivo-http.txt (201/409) |
| H1.S2.M5 | Editar: 200; bitácora `ACTUALIZACION`; baja: 200, `ELIMINACION_LOGICA`, sale del listado | prueba verde | idem | HECHO — EscrituraRepositorioTest + vivo-http.txt |
| H1.S2.M6 | Autorización negativa (sin token 401, sin permiso 403) en las nuevas rutas | prueba verde | `webTest` dirigido | HECHO — CatalogosOperativosEscrituraWebTest.matrizNegativa + vivo 401/403 |

### H1.S3 — Frontend
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Dominio: `creador`, `editor`, `darDeBaja` | typecheck verde | `yarn tsc` del backoffice | HECHO — evidencia/frontend.txt (typecheck exit 0) |
| H1.S3.M2 | Modal de alta/edición de elemento (errores por campo, sin doble envío) | spec verde | `vitest` del carril | HECHO — modal-elemento-catalogo.spec.ts 4/4 |
| H1.S3.M3 | Modal de baja con motivo + acciones de fila + botón "Agregar elemento" | spec verde | idem | HECHO — specs del carril 19/19 |
| H1.S3.M4 | Archivos ≤200 líneas | script verde | `python scripts/verificar_frontend.py backoffice` | HECHO — verificar_frontend.py en verde |
| H1.S3.M5 | Capturas claro/oscuro en 3 viewports | capturas revisadas | Playwright → `.playwright/backoffice/visual/l12/` | HECHO — evidencia/vivo-ui.txt + galería privada |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `AuditoriaController`, `auditoria.yaml`, `09_auditoria_reportes.puml` y el DDL generado son compartidos con L6/L7 | Conflictos de merge | Cambio mínimo y agregado al final; traer `dev` antes de empujar |
| Base de TEST sin las tablas hasta el próximo `aplicar-esquema.sh` | 500 en catálogos tras desplegar | El despliegue aplica esquema + semillas; declarado en el PR |

## Desvíos registrados durante la ejecución
- Códigos de error: no hay CU propio para catálogos operativos; se usaron `AP-CU130-11/12/13` (familia CU-130, gobierno del catálogo de datos, mismo servicio). Ver REPORTE, ambigüedad 3.
- El recurso `catalogos-operativos.json` se borró del servicio: la fuente pasó a ser la semilla `infra/seeders/minimos/35-…json` (una sola fuente de verdad).
- Prueba retirada: `sinBaseNiActor` probaba la mutación en memoria sin base, comportamiento eliminado por diseño. La de paginación de bitácora se movió intacta a `BitacoraPaginacionRepositorioTest`.
