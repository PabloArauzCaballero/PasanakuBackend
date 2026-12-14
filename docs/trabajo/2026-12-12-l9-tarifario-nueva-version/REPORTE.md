# Reporte — L9 · Tarifario: formulario «Nueva versión»

> **AVANCE: 8 / 8 — 100 %.**

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l9-tarifario-nueva-version-20261212` · PR #950 (hacia `dev`)
- Peldaño de evidencia, por área: backend tarifas `REGRESSION_VERIFIED` (dirigidos + regresión del servicio + spotless) ·
  front `REGRESSION_VERIFIED` en lo unitario (suite completa del backoffice) · flujo de punta a punta `VERIFIED` contra
  tarifas + PostgreSQL + backoffice REALES **con identidad como doble declarado** (regla 65): no es la integración con la
  identidad real.

## Qué cambió y por qué

- **Sin endpoint nuevo.** `POST /tarifas/tarifarios` (`publicarTarifario`) ya creaba la versión siguiente
  (BORRADOR → EN_PREAVISO, vigencia `ahora + días de preaviso`, `Idempotency-Key`). El historial y «Poner en vigencia»
  también existían. El carril sólo agrega la UI que faltaba y un guard de backend que la UI volvía alcanzable.
- **Backend (contrato tarifas 5.2.0, aditivo):** publicar desde una base que ya tiene una versión posterior del mismo
  código responde `422 AP-CU34-07` (antes chocaba contra `uq_tarifario_version_codigo` como error de restricción). Corre
  bajo un `pg_advisory_xact_lock` por código. Un reintento con la misma clave sigue devolviendo la versión ya publicada.
  Archivos: `CU34PublicarTarifario.java`, `CambioTarifarioRepositorio.posteriorA`, `tarifas.yaml`, `CU34VersionSiguienteTest`.
- **Front:** en Configuración › Tarifario, la fila VIGENTE ofrece «Nueva versión» (sólo con `TARIFARIO_PUBLICAR`). El
  formulario (`tarifario/nueva-version/`) valida los límites del contrato, muestra cada error en su campo (incluidos
  `AP-VAL-01` → delta y `AP-CU34-03` → acta), bloquea el doble envío, conserva lo escrito ante un rechazo, previsualiza la
  fecha de entrada y avisa que la versión nueva no copia los conceptos. Al publicar recarga el historial. El puerto HTTP
  vive en `tarifario/dominio/publicar-tarifario.ts`; la clave de idempotencia se ata al intento (la base).
- **Segundo factor:** `tarifas` no exige paso de seguridad en ningún endpoint, así que el acto no lo pide y la UI no lo
  simula (una barrera sólo en la interfaz no protege nada, 95.6.1).

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 2.ª publicación desde la misma base → 422 AP-CU34-07, nada escrito; misma clave → misma versión | `./gradlew :servicios:tarifas:integrationTest --tests '*CU34*'` | PASS 28/28 — `evidencia/h1-cu34-integration.txt` |
| H1.S1.M2 | Regresión del servicio tarifas | `./gradlew :servicios:tarifas:test webTest integrationTest spotlessCheck` | PASS 83 + 89 + 207, 0 fallas — `evidencia/h1-regresion-tarifas.txt` |
| H2.S1.M1 | Validación y armado del cuerpo (correcto/límite/inválido) | `ng test …/nueva-version/modelo.spec.ts` | PASS — `evidencia/h2-front.txt` |
| H2.S1.M2 | Formulario: errores por campo, mapeo de errores del servidor, sin doble envío | `ng test …/pantalla-de-tarifario.nueva-version.spec.ts` | PASS — `evidencia/h2-front.txt` |
| H2.S1.M3 | Integración en la pantalla (acción en fila VIGENTE, recarga) | `ng test tarifario/** + configuracion/*.spec.ts` | PASS 34/34 |
| H2.S1.M4 | Gates: typecheck, eslint, ≤200 líneas, sin red en vista | `tsc` ×2 · `eslint` · `verificar_frontend.py backoffice` | EXIT 0 · «TODO OK» · regresión backoffice 1646/1646 (`evidencia/h2-regresion-backoffice.txt`) |
| H3.S1.M1 | UI → request → response → persistencia → recarga → UI, con tarifas y PostgreSQL reales | `node e2e/nueva-version.l9.mjs` | 20/20 PASS — `evidencia/h3-e2e-real.log` |
| H3.S1.M2 | Capturas 3 viewports × claro/oscuro, revisadas | mismo script | 15 capturas en `.playwright/backoffice/visual/l9/` (no versionadas) |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Conceptos/precios de la versión nueva | `DECISION_REQUIRED` (fuera del carril) | `clonar` no copia `tarifas.concepto_tarifa`: una versión publicada por acá y puesta en vigencia queda sin conceptos y la cotización no tendría con qué calcular. Cómo se cargan los precios de una versión nueva lo decide Pablo / Finanzas. La UI lo advierte en el formulario. |

## Evidencia

```text
$ ./gradlew :servicios:tarifas:integrationTest --tests '*CU34VersionSiguienteTest' --tests '*CU34Test' --tests '*CU34RechazosTest' --tests '*CU34TarifariosTest' --tests '*CU34MonedaTest'
CU34RechazosTest tests=7 failures=0 · CU34Test tests=10 failures=0 · CU34TarifariosTest tests=3 failures=0
CU34VersionSiguienteTest tests=4 failures=0 · CU34MonedaTest tests=4 failures=0
$ ./gradlew :servicios:tarifas:test :servicios:tarifas:webTest :servicios:tarifas:integrationTest :servicios:tarifas:spotlessCheck  -> EXIT=0
test: tests=83 failures=0 · webTest: tests=89 failures=0 · integrationTest: tests=207 failures=0
$ npx ng test (backoffice completo, sin a11y)
 Test Files  226 passed (226) · Tests  1646 passed (1646)
$ node docs/trabajo/2026-12-12-l9-tarifario-nueva-version/e2e/nueva-version.l9.mjs
RESPONSE 201 {"tarifarioNuevoId":"c1c2…","version":2,"estado":"EN_PREAVISO","entraEnVigencia":"2027-01-11T20:02:36Z","requierePreaviso":true}
DB GENERAL|2|EN_PREAVISO|30|true|ACTA-SINT-2026-12|true      (código|versión|estado|días|vigencia>ahora+29d|acta|tiene anterior)
UI tras recargar: "GENERAL 2 Tarifario general 2027 En preaviso BOB 11 ene 2027 …" · "GENERAL 1 Tarifario general v1 Vigente …"
RESPONSE 2.º intento 422 {"codigo":"AP-CU34-07",…}  -> mensaje en castellano, lo escrito se conserva, 0 filas nuevas
AUDITORIA_LEER: sin «Nueva versión» en la UI · POST directo al servidor -> HTTP 403
consola y red limpias en 6 combinaciones viewport×tema y en la publicación
RESULTADO: TODO PASS
```

- Artifact de capturas: **ninguno publicado**. Las 15 capturas quedaron en `.playwright/backoffice/visual/l9/` del
  contenedor de la sesión (no se versionan, regla 95.7.1) y no se pudieron adjuntar al PR desde acá. Se regeneran con
  `e2e/reiniciar-base.sh` + `e2e/nueva-version.l9.mjs`. Revisadas: formulario escritorio claro, móvil oscuro (sin desborde,
  tabla colapsada a tarjetas con la acción visible), publicada escritorio claro y rechazo AP-CU34-07 escritorio oscuro.
- Dinero (regla 91.6): publicar una versión del tarifario **no genera asientos** ni mueve fondos (no hay mayor que cuadrar
  ni contra-asiento). Idempotencia demostrada: `CU34VersionSiguienteTest.limiteMismaClave` (misma clave → mismo id, 2
  filas). El delta viaja siempre con su moneda (la de la base); sin redondeo nuevo.
- Esquema (regla 97.7): sin cambio de DDL ni de seeds. La base local se armó con `sql/aplicar.sql` + semillas, igual que CI.

## No cubierto

- Integración con **identidad real** (login + TOTP): el token lo firmó un doble JWKS local; el refresco de sesión se
  interceptó. Falta correr el mismo recorrido contra el stack con identidad (carril L2 en curso).
- El gateway Kong no participó: el proxy de `ng serve` fue directo a tarifas por prefijo `/api/v1/tarifas`.
- Kafka apagado: el evento `tarifas.tarifario_en_preaviso` quedó en el outbox; su publicación no se observó.
- Concurrencia real de dos publicaciones simultáneas con claves distintas: cubierta por el candado + índice único, sin una
  prueba de dos hilos.
- Lector de pantalla: sólo se verificó etiqueta/`aria-invalid`/`aria-describedby` por test, no con un lector real.

## Desvíos del plan

- El puerto HTTP se movió a `tarifario/dominio/` por el gate «sin red en vista».
- Los tests de CU de tarifas corren en `integrationTest`; la primera corrida con `test` no ejecutó nada (exit 0 vacío).
- Hubo que generar `packages/simulado/generado/` para que `entrada-estricta.spec.ts` corriera (ENVIRONMENT, 9 fallas
  por ENOENT en la primera corrida de regresión; en verde tras generarlo).

- Coordinación con L10 (PR #949, aviso de la sesión padre): L10 también llevaba el contrato a 5.1.0. Este carril pasó a
  **5.2.0** sin depender de #949 (sin traer su rama). Si #949 entra primero, el choque es sólo textual en `info.version` y
  el changelog de `tarifas.yaml`: se conservan las dos entradas y queda 5.2.0. Este cambio no altera ningún generado:
  `generar_postman.py` y `generar_catalogo_operaciones.py` corridos sin diferencia; YAML válido (`info.version` = 5.2.0);
  `spotlessCheck` EXIT 0. Sólo cambiaron textos de versión y comentarios; la conducta probada no cambió.

## Riesgos residuales

- Versión nueva sin conceptos (ver Pendiente): poner en vigencia una versión creada por acá deja al código sin conceptos.
- Con una versión siguiente ya publicada, «Nueva versión» sigue visible en la fila VIGENTE; el servidor la rechaza con
  AP-CU34-07 y la UI lo explica, pero podría ocultarse.
- Preexistente, fuera del carril: a 1280 px la columna fija «Acción» tapa parte de «Última simulación» (`TablaPorCursor`).

## Decisiones y ambigüedades

- «borrador → programada → vigente»: se reutiliza el estado existente EN_PREAVISO como «programada» (el servidor pasa
  BORRADOR→EN_PREAVISO en una transacción). Confirmar con Pablo.
- Segundo factor: no se agrega porque el contrato de tarifas no lo exige. Si Pablo quiere que publicar tarifario pida
  step-up, es un cambio de backend con identidad (L2). Confirmar con Pablo.
- `canalAviso` es texto libre (el contrato no publica un catálogo de canales); no se inventó una lista.
- Archivos fuera del carril: **ninguno** (no se tocaron `configuracion/textos.ts`, `configuracion/dominio/`, `nucleo/` ni
  `ci.yml`).
