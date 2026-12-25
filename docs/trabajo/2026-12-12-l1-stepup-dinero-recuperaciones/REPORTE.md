# Reporte — L1: step-up en dos pasos en actos de dinero y en recuperaciones de acceso

> **AVANCE: 10 / 10 — 100,0 %.**

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md)
- Rama: `claude/l1-stepup-dinero-recuperaciones-20261212`
- PR: #942, contra `wip/claude/stepup-dos-pasos-20261212` (esa rama no está en `dev`).
- Peldaño de evidencia: **`TESTED`** en las dos áreas.
  - El e2e corre contra un backend simulado y declarado (`page.route`), así que no llega a `VERIFIED`.
  - Falta probarlo en TEST contra identidad real, con la operadora D39.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `FirmaAtada` funciona en dos pasos sobre `DesafioEnCurso`. Ver detalle abajo. | `ng test` firma-atada.spec | PASS 7/7 · `evidencia/h1m1-firma-atada-spec.txt` |
| H1.S1.M2 | `CampoDeFirma` dice de dónde sale el código y ofrece pedirlo o reenviarlo. Ver detalle abajo. | `ng test` cuentas-destino/** | PASS 29/29 · `evidencia/h1m3-cuenta-destino-specs.txt` |
| H1.S1.M3 | Cuenta destino: «Pedir el código» valida el identificador antes de pedirlo. Los textos ya no fijan «aplicación». | idem | PASS (caso nuevo con CORREO) |
| H1.S1.M4 | `obtenerEvidenciaAtada` y `pasoDeSeguridadAtado` ya no tienen consumidores. Solo quedan sus definiciones y los specs propios. | `grep -rn` | PASS · `evidencia/h1m4-sin-uso.txt` |
| H1.S1.M5 | E2E de cuenta destino: 3 casos existentes y 1 nuevo con correo. Los del correo comprueban 1 solo desafío y la verificación `{tipo: CORREO}`. | `playwright test e2e/verificacion-cuenta-destino.e2e.ts --retries=0` | PASS 4/4 · `evidencia/h1m5-e2e-cuenta-destino.txt` |
| H2.S1.M1 | `errores-de-cuenta.ts` mapea `AP-CU08-09` al campo `codigo`. Agrega `rechazoDeFirmaDeCuenta`. Ver detalle abajo. | `ng test` acceso/** | PASS 8/8 · `evidencia/h2-acceso-specs.txt` |
| H2.S1.M2 | Aprobar una recuperación pide el código al abrir el diálogo y manda la evidencia atada. Rechazar no firma. Ver detalle abajo. | idem | PASS |
| H2.S1.M3 | E2E de aprobación con correo: desafío atado, verificación CORREO y POST con evidencia. Red sin respuestas inesperadas. | `playwright test e2e/recuperacion-con-stepup.e2e.ts --retries=0` | PASS 1/1 · `evidencia/h2m3-e2e-recuperacion.txt` |
| H3.S1.M1 | Gates: typecheck, eslint de lo tocado, `verificar_frontend` y la suite completa. | ver evidencia | PASS · `evidencia/h3m1-gates.txt` |
| H3.S1.M2 | PR #942 con salidas pegadas, pasado a listo para revisión. | `gh api …/pulls/942` | PASS |

Detalle de las filas:

- **H1.S1.M1 — `FirmaAtada`:**
  - `pedir` abre el desafío.
  - Verifica con el factor que eligió identidad.
  - Con `CodigoRecienEnviado`, avisa que el código nuevo ya va en camino.
  - Si rechazan un código de mensaje, manda uno nuevo.
  - `limpiar` olvida el desafío.
- **H1.S1.M2 — `CampoDeFirma`:**
  - Antes de pedir el código muestra un texto neutro.
  - Después usa el texto del factor, por ejemplo «…que te enviamos por correo».
  - El botón dice «Pedir el código» o «Mandarme otro código».
- **H2.S1.M1 — Errores:** `rechazoDeFirmaDeCuenta` manda `AP-CU04-*` al traductor del step-up y el resto a `errorDeCuenta`.
- **H2.S1.M2 — Aprobar una recuperación:**
  - Al abrir el diálogo pide el código, atado a `APROBAR_RECUPERACION` + id.
  - Manda `{motivo, evidenciaMfa}`.
  - Sin respuesta, conserva la evidencia.
  - Si llega `AP-CU08-09`, el error va al campo del código y se manda un código nuevo.
  - Rechazar sigue mandando solo `{motivo}`.

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Prueba en TEST contra identidad real con D39, mirando el correo recibido | TODO (fuera del alcance de esta sesión: sin acceso a TEST) | Una persona con acceso a TEST y a la casilla D39 |
| Borrar `obtenerEvidenciaAtada` y `pasoDeSeguridadAtado` de `paso-de-seguridad-v2.ts` (y sus casos en `paso-de-seguridad-v2.spec.ts`) | TODO | Ese archivo es compartido y no estaba en el lote L1. Lo hace quien tenga el archivo o el integrador. |

## Evidencia

Las salidas completas están en `evidencia/*.txt`. Resumen:

```text
$ ng test --include=src/app/rutas/sistemas/dominio/firma-atada.spec.ts
      Tests  7 passed (7)
$ ng test --include=src/app/rutas/cumplimiento/cuentas-destino/**/*.spec.ts
 Test Files  3 passed (3)
      Tests  29 passed (29)
