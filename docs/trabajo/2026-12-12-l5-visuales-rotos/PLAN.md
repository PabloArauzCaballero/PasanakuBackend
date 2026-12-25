# Plan — L5 · visuales rotos del backoffice

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend · Rama: `claude/l5-visuales-rotos-20261212` · Base: `dev`
- Predecesor: ninguno (carril L5 de las 8 sesiones paralelas del 2026-12-12)
- Resultado observable: en el backoffice, el botón primario en modo oscuro se lee (verde de marca con texto oscuro,
  contraste AA); las tarjetas de solicitudes de rol y del formulario de rol tienen fondo y borde; las tarjetas de la
  «Vista general» del catálogo tienen la misma altura por fila; y la narrativa del catálogo ya no muestra frases sueltas
  que empiezan con un nombre de columna.
- Kill-test: abrir el diálogo «Dar de alta un usuario interno» en tema oscuro y ver que «Crear usuario» no se lee.

## Alcance
- IN: `apps/backoffice/e2e/visual-l5-visuales-rotos.e2e.ts` (archivo nuevo, solo de L5, agregado en ejecución: ver desvíos del REPORTE), `packages/tokens/tokens.json` (rol `backofficeOscuro`), `rutas/sistemas/roles-internos/{panel-de-solicitudes-de-rol,formulario-de-rol}.ts`
  (solo CSS), `rutas/tablero/catalogo/vista-general.ts` (solo CSS), `scripts/catalogo_de_datos.py` + su test,
  `servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json` y `docs/.../catalogo` `.md` (regenerados por el script),
  `scripts/verificar_frontend.py`.
- OUT: `rutas/sistemas/flujos/*` y `rutas/sistemas/operaciones/*` (carril L8): si el control nuevo los marca, se anota
  como dependencia de L8. `packages/ui/*` no se toca.
- Ambigüedades registradas:
  - A1 · «8 casos» de frases sueltas: el barrido del JSON encuentra más párrafos que empiezan con nombre de columna.
    Supuesto: el arreglo es del generador y cubre todos, no solo 8. Confirmar con Pablo.
  - A2 · Unir al párrafo anterior vs conservar el nombre como código: la pantalla no interpreta Markdown (las comillas
    invertidas se verían crudas), así que se une al párrafo anterior. Si el párrafo anterior termina en lista, se
    conserva aparte (unirlo pegaría la frase a la última viñeta). Confirmar con Pablo.

## H1 — Los cuatro visuales rotos de L5 corregidos
**CA:** Dado el backoffice en claro y oscuro, cuando se abren el alta de usuario interno, roles internos y la ficha del
catálogo, entonces el botón primario se lee con contraste AA, las tarjetas tienen fondo y borde, las tarjetas de una
fila miden lo mismo y no hay frases sueltas que arranquen con nombre de columna.
**DoD:** `yarn typecheck`, eslint, `ng test` de lo afectado, `python3 scripts/verificar_frontend.py backoffice`,
capturas Playwright antes/después (claro/oscuro × escritorio/móvil) inspeccionadas.
**Estado:** HECHO — S1 2026-12-25: H1.S5.M1 cerrada con el job «Frontend — Flutter y Angular (ADR-044)» del CI verde de #960 (`../2026-12-25-s1-ci-filas/evidencia/filas-l5-l8.txt`)

### H1.S1 — Token del botón primario oscuro
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `backofficeOscuro.accent` = verde de marca, `accentInk` oscuro | contraste accent/accentInk ≥ 4.5:1 | `node packages/tokens/scripts/a-css.mjs` + cálculo de contraste → ≥ 4.5 | HECHO |
| H1.S1.M2 | Pruebas del paquete de tokens siguen en verde | suite tokens verde | `yarn workspace @aportaya/tokens test` → PASS | HECHO |

### H1.S2 — Variables CSS inexistentes
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Control en el verificador: `var(--x)` sin token ni declaración local falla | el control marca roles-internos antes del arreglo | `python3 scripts/verificar_frontend.py backoffice` → FALLA que lista los dos archivos | HECHO |
| H1.S2.M2 | roles-internos usa tokens reales | el control ya no marca roles-internos | `python3 scripts/verificar_frontend.py backoffice` → solo quedan flujos/operaciones (L8) | HECHO |

### H1.S3 — Alturas iguales en la Vista general
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Grilla con `align-items: stretch` | tarjetas de una fila con la misma altura | medición Playwright de alturas por fila → iguales | HECHO |

### H1.S4 — Frases sueltas del catálogo
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | `_sin_nulos` une el párrafo que empieza con columna al anterior | test nuevo verde | `python3 -m pytest scripts/test_catalogo_de_datos.py` → PASS | HECHO |
| H1.S4.M2 | Regenerar el JSON con el script | 0 párrafos sueltos con columna en prosa | `python3 scripts/catalogo_de_datos.py --escribir` + barrido → 0 | HECHO |

### H1.S5 — Gates y prueba visual
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | typecheck + eslint + ng test afectado | verdes (salvo `entrada-estricta.spec.ts`, ajeno) | comandos con salida pegada | HECHO — S1 2026-12-25: job 153843973441 del run 49915618003 (success), con dart: `yarn lint` → Tasks 12 successful/12 · `yarn typecheck` (11 paquetes, incluye diseno-flutter y movil) → 16 successful/16 · `yarn test:front` → 16 successful/16, `entrada-estricta.spec.ts` 9 tests verdes · `yarn test:a11y` 16/16 (`../2026-12-25-s1-ci-filas/evidencia/filas-l5-l8.txt`) · (antes) A MEDIAS por falta de `dart` local |
| H1.S5.M2 | Capturas antes/después inspeccionadas | 3 pantallas × claro/oscuro × escritorio/móvil | script Playwright → PNG en artifact/adjunto, no en el repo | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin backend levantado las pantallas no tienen datos | capturas en estado vacío/error | interceptar con datos sintéticos declarados (doble, regla 65) |
| Cambiar `accent` oscuro afecta otros usos de `--accent` | otros componentes cambian de color | revisar usos de `--accent` en el backoffice |
