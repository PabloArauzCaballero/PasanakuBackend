# Reporte — Backoffice: visuales por módulo, pendientes chicos y prueba visual de Mensajería

> **AVANCE: 10 / 11 — 90,9 %.** Falta H2.S1.M3: comprobar que el run de CI del PR #969 publicó el artifact con las capturas.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s3-backoffice-visuales-20261225` · PR #969 hacia `dev`
- Peldaño de evidencia: frontend **TESTED** (unitarios, a11y y lint en verde) y
  **VERIFIED_FUNCTIONAL_ONLY + prueba visual mirada contra dobles declarados de la API** (regla 65). No se probó contra
  servicios reales.
- Equivalencias con otros planes: H1.S1 = cierre-backoffice **H2.S1.M2**; H1.S2 = cierre-backoffice **H2.S1.M3**
  (no se editó ese PLAN); H2 = L11 **H3.S4.M1** (actualizados el PLAN y el REPORTE de L11).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Historial de despliegues con `ap-cabecera-de-seccion` (`idTitulo="titulo-historial"`) | `ng test` sistemas/despliegues | PASS · `evidencia/H1-dirigidos.txt` |
| H1.S1.M2 | Solicitudes de rol a cuatro ojos con la primitiva | `ng test` sistemas/roles-internos | PASS · ídem |
| H1.S1.M3 | Detalle de usuario interno: «Roles asignados» y «Permisos efectivos» con la primitiva | `ng test` sistemas/usuarios-internos | PASS · ídem |
| H1.S1.M4 | Regresión del frontend del backoffice | `yarn typecheck`, `test:front`, `test:a11y`, `lint` | PASS: 1817/1817, 107/107, TODO OK · `evidencia/H1.S1.M4-regresion.txt` |
| H1.S2.M1 | El centro de tutoriales del backoffice enlaza a la guía única `/ayuda/procedimientos`; sin presentación propia no hay enlace | `ng test` pantalla-centro-de-ayuda (2 pruebas nuevas) | PASS · `evidencia/H1-dirigidos.txt` |
| H1.S2.M2 | Sin rastros de `obtenerEvidenciaAtada` ni de `vista-como-funciona` fuera de los specs | `grep -rn` | 0 coincidencias · ídem |
| H1.S3.M1 | /sistemas/flujos a 390 px: identificadores largos (`UsuariosInternosControllerWebTest`) parten línea dentro del recuadro de huecos (`overflow-wrap: anywhere`) | E2E `visual-l5-visuales-rotos` «módulos integrados» | FAIL sin el arreglo, PASS 6/6 con él · `evidencia/H1.S3.M1-huecos-flujos.txt` |
| H2.S1.M1 | A 1280 px, «Activa» entera antes de «Acciones» sin desplazar | E2E `columnaActivaEntera` | PASS · `evidencia/H2-visual-l11.txt` |
| H2.S1.M2 | 30 capturas de L11 (5 vistas × 3 viewports × 2 temas) miradas; desborde 0, contraste axe y consola limpios | `npx playwright test e2e/visual-mensajeria-l11.e2e.ts --retries=0` | PASS 4/4 · ídem |
| H2.S1.M4 | Fila H3.S4.M1 cerrada en el PLAN y el REPORTE de L11 | lectura de `docs/trabajo/2026-12-12-l11-mensajeria/` | HECHO |

## A medias
### H2.S1.M3 — Artifact de CI con las capturas
- **Qué anda:** el paso `f6b` de `.github/workflows/ci.yml` sube `docs/trabajo/**/evidencia/**/*.png`. Ahí escribe
  `capturar` (`e2e/apoyo/capturas-f2.ts`) cuando no hay `CAPTURAS_DIR`, así que el E2E nuevo queda incluido sin tocar
  el workflow.
- **Qué no anda:** todavía no se observó el artifact del PR. El run 51694547016 seguía en curso al escribir esto.
- **Qué falta exactamente:** cuando el run termine, abrir el artifact `backoffice-capturas-<sha>`, comprobar que trae
  `l11-*.png` y anotar su URL acá y en el REPORTE de L11.
- **Dónde quedó:** rama `claude/s3-backoffice-visuales-20261225`, compila, PR #969.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| l8 H3.S1.M9 — faltan 2 de 8 capturas («móvil ajustado») en CI | no tomado (dato de S1) | otra sesión o un próximo lote; el PLAN de l8 lo lleva S1 (PR #966) |
| l7 H4.S1.M5 — falta la spec `.real.ts` de la ficha de servicio | no tomado (dato de S1) | ídem; cae en `apps/backoffice` |