$ ng test --include=src/app/rutas/acceso/**/*.spec.ts
 Test Files  2 passed (2)
      Tests  8 passed (8)
$ yarn playwright test e2e/verificacion-cuenta-destino.e2e.ts --trace off --retries=0
  4 passed (54.9s)
$ yarn playwright test e2e/recuperacion-con-stepup.e2e.ts --trace off --retries=0
  1 passed (43.5s)
$ yarn typecheck            → exit 0
$ yarn eslint <13 archivos> → exit 0
$ python3 scripts/verificar_frontend.py backoffice → TODO OK (ningún archivo de más de 200 líneas)
$ yarn test:front
 Test Files  228 passed (228)
      Tests  1652 passed (1652)
```

- Capturas: los PNG se generan en `evidencia/capturas-cuenta-destino/` y `evidencia/capturas-recuperacion/`.
  - Cubren 390, 768 y 1440 px, en claro y en oscuro.
  - Están en `.gitignore` (regla 95.7): no hay artifact de CI.
  - Revisé a ojo `c1-formulario-1440-light`, `c8-codigo-por-correo-390-dark`, `r1-aprobar-con-correo-390-dark` y
    `r1-aprobar-con-correo-1440-light`.
  - En las cuatro, el texto del origen se lee, el botón de enlace se ve y no hay recortes.

## No cubierto

- **Identidad real.** Todo está probado contra dobles: `HttpTestingController` y `page.route`. No está probado contra
  identidad ni contra entregas.
- **Reintento de la aprobación de recuperación tras perder la respuesta.** El cliente reusa la evidencia. En el servidor,
  `exigirStepUp` consume la evidencia antes del chequeo de repetición, así que el reintento probablemente recibe
  `AP-CU08-09`. Entonces se pide un código nuevo y aprobar de nuevo devuelve la misma solicitud, sin duplicar nada. Lo
  saqué de leer `RecuperacionesDeAcceso.java`; no lo ejecuté contra el servicio.
- **E2E fuera de mi carril.** Solo corrí los dos e2e de los archivos tocados. Ningún otro e2e ni spec referencia estas
  pantallas (lo revisé con `grep`), pero un barrido genérico de rutas podría pasar por ellas.
- **Pruebas a11y con lector de pantalla.** No las hice. El spec a11y de cuenta destino pasa (está dentro de los 29).

## Desvíos del plan

- Las microtareas se llamaban `H1.M1`, sin capa de subtarea. Las renumeré a `H<n>.S1.M<k>` para cumplir la regla 20 y
  para que `plan_status.py` las cuente.
- El spec de `FirmaAtada` encontró un bug del producto y uno del test:
  - **Producto:** el mensaje del rechazo del código se borraba mientras se pedía el nuevo. Se corrigió en `pedir`: con
    `aviso`, el error no se limpia.
  - **Test:** `switchMap` pasa el índice como segundo argumento de `op`.
- Toqué `sistemas/compartido/campo-de-firma.ts`, que no estaba nombrado en el encargo. Es la vista de `FirmaAtada` y
  sin cambiarla el campo no puede decir de dónde sale el código. Su único consumidor era cuenta destino; ahora también
  lo usa recuperaciones.

## Riesgos residuales

- **Choque con otro carril.** Si otro carril toca `campo-de-firma.ts` habrá conflicto. Su API cambió:
  - se quitó la entrada `etiqueta`;
  - `ayuda` pasó a ser opcional;
  - se agregó la salida `pedir`.
- **Texto de `errores-de-gobierno.ts`.** Para `AP-CU04-04` dice «revisalo en tu aplicación de autenticación» aunque el
  factor sea correo.
  - Con correo, `FirmaAtada` lo reemplaza enseguida por «Te enviamos uno nuevo».
  - Con SMS o WhatsApp el texto inicial queda mal hasta que llega el código nuevo.
  - El archivo no es de este carril: se anota.
- **Pantallas de entregas y retiros.** No existen en el backoffice. Cuando se creen, tienen que usar `FirmaAtada` con
  `(pedir)`.

## Decisiones y ambigüedades

- **«Pantallas de entregas y retiros».** El único consumidor de `FirmaAtada` es cuenta destino. Supuse que el alcance
  real era ese. Confirmar con Pablo.
- **Cuándo se pide el código en cuenta destino.** Supuse un botón explícito «Pedir el código», que valida el
  identificador antes de pedirlo. No se abre solo al escribir, para no mandar correos por cada cambio del campo. Con
  TOTP se puede escribir el código sin pedirlo, porque el desafío se abre al confirmar. Confirmar la UX con Pablo.
- **Recuperación.** El desafío se abre al abrir el diálogo de aprobación, igual que en `dialogo-de-acto.ts`. Rechazar
  no lleva step-up: el contrato lo marca opcional y `rechazar` no lo exige.
- **Comentarios en el código.** Los nuevos están en inglés. Los que ya estaban en castellano en las líneas sin tocar
  quedaron como estaban.
