# Reporte — L8 · Mapa de flujos como grafo

> **AVANCE: 25 / 26 — 96,2 %.** Actualizado por S1 el 2026-12-25: H3.S1.M9 sigue A MEDIAS — el CI de #960 publica 6 de las 8 capturas del grafo (artifact 17058429652); faltan las 2 de «móvil ajustado». Ver [../2026-12-25-s1-ci-filas/REPORTE.md](../2026-12-25-s1-ci-filas/REPORTE.md).
>
> (antes) **AVANCE: 25 / 26 — 96,2 %.** Una microtarea A MEDIAS: las capturas no están adjuntas al PR (H3.S1.M9).

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l8-mapa-de-flujos-grafo-20261212` · PR #943 (base `dev`)
- Peldaño de evidencia:
  - generador y datos: `VERIFIED` (corrido, conteos y chequeo de divergencia de CI pegados);
  - YAML: `TESTED` (`validar_flujos.py` en verde);
  - front: `VERIFIED` con prueba visual (Playwright 3 viewports × 2 temas, capturas miradas, consola sin errores) y
    regresión del backoffice en verde.
  - El trabajo queda en `VERIFIED` y no en `REGRESSION_VERIFIED`: falta publicar las capturas (regla 40) y que corra el CI del PR.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Ninguna operación con `servicio:"src"`; las 526 con su servicio real (igual a la matriz) | `python3 scripts/generar_catalogo_operaciones.py` + conteo | PASS · `evidencia/h1-h2-catalogo-final.txt` |
| H1.S1.M2 | Flujo de cada operación desde los pasos de los YAML (78 `por-paso`), si no por su servicio (409 `por-servicio`); 39 sin flujo (conversaciones y la parte de auditoria que no es gobierno de datos) | idem | PASS · idem |
| H1.S1.M3 | Decisiones solo del contrato: 0 `AP-SISTEMA-01`, 0 401/403 de relleno | `evidencia/h1-catalogo-conteos.txt` | PASS |
| H2.S1.M1 | `validar_flujos.py` acepta `huecos` (flujo) y `hueco` (caso sin prueba) como aviso | `python3 scripts/validar_flujos.py --self-test` | PASS · `self-test OK` |
| H2.S2.M1–M12 | 12 flujos nuevos; los 15 validan | `python3 scripts/validar_flujos.py` | PASS · «Sin fallas.» · `evidencia/validar_flujos.txt` |
| H2.S3.M1 | `flujos.json` con 15 flujos, 103 nodos, ninguno vacío; 0 aristas o enlaces a operaciones rotos | script en `evidencia/h1-h2-catalogo-final.txt` | PASS |
| H3.S1.M1 | `@dagrejs/dagre` 3.1.3 fijado (trae `@dagrejs/graphlib` 4.0.6); lockfile +17 líneas, solo esos dos paquetes | `yarn install` | exit 0 · `evidencia/yarn-install.txt` |
| H3.S1.M2–M5 | Tipos, layout dagre puro, grafo SVG con nodos Angular (zoom con botones y + / − / 0), lista alternativa, pantalla nueva en lugar de la lista plana | `yarn typecheck` · `ng test` dirigido | exit 0 · 13 archivos, 55 tests · `evidencia/ng-test-dirigido.txt` |
| H3.S1.M6 | 0 variables CSS inexistentes en `flujos/*` y `operaciones/*` (las 4 pedidas y otras 10) | bucle `grep` contra `packages/tokens/generado/tokens.css` | PASS (sin «FALTA») |
| H3.S1.M7 | Prueba visual 3 × 2 + nodo → ficha + zoom por teclado; capturas miradas | `yarn playwright test --config ../../docs/trabajo/2026-12-12-l8-mapa-de-flujos-grafo/visual/playwright.config.ts --trace off` | 7 passed · `evidencia/playwright-visual.txt` |
| H3.S1.M8 | Lint y verificador del front (incluye el tope de 200 líneas) | `yarn ng lint` · `verificar_frontend.py backoffice` | exit 0 · `evidencia/lint.txt` |

## A medias

### H3.S1.M9 — Capturas publicadas (regla 40 / 95.7)
- **Qué anda:** las 8 capturas existen y las miré: escritorio, tablet y móvil (más móvil «ajustado») en claro y oscuro.
  Están en `.playwright/backoffice/visual/mapa-de-flujos/` (gitignored) y se regeneran con el comando de H3.S1.M7.
- **Qué no anda:** no están adjuntas al PR ni subidas como artifact de CI. La API REST de GitHub no sube imágenes a un PR.
- **Qué falta exactamente:** arrastrarlas al PR #943, o sumar la prueba a un job de CI con `actions/upload-artifact`.
  Ese job está en `.github/workflows/`, fuera de este carril.
- **Dónde quedó:** rama `claude/l8-mapa-de-flujos-grafo-20261212`; el código compila.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguna | — | — |

## Evidencia

```text
$ python3 scripts/validar_flujos.py            (sin las líneas AVISO)
  OK    · administracion-usuarios-y-permisos.yaml: 8 pasos, 5 validos, 4 limite, 8 invalidos
  OK    · aporte-mora-cobertura.yaml: 7 pasos, 2 validos, 1 limite, 2 invalidos
  OK    · contabilidad-y-cierre.yaml: 6 pasos, 6 validos, 7 limite, 16 invalidos
  OK    · creacion-y-sorteo-grupo.yaml: 11 pasos, 7 validos, 6 limite, 7 invalidos
  OK    · entrega-del-turno.yaml: 5 pasos, 1 validos, 2 limite, 5 invalidos
  OK    · garantia-incumplimiento-cobranza.yaml: 7 pasos, 6 validos, 5 limite, 8 invalidos
  OK    · gobierno-catalogo-y-metadatos.yaml: 5 pasos, 3 validos, 3 limite, 8 invalidos
  OK    · inversiones-reserva-custodia.yaml: 8 pasos, 5 validos, 8 limite, 12 invalidos
  OK    · notificaciones-y-mensajeria.yaml: 5 pasos, 5 validos, 5 limite, 6 invalidos
  OK    · onboarding-kyc-cuenta.yaml: 8 pasos, 4 validos, 5 limite, 8 invalidos
  OK    · publicidad-y-campanas.yaml: 8 pasos, 6 validos, 4 limite, 6 invalidos
  OK    · recarga-y-retiro.yaml: 5 pasos, 3 validos, 5 limite, 5 invalidos
  OK    · reportes-y-cumplimiento-uif.yaml: 7 pasos, 4 validos, 6 limite, 11 invalidos
  OK    · tarifas-y-comisiones.yaml: 6 pasos, 5 validos, 6 limite, 8 invalidos
  OK    · transparencia-y-reputacion.yaml: 7 pasos, 5 validos, 4 limite, 8 invalidos
Sin fallas.          (33 avisos: 26 HUECO, 4 SIN CABLEAR, 3 SIN PRUEBA)
$ python3 scripts/validar_flujos.py --self-test
self-test OK

$ python3 scripts/generar_catalogo_operaciones.py && conteo
operaciones: 526 · servicio 'src': 0
asignacion: {'por-servicio': 409, 'por-paso': 78, '(sin flujo)': 39}
flujos: 15 · sin nodos: []
aristas o enlaces rotos: []

$ paso de CI «Catálogo de operaciones sin divergencia» (ci.yml:328) + matriz
divergencia exit=0
matriz exit=0

$ yarn typecheck                       → exit 0
$ ng test (flujos, operaciones, tablero/catalogo)
 Test Files  13 passed (13)
      Tests  55 passed (55)
$ yarn ng lint ; verificar_frontend.py backoffice
ng lint exit=0
verificar exit=0
$ playwright (visual/mapa-de-flujos.e2e.ts)
  7 passed (1.2m)
$ yarn test:front     (regresión)
 Test Files  227 passed (227)
      Tests  1645 passed (1645)
$ yarn test:a11y      (regresión)
 Test Files  51 passed (51)
      Tests  106 passed (106)
```
- Artifact de capturas: ninguno publicado todavía (H3.S1.M9). Las capturas locales están en
  `.playwright/backoffice/visual/mapa-de-flujos/`.

## No cubierto
- El CI del PR todavía no corrió sobre estos commits.
- La prueba visual recorre en detalle un solo flujo (`creacion-y-sorteo-grupo`, 3 × 2) más el enlace y el zoom de
  `entrega-del-turno`. Los otros 13 se ejercitan en los unitarios (los 15 tienen nodos y ningún enlace roto), sin captura
  propia.
- Sin prueba con lector de pantalla real. Hay axe en verde (`pantalla-flujos.a11y.spec.ts`) y recorrido por teclado.
- Las decisiones de cada operación muestran el HTTP de un código AP solo cuando el contrato lo escribe. Las otras 519
  quedan sin HTTP (antes eran «422» inventado).
- Los subagentes señalaron casos inválidos citados con pruebas que verifican el mensaje y no el código. Están anotados en los
  YAML (AP-CU68-04, AP-CU27-03, AP-CU33-01, AP-CU30-02, AP-CU32-04), sin reverificar uno por uno.

## Desvíos del plan
- Ver «Desvíos registrados durante la ejecución» en el PLAN:
  - 3 subagentes para los YAML;
  - 10 variables CSS inexistentes más de las pedidas;
  - `matriz.md` regenerada;
  - la prueba visual fuera de `e2e/`.
- `servicios/auditoria/src/main/resources/catalogo/catalogo-operaciones.json` cambió: lo escribe el mismo generador y CI exige
  que esté al día. No hay código Java que lo lea.
- El tipo `OperacionDelSistema` cambió:
  - `decisiones` pasa al nivel de la operación;
  - `flujo` puede ser `null`;
  - `flujo.asignacion` es nuevo.
  - El único consumidor fuera del carril (`tablero/catalogo/vista-operaciones.ts`) no usa `flujo`, y sus tests pasan.

## Riesgos residuales
- Si otro carril cambia un OpenAPI, CI va a marcar el catálogo desfasado tras el merge: hay que regenerarlo al rebasar.
- Si dos carriles tocan `yarn.lock`, puede haber conflicto. Este carril solo suma `@dagrejs/dagre` y `@dagrejs/graphlib`.
- Hallazgos de negocio que los YAML documentan y que no son de este carril:
  - Contabilidad: un día podría no cerrar nunca «cuadrado» por los endpoints reales. La conciliación exige saldos
    sellados y solo el cierre los sella. Se dedujo leyendo el código; no se ejecutó.
  - Notificaciones: `DespachoDeLaCola` está apagado por omisión, y ningún archivo de despliegue lo enciende.
  - Transparencia: nada alimenta la reputación.
  - Garantía: nada restringe ni levanta la restricción automáticamente.
  - Cumplimiento: las detecciones PCC-01 y de operación inusual no tienen disparador.

## Decisiones y ambigüedades
- **Librería de grafos: dagre 3.1.3 + SVG + nodos Angular, en lugar de @foblex/flow 19.4.0.**
  - dagre no depende de la versión de Angular y pesa 1,4 MB desempaquetado, contra 3,9 MB.
  - Con dagre, cada nodo es un `<a routerLink>` nativo, accesible por teclado y lector sin adaptar una librería pensada
    para editar.
  - Se descartó la 3.1.5 por tener menos de dos semanas (publicada el 2026-12-11).
  - Confirmar con Pablo.
- A1: los CU de cada flujo salen del YAML, no del diccionario viejo sin fuente. Algunos nombres de flujo prometen más de lo
  que hay:
  - `creacion-y-sorteo-grupo`: el orden ya no es por sorteo (ADR-059);
  - `inversiones-reserva-custodia`: no existe la inversión de la reserva;
  - `publicidad-y-campanas`: no hay referidos.
  - Se mantuvieron los ids y se declararon los huecos. Confirmar con Pablo si se renombran.
- A2: una operación que no es paso va al flujo de su servicio con `asignacion: por-servicio`, y la pantalla lo dice.
  Conversaciones queda sin flujo. Confirmar con Pablo.
- A3: decisiones solo del contrato, sin 401/403/422 de relleno. Confirmar con Pablo.
- Actores de los pasos (ANUNCIANTE, CONTABILIDAD, SOPORTE, ...): texto libre tomado de los permisos. El validador no los
  controla.