## Evidencia
- `evidencia/H1-dirigidos.txt`: typecheck, specs dirigidos (12 archivos, 55 pruebas) y grep del código muerto.
- `evidencia/H1.S1.M4-regresion.txt`: regresión completa del frontend y verificador.
- `evidencia/H2-visual-l11.txt`: E2E de L11, la corrida conjunta con las specs visuales de H1 y la medición del recorte.
```text
$ yarn test:front --watch=false   →  Test Files 261 passed (261) · Tests 1817 passed (1817)
$ yarn test:a11y --watch=false    →  Test Files 52 passed (52) · Tests 107 passed (107)
$ yarn lint                       →  TODO OK
$ npx playwright test e2e/visual-mensajeria-l11.e2e.ts --retries=0  →  4 passed (47.8s)
```
- Pantallas de H1 vistas en capturas de sus specs visuales existentes: `sistemas-l6-plataforma` (despliegues),
  `visual-roles-y-cuentas-de-servicio` (solicitudes) y `visual-fecha-operador` (detalle de usuario). Se miraron
  escritorio oscuro, móvil claro y tablet oscuro: la cabecera lleva el ícono de acento y no hay desborde.
- Artifact de capturas: `backoffice-capturas-<sha>` del run CI del PR #969 (pendiente de confirmar, ver A medias).

## No cubierto
- Todo contra servicios reales: las respuestas de notificaciones, aportes, tarifas y plataforma fueron dobles
  declarados (`page.route`). Repetir en TEST con gateway e identidad.
- En la captura móvil del diálogo «Revisar», la parte inferior queda cortada por la captura de página completa: el diálogo
  es fijo y desplaza por dentro. El E2E comprueba que «Aprobar versión» es visible, pero el desplazamiento interno no se
  ejercitó con el dedo ni con el teclado.
- Lector de pantalla real en las cabeceras migradas: el `id` y el `aria-labelledby` siguen iguales, pero no se escuchó.

## Desvíos del plan
- Se agregó H1.S3.M1 a partir de un dato de la sesión S1 (`session_017i5ctAARRYCNAjB5VF6Ldi`). Sus puntos (2) y (3) quedan en Pendiente, sin tocar los PLAN de l7 ni de l8.
- H2.S1.M1: el plan pedía «texto completo visible en la celda». La causa real era el desplazamiento horizontal de la tabla
  compartida, no la celda, y el criterio se cambió a «termina antes de "Acciones" sin desplazar».
- La comprobación se fija a 1280 px, donde se vio el defecto. A 768 px el menú deja ~318 px de datos y ningún orden de
  columnas evita el desplazamiento.
- Viewports: los del apoyo compartido `capturas-f2` (360/768/1280), no 390/834/1440. Se eligieron porque 1280 es el ancho
  donde L11 vio el defecto.
- Dos ajustes de locator durante la escritura del E2E (`TEST_BUG`: encontraba primero la `<option>` oculta del filtro).
  Se acotaron a la tabla sin debilitar ninguna aserción.

## Riesgos residuales
- Con 9 columnas, la tabla de plantillas sigue desplazando a 768 px y en escritorio para Evento y Vigencia. Es el patrón
  compartido, con sombra en «Acciones».
- El texto de la alerta «Falta la fecha de nacimiento» con botón en línea se parte raro en tablet. Viene de antes y es de
  otro carril: se anota, no se tocó.

## Decisiones y ambigüedades
- A1 · «Módulos del checkpoint» se tomó como las pantallas de los carriles L1–L14. Las de L9–L14 ya estaban migradas en
  #960; acá se migraron Sistemas de L2, L3 y L6. Pantallas fuera de esos carriles (operación, contabilidad, publicidad,
  admisiones) conservan `<h2>` propios. Confirmar con Pablo si la migración debe extenderse a ellas.
- A2 · La prueba visual de L11 se cerró contra dobles (regla 65); la real queda para TEST.
- Orden nuevo de columnas en Plantillas (estados antes que canal y evento): decisión de UI sin confirmar. Confirmar con
  Pablo.

## Recursos
- Al cerrar no quedan procesos en background: Playwright bajó `ng serve` y el mock al terminar, y el daemon de Gradle se
  detiene al cierre.
