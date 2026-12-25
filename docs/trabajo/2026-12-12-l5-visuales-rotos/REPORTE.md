# Reporte — L5 · visuales rotos del backoffice

> **AVANCE: 9 / 9 — 100,0 %.** Actualizado por S1 el 2026-12-25: H1.S5.M1 cerrada con el job «Frontend — Flutter y Angular» del CI verde de #960 (lint 12/12, typecheck 16/16 con dart, test:front 16/16); ver [../2026-12-25-s1-ci-filas/REPORTE.md](../2026-12-25-s1-ci-filas/REPORTE.md).
>
> (antes) **AVANCE: 8 / 9 — 88,9 %.**

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l5-visuales-rotos-20261212` · PR #941 (a `dev`)
- Peldaño de evidencia alcanzado: frontend `VERIFIED` contra un doble (backend simulado con `page.route`, regla 65),
  con prueba visual inspeccionada; generador del catálogo `TESTED`. Regresión del módulo: ver H1.S5.M1.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `backofficeOscuro.accent` = `g300` (#7CBE9C), `accentInk` = `ink` (#10231A): 7,6:1 (AA) | `node packages/tokens/scripts/a-css.mjs` + cálculo de contraste; la prueba visual lee `rgb(16,35,26)` sobre `rgb(124,190,156)` en oscuro | PASS · `evidencia/H1.S1-token.txt` |
| H1.S1.M2 | Pruebas del paquete de tokens en verde (incluye contraste de roles de la capa backoffice) | `yarn workspace @aportaya/tokens test:front` · `node --test packages/tokens/pruebas/roles-contraste.test.mjs` | PASS 52/52 y 3/3 · `evidencia/H1.S1-token.txt` |
| H1.S2.M1 | Control 8 en `scripts/verificar_frontend.py`: rechaza `var(--x)` si x no es token, de hoja global ni declarado por un componente | `python3 scripts/verificar_frontend.py backoffice` antes del arreglo | FALLA esperada en los 3 archivos de roles-internos · `evidencia/H1.S2.M1-control-antes-del-arreglo.txt` |
| H1.S2.M2 | Roles internos usa tokens reales (`--surface`, `--border`, `--sombra-1`, `--mono`) | mismo comando después | `TODO OK`, exit 0 · `evidencia/H1.S2.M2-control-despues.txt` |
| H1.S3.M1 | Las tarjetas de una fila de la Vista general miden lo mismo (`align-items: stretch`) | `npx playwright test e2e/visual-l5-visuales-rotos.e2e.ts -g catálogo` (afirma igual altura por fila) | PASS; con `start` FALLA (`Expected: 1 · Received: 3`) |
| H1.S4.M1 | `_sin_nulos` une al anterior el párrafo que abre con `` `columna` `` (salvo que el anterior termine en viñeta) | `python3 -I scripts/test_catalogo_de_datos.py` | PASS 14/14 · `evidencia/H1.S4-test-catalogo.txt` |
| H1.S4.M2 | JSON regenerado con el script; párrafos sueltos 153 → 0 (quedan 3 subtítulos en negrita, a propósito) | `python3 scripts/catalogo_de_datos.py --escribir` dos veces + `cmp` | `IDEMPOTENTE` |
| H1.S5.M2 | Capturas antes/después: 4 vistas × claro/oscuro × escritorio/móvil, inspeccionadas | `CAPTURAS_L5=… npx playwright test e2e/visual-l5-visuales-rotos.e2e.ts` | 12/12 PASS antes y después, consola sin errores; página de capturas enlazada abajo |

## A medias

### H1.S5.M1 — gates de tipo, lint y pruebas
- Qué anda: typecheck de 13 workspaces (todo menos Flutter), eslint de los archivos tocados, `tokens lint`, `ng test` de
  roles-internos + catálogo + usuarios-internos (18 archivos, 74 pruebas), verificador del frontend y sus pruebas Python.
  Salidas en `evidencia/H1.S5.M1-gates.txt`.
- Qué no anda: `yarn typecheck` de la raíz sale 127 porque `@aportaya/diseno-flutter` necesita `dart`, que no está en
  este contenedor (`ENVIRONMENT`, ajeno a L5).
  Regresión completa del backoffice `test:front`: 224 archivos, 1632 pruebas, todas en verde.
- Qué falta exactamente: que CI corra `yarn typecheck` con `dart` instalado. El cambio no llega a Flutter
  (`a-dart.mjs` no emite la capa `backofficeOscuro`), así que se espera verde, pero no se observó.
- Dónde quedó: rama `claude/l5-visuales-rotos-20261212`, compila.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Dependencia L8 | `TODO` (no es de L5) | `rutas/sistemas/flujos/*` y `rutas/sistemas/operaciones/*` usan `--fondo-tarjeta`, `--borde-tarjeta`, `--text-apagado`, `--f-mono`, `--fondo-control`, `--text-suave`, `--brand-borde`, `--color-ok/aviso/peligro`, `--fondo-panel`, `--borde-tabla`. El control 8 los lista como `dependencia de L8` en `DEUDA_DE_VARIABLES`; al arreglarlos, L8 borra esas entradas. |
| Deuda sin carril | `TODO` | 18 archivos más con variables inexistentes (sobre todo `--f-mono`; también `--color-primario`, `--sh-1`, `--t-lg`, `--surface-3`…). Listados en `DEUDA_DE_VARIABLES` como `deuda sin carril`. |

## Evidencia

```text
$ python3 scripts/verificar_frontend.py backoffice   (antes del arreglo de roles-internos)
  FALLA · var(--x) solo con tokens o propiedades declaradas [...panel-de-solicitudes-de-rol.ts:48 --borde-tarjeta,
          ...:48 --fondo-tarjeta, ...:51 --f-mono, ...pantalla-roles-internos.ts:89 --f-mono, ...formulario-de-rol.ts:45 --borde-tarjeta, ...:48 --f-mono]
1 FALLAS
$ python3 scripts/verificar_frontend.py backoffice   (después)
  DEUDA · 73 var(--x) sin definir ya registradas en DEUDA_DE_VARIABLES: [...]
TODO OK
$ npx playwright test e2e/visual-l5-visuales-rotos.e2e.ts   (después)
  12 passed (12.1s)
$ yarn workspace @aportaya/tokens test:front
 Test Files  4 passed (4)
      Tests  52 passed (52)
$ npx ng test --include roles-internos/** catalogo/** usuarios-internos/** --watch=false
 Test Files  18 passed (18)
      Tests  74 passed (74)
$ yarn workspace @aportaya/backoffice test:front
 Test Files  224 passed (224)
      Tests  1632 passed (1632)
EXIT 0
```

- Capturas antes/después (32 imágenes, no versionadas): página privada https://claude.ai/artifact/TJwpVwb8nLY3THVxb1BqMr
  (el dueño la comparte desde su menú). Se regeneran con
  `CAPTURAS_L5=<dir> npx playwright test e2e/visual-l5-visuales-rotos.e2e.ts` desde `apps/backoffice`.

## No cubierto

- El backend real: las pantallas se ejercitaron contra un doble (`page.route` con datos sintéticos; el catálogo es el
  JSON generado). La integración con `identidad` y `auditoria` reales no se ejercitó.
- El botón «Crear usuario» se pintó habilitado quitando `disabled` en la prueba, no llenando el formulario: se prueba el
  token, no el flujo de alta.
- Tablet no se capturó (el pedido fija escritorio y móvil).
- La app Flutter (`tokens.dart` se regenera, pero `backofficeOscuro` solo lo usa el backoffice).
- Otros usos de `--accent` en oscuro (`punto`, `progreso`, `foco-de-tutorial` de `@aportaya/ui`) cambian de blanco a
  verde; no se capturaron uno por uno.

## Desvíos del plan

- Se agregó `apps/backoffice/e2e/visual-l5-visuales-rotos.e2e.ts` (archivo nuevo, solo de L5) para que las capturas se
  puedan reproducir; no estaba en la lista de archivos del carril.
- `pantalla-roles-internos.ts` también usaba `--f-mono`: se corrigió (está en `roles-internos`, solo CSS).
- El control 8 no hace fallar lo ya roto fuera de L5: lo lista en `DEUDA_DE_VARIABLES` con dueño. Si fallara, el
  verificador quedaría en rojo en `dev` para las otras 7 sesiones. Un nombre nuevo, aun en esos archivos, sí falla.

## Riesgos residuales

- `DEUDA_DE_VARIABLES` puede quedar vieja: si alguien arregla un archivo y no borra su entrada, la entrada sobra pero no
  oculta nada nuevo (la tolerancia es por nombre de variable).
- El control 8 acepta una variable si **algún** componente la declara (propiedades que el padre pasa al hijo, como
  `--tamano-simbolo`); un nombre declarado en un lugar y usado por error en otro no se detecta.

## Decisiones y ambigüedades

- A0 · «Crear usuario se ve sin texto legible»: **no se reprodujo en `dev`**. Con tema oscuro del sistema y con
  `data-theme='dark'` manual el botón salía `#FAFAFA` con texto `#1D1D1F` (16:1). Se aplicó igual la decisión pedida
  (verde de marca, texto oscuro). Confirmar con Pablo en qué navegador o estado se vio ilegible.
- A1 · «8 casos» de frases sueltas: el barrido encontró 153 párrafos que abren con nombre de columna. El arreglo es del
  generador y cubre todos. Confirmar con Pablo.
- A2 · Unir vs conservar como código: la pantalla no interpreta Markdown, así que las comillas invertidas se verían
  crudas; se eligió unir al párrafo anterior. Después de una viñeta el párrafo queda aparte, y los subtítulos en negrita
  (`**`hashAnterior` — encadenamiento.**`) también. Confirmar con Pablo.
- `accentInk` = `ink` (#10231A), el mismo par que `verdeSolido`/`sobreVerdeSolido` del tema oscuro base.
