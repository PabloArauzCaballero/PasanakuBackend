# Plan — Backoffice: visuales por módulo, pendientes chicos y prueba visual de Mensajería

- Fecha: 2026-12-25 · Repos afectados: este monorepo (`apps/backoffice/**`, `packages/ui/**` si hace falta) ·
  Rama: `claude/s3-backoffice-visuales-20261225` desde `dev` (incluye #960).
- Predecesores: `docs/trabajo/2026-12-13-cierre-backoffice/` (filas H2.S1.M2 y H2.S1.M3, **no se edita su PLAN**) y
  `docs/trabajo/2026-12-12-l11-mensajeria/` (fila H3.S4.M1, de la que esta sesión es dueña).
- Resultado observable: en el backoffice, las secciones de los módulos del checkpoint (L1–L14) usan la primitiva
  compartida `ap-cabecera-de-seccion`; la guía de procedimientos es la única guía y el código muerto señalado no existe;
  Mensajería se ve sin recortes en 390/768/1280 px, en claro y oscuro, con capturas publicadas como artifact de CI.
- Kill-test: `grep` de `<h2` artesanal en las pantallas del checkpoint migradas, o una captura de Mensajería con la
  columna «Activa» recortada, o una captura versionada en el repo.

## Alcance
- IN: `apps/backoffice/src/app/rutas/sistemas/{despliegues,roles-internos,usuarios-internos}` (cabeceras de sección),
  `apps/backoffice/src/app/rutas/configuracion/mensajeria/**` (recorte de columna), script de capturas en
  `apps/backoffice/e2e/**`, job de artifact de capturas en CI si el existente no las cubre, este PLAN/REPORTE, y la
  fila H3.S4.M1 del PLAN/REPORTE de L11.
- OUT: `servicios/identidad/**` (otra sesión), backend, `docs/trabajo/2026-12-13-cierre-backoffice/PLAN.md`,
  pantallas fuera de los carriles L1–L14 (operación, contabilidad, publicidad, admisiones: se anotan, no se migran).
- Ambigüedades:
  - A1 · «Módulos del checkpoint» = pantallas tocadas por los carriles L1–L14 del checkpoint 2026-12-12. Supuesto:
    L9–L14 ya migrados en #960 (ver hallazgos); quedan Sistemas de L2/L3/L6. Confirmar con Pablo.
  - A2 · Prueba visual de L11 «contra backend real»: este contenedor no tiene Docker ni gateway con identidad. Se repite
    con los dobles de Playwright del proyecto (regla 65) y se declara. Lo real queda para TEST.

## Hallazgos (fase 1)
- `packages/ui/src/cabecera-de-seccion/cabecera-de-seccion.ts` ya acepta `idTitulo` (para `aria-labelledby`).
- Ya usan la primitiva: `configuracion/mensajeria/panel-de-estado.ts:20`, `configuracion/tarifario/nueva-version/
  formulario-nueva-version.ts:39`, `configuracion/parametros/bandeja-de-pendientes.ts:21`, `grupos-que-afecta.ts:25`,
  `ayuda/procedimientos/pantalla-guia-de-procedimientos.ts:28`.
- `<h2>` artesanal con estilo propio en módulos del checkpoint: `sistemas/despliegues/historial-de-despliegues.ts:19`
  (L6), `sistemas/roles-internos/panel-de-solicitudes-de-rol.ts:19` (L3), `sistemas/usuarios-internos/
  pantalla-usuario-interno-detalle.ts:70,75` (L2).
- Pendientes chicos (CONTINUAR.md §7): `vista-como-funciona.ts` ya no existe (spec `ficha-de-expediente.spec.ts:107`
  cubre el enlace antiguo); `obtenerEvidenciaAtada` no aparece en el repo; `packages/tutoriales` tiene `guia` en
  `centro/textos.ts:14` y `pantalla-centro-de-ayuda.ts:31`. Falta comprobar que el backoffice la configura.
- `tabla-de-plantillas.ts` (L11): 10 columnas; el REPORTE de L11 vio «Activa» recortada a 1280 px.

## H1 — Visuales y pendientes del cierre del backoffice
**CA:** Dado un operador en Sistemas, cuando abre Despliegues, Roles internos o el detalle de un usuario interno,
entonces cada bloque tiene la misma cabecera de sección que el resto del backoffice, con su `aria-labelledby` intacto.
**DoD:** typecheck 0 · specs de las pantallas tocadas en verde · `verificar_frontend.py backoffice` OK · capturas.
**Estado:** HECHO

### H1.S1 — Migración visual (equivale a cierre-backoffice H2.S1.M2)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Historial de despliegues con `ap-cabecera-de-seccion` | `h2#titulo-historial` sale de la primitiva | `ng test` del spec de despliegues | HECHO |
| H1.S1.M2 | Panel de solicitudes de rol con la primitiva | `h2#titulo-solicitudes` sale de la primitiva | `ng test` de roles-internos | HECHO |
| H1.S1.M3 | Detalle de usuario interno: dos secciones con la primitiva | `#titulo-roles`, `#titulo-permisos` vía primitiva | `ng test` de usuarios-internos | HECHO |
| H1.S1.M4 | Regresión del frontend + verificador | suite y verificador verdes | `ng test` + `verificar_frontend.py backoffice` | HECHO |

### H1.S2 — Pendientes chicos (equivale a cierre-backoffice H2.S1.M3)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Guía única enlazada desde tutoriales | el backoffice configura `guia` del centro de ayuda hacia `/ayuda/procedimientos` | grep + spec del centro de ayuda | HECHO |
| H1.S2.M2 | Código muerto retirado | 0 apariciones de `obtenerEvidenciaAtada` y `ap-vista-como-funciona` fuera de specs | `grep -rn` | HECHO |

### H1.S3 — Dato de S1 (2026-12-25, agregado a mitad de camino)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | En /sistemas/flujos a 390 px, el texto de huecos no sale de su recuadro | cada `.hueco` con `scrollWidth <= clientWidth` | E2E `visual-l5-visuales-rotos` «módulos integrados» 6/6, falla sin el arreglo | HECHO |

## H2 — Prueba visual de Mensajería (L11 H3.S4.M1)
**CA:** Mensajería, Revisar, Nueva plantilla y Alta de proveedor se ven sin recortes ni desborde en 390/768/1280 px,
claro y oscuro.
**DoD:** capturas inspeccionadas · consola y red sin errores nuevos · artifact de CI enlazado.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Columna «Activa» sin recorte a 1280 px | sin desplazar, «Activa» termina antes de «Acciones» a 1280 px | E2E `columnaActivaEntera` + captura 1280 claro/oscuro | HECHO |
| H2.S1.M2 | Capturas 3 viewports × 2 temas de las cuatro vistas, versionado el script (no las imágenes) | 24 capturas miradas; consola sin errores | `playwright test` del script | HECHO |
| H2.S1.M3 | Artifact de CI con las capturas | job sube artifact `backoffice-capturas` que incluye L11 | revisión del workflow + run | A MEDIAS — anda: el paso f6b sube `docs/trabajo/**/evidencia/**/*.png`, donde escribe `capturar`. No anda todavía: el artifact no se observó. Falta: run 51694695534 terminado → abrir `backoffice-capturas-<sha>`, comprobar `l11-*.png` y anotar la URL. No hay contrato que simular: es observar el CI real |
| H2.S1.M4 | Cerrar la fila en el PLAN/REPORTE de L11 | estado y evidencia actualizados | lectura del archivo | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Clientes generados ausentes (typecheck falla) | no compila el front | `./gradlew generateOpenApiClients` un worker |
| Sin backend real en el contenedor | prueba visual contra dobles | regla 65: dobles del proyecto, declarado; real en TEST |

## Registro de avance
- 2026-12-25: H1 cerrado (evidencia `H1-dirigidos.txt`, `H1.S1.M4-regresion.txt`). H2.S1.M1, M2 y M4 cerrados
  (`H2-visual-l11.txt`). Desvío: la comprobación de «Activa» se fija a 1280 px; a 768 px el menú deja ~318 px de datos
  antes de «Acciones» y ningún orden evita el desplazamiento (patrón de la tabla compartida). PR #969.
