# Reporte — L10 · Parámetros financieros: cuatro ojos visibles

> **AVANCE: 12 / 12 — 100 %.** Peldaño del trabajo: **TESTED** (no VERIFIED: el front se probó contra un doble HTTP, no contra `tarifas` levantado).

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l10-parametros-cuatro-ojos-20261212` · PR #949 → `dev`
- Peldaño por área: backend `tarifas` **TESTED** (integración contra PostgreSQL real + HTTP); backoffice **TESTED** +
  prueba visual mirada (E2E con red simulada → a lo sumo `VERIFIED_FUNCTIONAL_ONLY` si se lo trata como funcional).

## Qué cambió y por qué

El operador creía que los parámetros no se editan. Se editan con cuatro ojos (uno propone, otro aprueba), pero la
pantalla no lo explicaba y el flujo no tenía salida si la propuesta estaba mal: **no existía el rechazo**. Se mantuvo
el cuatro ojos (decisión del dueño) y se hizo visible:

- Explicación del flujo en tres pasos arriba de la pantalla.
- Botón primario **«Proponer cambio»** en cada parámetro; si está deshabilitado (unidad sin decidir), dice por qué.
- **Bandeja «Pendientes de mi aprobación»** (lo que propuso otra persona) y aparte **«Mis propuestas en espera»**.
- **Estado** de cada versión: Pendiente · Aprobada (todavía no rige) · Aplicada (rige) · Rechazada.
- **Propuesta propia**: no se ofrece Aprobar/Rechazar; se explica que la revisa otra persona. Si igual se intenta (o el
  servidor responde AP-CU132-03), el mensaje es el mismo y claro, sin llamar al servidor cuando ya se sabe.
- **Rechazo con motivo** (10–500 caracteres) en un diálogo accesible; el motivo y quién rechazó se ven en el historial.
- Backend `tarifas` (contrato 5.1.0, aditivo): `POST /tarifas/parametros/versiones/{id}/rechazo`; `VersionDeParametro`
  suma `rechazadoPor` y `motivoRechazo`. Modelo: `version_parametro` suma `rechazado_por`, `rechazado_en`,
  `motivo_rechazo` (opcionales) y R-TAR-14 se amplía: el rechazo es de otra persona y lleva quién, cuándo y por qué.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Columnas y CHECK del rechazo en el modelo; DDL regenerado y aplicado dos veces | `python3 scripts/generar_ddl.py` · `psql -f sql/aplicar.sql` (x2) | PASS · `evidencia/H1.S1.M1-esquema-aplicado.txt`, `H1.S1.M1-deriva.txt` |
| H1.S1.M2 | Contrato 5.1.0 + modelo generado; compila | `./gradlew :servicios:tarifas:compileJava :servicios:tarifas:compileTestJava` | PASS (exit 0) |
| H1.S1.M3 | CU-132 `rechazar` contra la base real (7 casos: correcto, misma persona, bordes del motivo, reintento, ya resuelta, inexistente, CHECK de la base) | `./gradlew :servicios:tarifas:integrationTest --tests '*CU132*'` | PASS 29/29 · `evidencia/H1.S1.M3-tests-cu132.txt` |
| H1.S1.M4 | Matriz HTTP del rechazo (200, 422 AP-CU132-03, 400 motivo/campo extra, 403, 401) | `./gradlew :servicios:tarifas:webTest --tests '*RechazoDeParametroWeb*' --tests '*ParametrosWeb*'` | PASS 4/4 + 19/19 · `evidencia/H1.S1.M4-web-rechazo.txt` |
| H2.S1.M1 | Dominio: llamada de rechazo, estado visible derivado, reparto de la bandeja | `npx ng test --include='…/parametros/**/*.spec.ts'` | PASS · `evidencia/H2-specs-parametros.txt` |
| H2.S1.M2 | Bandeja «Pendientes de mi aprobación» / «Mis propuestas en espera» | ídem | PASS |
| H2.S1.M3 | «Proponer cambio» visible; explicación sin unidad / sin permiso | ídem | PASS |
| H2.S1.M4 | Propuesta propia: mensaje claro sin llamar; AP-CU132-03 traducido igual | ídem | PASS |
| H2.S1.M5 | Rechazo con motivo: error en el campo, sin doble envío, sin conexión conserva lo escrito; motivo en el historial | ídem | PASS (36/36 en la carpeta) |
| H2.S1.M6 | ≤200 líneas, sin literales, lint, typecheck, build con plantillas estrictas | `verificar_frontend.py backoffice` · `ng lint` · `yarn typecheck` · `ng build` | PASS · `evidencia/H2-estaticos.txt` |
| H2.S2.M1 | Capturas 3 viewports × 2 temas + diálogo; foco/Escape; consola sin errores; sin desborde | `npx playwright test e2e/visual-parametros-cuatro-ojos.e2e.ts e2e/visual-parametros-financieros.e2e.ts --workers=1` | PASS 37/37 · `evidencia/H2.S2.M1-e2e-visual.txt` |
| H3.S1.M1 | REPORTE, PR listo para revisión, aviso a la sesión padre | `gh api …/pulls/949` | PASS |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| — (fuera del plan) | — | Verificación de punta a punta con `tarifas` levantado detrás del gateway (sube el peldaño a VERIFIED). Ver «No cubierto». |

## Evidencia

```text
$ ./gradlew :servicios:tarifas:test :servicios:tarifas:webTest :servicios:tarifas:integrationTest --no-parallel --continue
BUILD SUCCESSFUL in 1m 10s
tarifas: tests=386 skipped=0 failures=0 errors=0          ← regresión del módulo

