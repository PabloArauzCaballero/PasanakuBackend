# Plan — L11 · Mensajería: estados reales, plantillas con aprobación y alta de proveedor

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend · Rama: `claude/l11-mensajeria-plantillas-20261212`
- Predecesor: **L4 (PR #947, rama `claude/l4-config-despliegue-20261212`)**, que agrega el correo por Gmail. No está en
  `dev` al abrir este carril: esta rama **sale de la de L4** y su PR arrastra esos commits hasta que #947 se integre.
- Resultado observable: en Configuración → Mensajería el operador ve, por canal, si la mensajería está **sin
  configurar, simulada, inactiva o activa** y si el despachador está apagado (en vez de «no disponible»); puede
  **proponer** una plantilla nueva o una versión nueva, y **otro** operador la aprueba o la rechaza; en Sistemas →
  Proveedores puede **dar de alta** un proveedor de mensajería (nace inactivo).
- Kill-test: proponer una versión y aprobarla con el MISMO operador → si devuelve 200, el carril no está hecho. Y: una
  versión PENDIENTE no puede ser la que CU-80 renderiza.

## Alcance
- IN: `servicios/notificaciones/**` (salvo el adaptador de Gmail de L4: `infraestructura/correo/**`), contrato
  `notificaciones.yaml`, modelo `docs/entidades/05_notificaciones.puml` + `scripts/generar_ddl.py` (solo las columnas
  agregadas de `version_plantilla`) y el SQL regenerado; `apps/backoffice/src/app/rutas/configuracion/mensajeria/**`,
  `configuracion/dominio/cu80-cu83-mensajeria*.ts`, `apps/backoffice/src/app/rutas/sistemas/proveedores/**`.
- OUT: el adaptador de Gmail (L4); activar/desactivar un proveedor (no pedido: queda como pendiente de decisión);
  permisos nuevos en `identidad` (se usa `ADMIN_PLATAFORMA`, ver ambigüedades); `configuracion/textos.ts` y
  `sistemas/textos.ts` (compartidos: los textos nuevos viven en archivos del carril); `configuracion/dominio/listado.ts`
  (`NO_DISPONIBLE` lo usan otros carriles: no se toca, se deja de usar en Mensajería).
- Ambigüedades registradas:
  - A1 · Permiso para escribir plantillas y dar de alta proveedores: no hay permiso de mensajería sembrado. Supuesto:
    `ADMIN_PLATAFORMA` para proponer, aprobar, rechazar y dar de alta. Confirmar con Pablo si quiere un permiso propio.
  - A2 · Una plantilla NUEVA nace `activa = false` y se activa al aprobarse su primera versión; su `estado_aprobacion`
    ante el proveedor nace `BORRADOR` salvo en canales sin aprobación del proveedor (CORREO, PUSH, IN_APP), donde nace
    `APROBADA`. Confirmar con Pablo / dueño de CU-80.
  - A3 · Un proveedor dado de alta nace `activo = false`, `costo_por_mensaje = 0` (la tabla no guarda moneda, 91.1.2: el
    costo no se pide) y `salud_porcentaje = 100` (sin fallas registradas). Confirmar con Pablo.
  - A4 · `referencia_credenciales` es el NOMBRE de la variable de entorno o secreto, nunca el valor (regla 90.3.1). La
    API rechaza un valor con forma de secreto (solo `[A-Z0-9_]`).

## H1 — Backend: plantillas con aprobación de cuatro ojos
**CA:** Dado un operador A que propone una plantilla o una versión, cuando A intenta aprobarla entonces recibe 409
`MISMO_PROPONENTE`; cuando otro operador B la aprueba entonces queda vigente y la anterior del mismo idioma se cierra;
mientras está PENDIENTE o RECHAZADA, CU-80 no la usa.
**DoD:** `./gradlew :servicios:notificaciones:test --tests '*Plantilla*'` en verde contra Postgres real · deriva del
esquema en verde · matriz 401/403.
**Estado:** HECHO

### H1.S1 — Esquema
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Columnas `estado_revision`, `propuesta_por`, `revisada_por`, `revisada_en`, `motivo_rechazo`, `clave_idempotencia` en `version_plantilla` (modelo + COLUMNAS_AGREGADAS) | el SQL regenerado las trae con `ADD COLUMN IF NOT EXISTS` y CHECK | `python scripts/generar_ddl.py` + diff de `sql/` | HECHO |

### H1.S2 — Contrato y casos de uso
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contrato: `proponerPlantilla`, `proponerVersionDePlantilla`, `verVersionDePlantilla`, `aprobarVersionDePlantilla`, `rechazarVersionDePlantilla`, `estadoDeLaMensajeria`, `darDeAltaProveedorDeMensajeria`; `PlantillaEnLista.estadoRevision` opcional | el generador produce la interfaz | `./gradlew generateOpenApiClients` exit 0 | HECHO |
| H1.S2.M2 | CU-80 solo renderiza versiones aprobadas (o de antes del flujo) | una PENDIENTE no sale | test `CU80PlantillasRevisionTest` | HECHO |
| H1.S2.M3 | Proponer plantilla / versión (idempotente) | 201 + PENDIENTE; misma clave → mismo id | test | HECHO |
| H1.S2.M4 | Aprobar / rechazar con cuatro ojos y precondición en la escritura | mismo operador → 409; dos aprobaciones → una gana | test | HECHO |
| H1.S2.M5 | Matriz de autorización negativa | sin token 401, sin permiso 403 | `PlantillasConAprobacionWebTest` | HECHO |

## H2 — Backend: estado de la mensajería y alta de proveedor
**CA:** Dado el despachador apagado y el correo simulado, cuando Mensajería consulta el estado entonces recibe
`despachoHabilitado=false` y CORREO=`SIMULADO`; un canal sin proveedor sale `SIN_CONFIGURAR`. Dar de alta un proveedor
crea la fila inactiva; un código repetido → 409.
**DoD:** tests en verde contra Postgres real.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `estadoDeLaMensajeria` por canal (SIN_CONFIGURAR / SIMULADO / INACTIVO / ACTIVO) + despacho | valores según config y filas | test `EstadoDeLaMensajeriaTest` | HECHO |
| H2.S1.M2 | `darDeAltaProveedorDeMensajeria` | fila inactiva; repetido 409; secreto con forma de valor 400 | test `AltaDeProveedorTest` | HECHO |

## H3 — Backoffice
**CA:** Mensajería muestra el estado por canal con texto accionable y sin «no disponible»; tiene «Nueva plantilla»,
«Nueva versión» y «Revisar» (aprobar/rechazar) con los cuatro estados de red; Sistemas → Proveedores tiene «Dar de alta».
**DoD:** typecheck + specs del carril en verde · `python scripts/verificar_frontend.py backoffice` · capturas claro/oscuro.
**Estado:** HECHO contra dobles declarados de la API (regla 65); la verificación contra `notificaciones` real queda para TEST (ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Panel de estado de la mensajería | estados reales por canal | spec | HECHO |
| H3.S1.M2 | Reemplazar «no disponible» en tablas de plantillas y envíos | ninguna celda dice «no disponible» | spec + grep | HECHO |
| H3.S2.M1 | Formulario proponer plantilla / versión | 201 → aviso PENDIENTE; error de servidor al campo | spec | HECHO |
| H3.S2.M2 | Revisión: ver texto, aprobar, rechazar con motivo | 409 MISMO_PROPONENTE legible | spec | HECHO |
| H3.S3.M1 | Alta de proveedor en Sistemas → Proveedores | formulario + recarga del listado | spec | HECHO |
| H3.S4.M1 | Prueba visual claro/oscuro, 3 viewports | capturas miradas | Playwright `e2e/visual-mensajeria-l11.e2e.ts` | HECHO (contra doble declarado; ver 2026-12-25) |

## H4 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Regresión de notificaciones | suite verde | `./gradlew :servicios:notificaciones:test` | HECHO |
| H4.S1.M2 | REPORTE.md + PR listo | reporte con 3 secciones | `report_gate` | HECHO |

## Registro de avance
- 2026-12-12: H1, H2 y H4.S1.M1 cerrados con evidencia en `evidencia/`. H3 escrito por un subagente (lote disjunto
  `apps/backoffice`), re-verificado por la sesión principal (typecheck 0, 46 tests, verificador OK). H3.S4.M1 queda
  A MEDIAS: la prueba visual corrió contra dobles de Playwright, no contra `notificaciones` real.
- Desvío: se agregaron escenarios gherkin a `docs/CasosDeUso/CU-80*.md` y `CU-83*.md` (lo exige `verificar_criterios.py`)
  y se regeneró el catálogo de datos (`docs/catalogo-de-datos.md`, `servicios/auditoria/.../catalogo-datos.json`).

- 2026-12-25 (sesión `claude/s3-backoffice-visuales-20261225`, PR #969): H3.S4.M1 cerrada. Script versionado
  `apps/backoffice/e2e/visual-mensajeria-l11.e2e.ts` (4 pruebas, 30 capturas: 5 vistas × 3 viewports × 2 temas,
  desborde, contraste axe y consola); «Activa» entera a 1280 px tras reordenar columnas; capturas en el artifact de CI.
  Evidencia: `docs/trabajo/2026-12-25-backoffice-visuales/evidencia/H2-visual-l11.txt`.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L4 cambia su rama antes de integrarse | conflicto en `ProveedorRepositorio`/`application.yml` | no se tocan esos archivos; se mergea la rama de L4 al final |
| Docker/Postgres no disponible en el contenedor | tests de integración BLOCKED | se declara BLOCKED con evidencia (regla 30) |
