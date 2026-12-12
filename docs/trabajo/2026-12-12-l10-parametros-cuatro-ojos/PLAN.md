# Plan — L10 · Parámetros financieros: cuatro ojos visibles

- Fecha: 2026-12-12 · Repos: PasanakuBackend · Rama: `claude/l10-parametros-cuatro-ojos-20261212` · Base: `dev`
- Resultado observable: en Configuración › Parámetros, un operador con `TARIFARIO_ADMINISTRAR` ve el botón
  «Proponer cambio», el estado de cada propuesta (pendiente, aprobada, rechazada, aplicada), una bandeja
  «Pendientes de mi aprobación», un mensaje claro si intenta aprobar lo que él mismo propuso, y puede
  rechazar con motivo; el motivo queda visible en el historial.
- Kill-test: proponer con el operador A y abrir la pantalla con A: si A ve «Aprobar» habilitado sobre su
  propia propuesta, o si B no puede rechazar con motivo, esto NO está hecho.

## Hallazgos (fase 1)
- Pantalla: `apps/backoffice/src/app/rutas/configuracion/parametros/pantalla-de-parametros-financieros.ts:35`
  (197 líneas, en el tope de 200). Botón «Proponer» existe pero secundario y sin explicación cuando se deshabilita.
- Backend: NO es `nucleo-financiero`; es `servicios/tarifas` — `web/ParametrosWeb.java`,
  `aplicacion/CU132RegistroDeParametros.java`, contrato `src/main/resources/openapi/tarifas.yaml:594`.
- Base: `tarifas.version_parametro` ya admite `RECHAZADA` (`sql/10_tablas/11_tarifas_comisiones/version_parametro.sql`)
  y el trigger R-TAR-16 permite PROPUESTA→RECHAZADA, pero **no hay endpoint de rechazo ni columna de motivo**.
- Esquema dirigido por modelo: `docs/entidades/11_tarifas_comisiones.puml` + `docs/Restricciones.md` → `scripts/generar_ddl.py`.
- Sesión del front: `Sesion.sujeto` = `sub` del token = `propuestoPor` (`nucleo/sesion.ts:38`).

## Alcance
- IN: carpeta `parametros/**`; `servicios/tarifas` (CU-132 web/aplicación/infra, contrato tarifas.yaml, tests);
  modelo `VersionParametro` en el .puml + restricción + DDL regenerado.
- OUT: `configuracion/textos.ts` y `configuracion.routes.ts` (compartidos: los textos nuevos van en un archivo
  propio del carril), tarifario (L9), cualquier otro carril.
- Ambigüedades registradas:
  - A1 ¿Quién puede rechazar? Supuesto: otra persona con `TARIFARIO_ADMINISTRAR` (mismo cuatro ojos que aprobar);
    quien propuso no rechaza su propia propuesta (retirar queda fuera). Confirmar con Pablo.
  - A2 «Aplicada»: no hay estado en base. Supuesto: se deriva — APROBADA con `vigenteDesde <= ahora` es
    «Aplicada (rige)»; APROBADA futura es «Aprobada (programada)». Confirmar con Pablo.
  - A3 Motivo de rechazo: obligatorio, 10–500 caracteres. Confirmar con Pablo.

## H1 — Backend: rechazo con motivo
**CA:** Dado una versión PROPUESTA por A, cuando B la rechaza con motivo, entonces queda RECHAZADA con
`rechazadoPor=B`, `motivoRechazo` y no rige; si A intenta rechazarla, 422 AP-CU132-03.
**DoD:** `./gradlew :servicios:tarifas:test --tests '*CU132*' --tests '*ParametrosWeb*'` verde.
**Estado:** HECHO (peldaño TESTED: ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Modelo + DDL: columnas `rechazado_por`, `rechazado_en`, `motivo_rechazo` y restricción RECHAZADA completa / cuatro ojos | DDL regenerado contiene las columnas y el CHECK | `python3 scripts/generar_ddl.py` + `grep` | HECHO |
| H1.S1.M2 | Contrato: `POST /tarifas/parametros/versiones/{id}/rechazo` + campos en `VersionDeParametro` | build genera el modelo | `./gradlew :servicios:tarifas:compileJava` exit 0 | HECHO |
| H1.S1.M3 | CU-132 `rechazar` + repositorio + web | tests de rechazo, misma persona, ya resuelta, motivo, reintento | `./gradlew :servicios:tarifas:test --tests '*CU132Test*'` | HECHO |
| H1.S1.M4 | Web: matriz negativa (sin permiso, sin token) del endpoint de rechazo | 403/401 | `--tests '*ParametrosWebTest*'` | HECHO |

## H2 — Backoffice: flujo de cuatro ojos visible
**CA:** ver resultado observable.
**DoD:** typecheck + specs de la carpeta verdes + `verificar_frontend.py` + capturas claro/oscuro en 3 viewports.
**Estado:** HECHO (peldaño TESTED: ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Dominio front: `rechazarVersionDeParametro` + estado derivado (pendiente/aprobada/rechazada/aplicada) | spec del estado derivado | `ng test` spec del modelo | HECHO |
| H2.S1.M2 | Bandeja «Pendientes de mi aprobación» y «Mis propuestas en espera» | spec: separa por `sujeto` | spec de la bandeja | HECHO |
| H2.S1.M3 | Botón «Proponer cambio» visible + explicación cuando no hay permiso o falta unidad | spec | spec pantalla | HECHO |
| H2.S1.M4 | Aprobar propia: mensaje claro (sin llamar) + mapeo de AP-CU132-03 | spec | spec pantalla | HECHO |
| H2.S1.M5 | Rechazar con motivo (diálogo accesible, error al campo, sin doble envío) + motivo en historial | spec | spec diálogo | HECHO |
| H2.S1.M6 | Archivos ≤200 líneas y estados | script verde | `python scripts/verificar_frontend.py backoffice` | HECHO |
| H2.S2.M1 | Capturas Playwright claro/oscuro, 3 viewports | capturas miradas | `npx playwright test e2e/visual-parametros-cuatro-ojos.e2e.ts` | HECHO |

## H3 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | REPORTE.md + PR listo + aviso a la sesión padre | PR no borrador | `gh api` del PR | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L9 toca `tarifas.yaml`/`TarifasController` | conflicto de merge | cambio mínimo, traer `dev` antes de empujar |
| Simulación del rechazo: el H2 depende de H1 | — | mismo carril; si H1 no corre, el front se prueba contra un doble del contrato (regla 65) |

## Desvíos registrados durante la ejecución
- Backend real: `servicios/tarifas`, no `nucleo-financiero` (hallazgo de fase 1).
- Microtarea no prevista agregada a H1.S1.M3: criterios gherkin del rechazo en la bóveda de CU-132 (lo exige
  `scripts/verificar_criterios.py`) y regeneración de catálogos/postman/cliente Dart/ejemplo del simulado (gates de CI).
- Microtarea no prevista en H2.S2.M1: el estado «Aprobada · todavía no rige» desbordaba la tarjeta móvil del historial;
  corregido en el SCSS y re-verificado.
- El caso «sin permiso» no se prueba en E2E: la ruta exige `TARIFARIO_ADMINISTRAR` (`configuracion.routes.ts:25`),
  así que el modo consulta es una rama defensiva cubierta solo por la spec de componente.