$ ./gradlew :servicios:tarifas:integrationTest --tests '*CU132*'
CU132CongelamientoTest 5/5 · CU132RechazoTest 7/7 · CU132Test 12/12 · CU132VigenteTest 5/5

$ npx ng test --include='src/app/rutas/configuracion/**/*.spec.ts'     (incluye configuracion.a11y.spec.ts)
Test Files  14 passed (14) · Tests  79 passed (79)

$ npx playwright test e2e/visual-parametros-cuatro-ojos.e2e.ts e2e/visual-parametros-financieros.e2e.ts --workers=1 --trace off
37 passed (1.6m)

$ python3 scripts/verificar_criterios.py   → Sin divergencias entre la boveda y el codigo.
$ python3 scripts/verificar_boveda.py      → TODO OK
$ python3 scripts/verificar_matriz_negativa.py → tarifas con= 11 huecos= 0 · TOTAL huecos=0
$ python3 scripts/generar_gateway.py --verificar · verificar_pruebas_web.py · verificar_seguridad.py · validar_flujos.py → exit 0
$ python3 scripts/generar_postman.py · generar_catalogo_operaciones.py · yarn workspace @aportaya/simulado build → regenerados y commiteados
```

**Fallo encontrado y corregido (regla 80.4):** la primera corrida de `CU132RechazoTest` falló en
`laBaseLoExige`: la base aceptaba `RECHAZADA` sin motivo. Reproducido a mano contra la base de desarrollo
(`UPDATE 1`). Clase `PRODUCT_BUG`: `char_length(btrim(NULL)) BETWEEN 10 AND 500` es NULL y un CHECK NULL pasa. Se
agregó `motivo_rechazo IS NOT NULL` en `docs/Restricciones.md`, se regeneró y la misma reproducción da
`violates check constraint "ck_version_parametro_rechazada_completa"`.

**Fallos de prueba por el cambio intencional (`TEST_BUG`, sin debilitar):** la spec vieja buscaba el texto de la
alerta «dos sesiones» (reemplazada por la explicación del flujo; ahora se asierta el texto nuevo, que sigue diciendo
que revisa otra persona) y llamaba a `aprobar` (movido a `revision.aprobar`). El E2E visual viejo buscaba
`getByText('6.000000')`, que ahora aparece también en la bandeja; se acotó a la región «Propuestas pendientes».

**Capturas:** generadas por `e2e/visual-parametros-cuatro-ojos.e2e.ts` en `.playwright/backoffice/visual/l10/`
(ignorado por git, regla 95.7.1): `datos.{movil,tablet,escritorio}.{light,dark}.png` y
`rechazo-error-de-campo.{movil.dark,escritorio.light}.png`. **Miradas**: escritorio claro, tablet oscuro, móvil oscuro
y móvil claro (historial), y los dos diálogos. Artifact de CI: ninguno publicado desde esta sesión (no hay subida de
adjuntos por la API disponible); se regeneran con el comando de arriba.

**Dinero (regla 91.6):** el cambio no calcula, mueve ni asienta importes: no genera asientos ni cuadre (SKIP). La
idempotencia del rechazo sí se probó (`CU132RechazoTest.reintentoIdempotente`: mismo id, mismo motivo, sin segunda
escritura; la precondición `estado = 'PROPUESTA'` va en el `UPDATE`).

**Seguridad (regla 90.6):** amenaza — que quien propuso apruebe o rechace lo suyo, o que cualquiera rechace.
Controles — `@Permiso("TARIFARIO_ADMINISTRAR")` (`TarifasController.java`, `rechazarVersionDeParametro`),
`CuatroOjos.segundaFirma` en `ParametrosWeb.rechazar`, re-chequeo en `CU132RegistroDeParametros.rechazar` y CHECK
`ck_version_parametro_rechazo_cuatro_ojos` en la base. Pruebas — `RechazoDeParametroWebTest` (403, 401, 422, 400 con
`rechazadoPor` en el cuerpo) y `CU132RechazoTest.laBaseLoExige`. El front no es barrera: oculta botones, el servidor
decide. Sin PII en logs: solo ids de versión en la traza.

**Saltos entre servicios (regla 98.8):** el rechazo no cruza servicios. El único contrato consumido por otros
(`GET /tarifas/parametros/{codigo}/vigente`, garantía y entregas) suma dos campos opcionales; ambos consumidores
deserializan en records con 1 y 3 campos de los 9 que ya venían, así que toleran campos desconocidos. El test de pacto
del productor (`ParametrosWebTest.pactoConLosConsumidores`) sigue verde.

## No cubierto

- Camino real de punta a punta: backoffice → gateway → `tarifas` → PostgreSQL. El front se probó contra un doble del
  contrato 5.1.0 (correcto, límite e inválido, regla 65); el backend, contra la base real. Falta verlos juntos.
- Lector de pantalla real sobre el diálogo de rechazo (se verificó rol, nombre, foco atrapado, `Escape` y vuelta del
  foco con Playwright; no con NVDA/VoiceOver).
- Nombres de operadores: en las capturas, «mi» id (`e2e-operador`) sale «Operador no disponible» porque el doble de
  identidad no lo resuelve; con datos reales lo resuelve identidad.
- Las suites de `garantia` y `entregas` no se corrieron (su contrato consumido no cambió de forma incompatible).

## Desvíos del plan

- Backend en `servicios/tarifas`, no en `nucleo-financiero`.
- Archivos tocados fuera de `parametros/**` (todos imprescindibles para el flujo o exigidos por los gates de CI):
  `configuracion/dominio/cu132-parametros.ts` (dominio exclusivo de esta pantalla) ·
  `apps/backoffice/e2e/visual-parametros-financieros.e2e.ts` y nuevo `visual-parametros-cuatro-ojos.e2e.ts` ·
  `docs/entidades/11_tarifas_comisiones.puml` · `docs/Restricciones.md` · `docs/CasosDeUso/CU-132 …md` ·
  `scripts/generar_ddl.py` (`COLUMNAS_AGREGADAS`) · `scripts/metadata_enriquecida.json` · `sql/**` (generado) ·
  generados compartidos: `servicios/auditoria/…/catalogo-operaciones.json`,
  `apps/backoffice/…/sistemas/operaciones/dominio/operaciones.json`, `postman/coleccion|humo/tarifas.*`,
  `clientes/dart/tarifas/lib/aportaya_cliente_tarifas.dart`, `packages/simulado/ejemplos/tarifas/rechazarVersionDeParametro.json`.
- **No** se tocó `configuracion/textos.ts` ni `configuracion.routes.ts`: los textos nuevos viven en
  `parametros/textos-cuatro-ojos.ts`.

## Riesgos residuales

- Conflicto probable con L9 (tarifario) en `tarifas.yaml` (versión 5.1.0 y changelog), `TarifasController.java` y
  los catálogos generados. Resolver regenerando (`generar_catalogo_operaciones.py`, `generar_postman.py`).
- Un CHECK nuevo se valida sobre filas existentes: si alguna base tuviera una `RECHAZADA` hecha a mano sin motivo,
  `aplicar.sql` fallaría. No había flujo que las produjera; conviene contar antes de desplegar:
  `select count(*) from tarifas.version_parametro where estado='RECHAZADA' and motivo_rechazo is null`.
- «Aplicada» se deriva con el reloj del navegador; un reloj desfasado puede mostrar «Aprobada» unos minutos de más.

## Decisiones y ambigüedades

- A1 · Quién rechaza: otra persona con `TARIFARIO_ADMINISTRAR`; quien propuso no rechaza lo suyo (retirar una
  propuesta propia queda fuera). **Confirmar con Pablo.**
- A2 · «Aplicada» no es un estado guardado: APROBADA con `vigenteDesde <= ahora`. «Aprobada» = aprobada con vigencia
  futura. **Confirmar con Pablo.**
- A3 · Motivo obligatorio, 10 a 500 caracteres; nuevo código AP-CU132-07 para motivo solo de espacios. **Confirmar con Pablo.**
- El modo consulta (sin permiso) es defensivo: hoy la ruta exige `TARIFARIO_ADMINISTRAR`. Si el dueño quiere que
  otros roles vean la pantalla, hay que abrir la guardia de ruta y el `GET` del catálogo (fuera de este carril).
