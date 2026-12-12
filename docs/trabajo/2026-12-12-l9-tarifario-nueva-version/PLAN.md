# Plan — L9 · Tarifario: «Nueva versión»

- Fecha: 2026-12-12 · Repos: PasanakuBackend · Rama: `claude/l9-tarifario-nueva-version-20261212` · Base: `dev` (`0ec764e9`)
- Resultado observable: una persona con `TARIFARIO_PUBLICAR`, en Configuración › Tarifario, pulsa «Nueva versión» en la
  fila VIGENTE, completa el formulario (nombre, tipo de cambio, preaviso, acta, publicación, aviso) y al enviar ve la
  versión siguiente en el historial como «En preaviso» con su fecha futura de entrada en vigencia; al recargar sigue ahí.
- Kill-test: enviar el formulario y recargar: si la versión `v+1` no aparece en `GET /tarifas/tarifarios`, no está hecho.

## Hallazgos (fase 1)

- `POST /tarifas/tarifarios` (`publicarTarifario`, `tarifas.yaml:332`) YA existe: clona la base → `BORRADOR` →
  `EN_PREAVISO` en la misma transacción, con `Idempotency-Key` (`CU34PublicarTarifario.java:58`). La vigencia futura es
  `ahora + diasPreaviso` sólo si `tipoCambio ∈ {INCREMENTO, NUEVO_CONCEPTO}` (`EntradaEnVigencia.java:15`).
- `POST /tarifas/tarifarios/{id}/vigencia` (`ponerTarifarioVigente`) y `GET /tarifas/tarifarios` (historial) YA existen
  y la pantalla ya los usa (`pantalla-de-tarifario.ts`). **No hace falta endpoint nuevo.**
- Segundo factor: `tarifas` no exige paso de seguridad en ningún endpoint (grep `SegundoFactor` sólo en
  `nucleo-financiero`). El acto no lo exige por contrato → no se agrega en el front (sería una barrera falsa, 95.6.1).
- Defecto encontrado: publicar dos veces desde la misma base intenta crear la misma `version` → choca con
  `uq_tarifario_version_codigo` (`sql/30_indices/11_tarifas_comisiones.sql:7`) sin regla de negocio. Con el formulario
  nuevo esto es alcanzable desde la UI.
- Hueco previo (fuera de alcance, registrado): `clonar` no copia `tarifas.concepto_tarifa` de la base a la versión nueva.

## Alcance

- IN: `apps/backoffice/src/app/rutas/configuracion/tarifario/**`, `servicios/tarifas/**` (guard + contrato 5.2.0 + test),
  este directorio de trabajo.
- OUT: `configuracion/textos.ts`, `configuracion/dominio/*`, `nucleo/errores.ts` (compartidos: no se tocan; los textos y
  el mapeo de errores del formulario viven en `tarifario/`). Copia de conceptos de tarifa. Paso de seguridad.
- Ambigüedades:
  1. ¿Cómo se definen los conceptos/precios de la versión nueva? El contrato no los lleva y `clonar` no los copia.
     Supuesto: fuera de este carril. `DECISION_REQUIRED` — confirmar con Pablo / Finanzas.
  2. «borrador → programada → vigente»: el servidor pasa BORRADOR→EN_PREAVISO en una transacción; «programada» = «En
     preaviso» con fecha futura. Supuesto: se reutiliza la etiqueta existente y se explica en la ayuda.

## H1 — Backend: una sola versión siguiente por base

**CA:** Dado un tarifario con una versión siguiente ya publicada, cuando se publica otra desde la misma base con otra
clave, entonces responde 422 `AP-CU34-07` y no se escribe nada.
**DoD:** `./gradlew :servicios:tarifas:integrationTest --tests '*CU34*'` verde. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Guard en `CU34PublicarTarifario.publicar` + código `AP-CU34-07` en contrato (5.2.0, aditivo) | 2.ª publicación desde misma base → 422 | test `CU34VersionSiguienteTest` verde | HECHO |
| H1.S1.M2 | Regresión del servicio tarifas | suite tarifas verde | `./gradlew :servicios:tarifas:test` | HECHO |

## H2 — Front: formulario «Nueva versión»

**CA:** Dado `TARIFARIO_PUBLICAR`, cuando completo y envío, entonces se publica, se recarga el historial y se ve la
versión nueva; errores por campo, sin doble envío, datos preservados ante fallo.
**DoD:** typecheck + vitest dirigidos + `verificar_frontend.py backoffice`. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `nueva-version/modelo.ts`: validación pura + armado de `EntradaPublicacion` | casos correcto/límite/inválido | `vitest modelo.spec` verde | HECHO |
| H2.S1.M2 | `nueva-version/formulario-nueva-version.ts`: componente con errores por campo y mapeo de errores del servidor | envía una vez, muestra errores | `vitest formulario-nueva-version.spec` verde | HECHO |
| H2.S1.M3 | Integración en `pantalla-de-tarifario.ts` (acción en fila VIGENTE, recarga tras éxito) | botón visible sólo con permiso | `vitest pantalla-de-tarifario.spec` verde | HECHO |
| H2.S1.M4 | Gates: typecheck, tamaño ≤200, lint | sin errores | `npx tsc`/`verificar_frontend.py` exit 0 | HECHO |

## H3 — Verificación de punta a punta

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | UI → request → response → persistencia → recarga → UI con stack real | v+1 visible tras recarga | Playwright + consulta SQL pegada | HECHO |
| H3.S1.M2 | Capturas claro/oscuro en 3 viewports | capturas revisadas | `.playwright/backoffice/visual/l9/` | HECHO |

## Desvíos registrados durante la ejecución

- H2: el puerto HTTP quedó en `tarifario/dominio/publicar-tarifario.ts` (no en `nueva-version/publicar.ts`): `verificar_frontend.py` prohíbe red fuera de `dominio/`/`nucleo/`.
- H3: identidad es un DOBLE declarado (JWKS local + refresco de sesión interceptado); tarifas, PostgreSQL y el backoffice son reales.
- H1: los CU corren en `integrationTest`, no en `test` (la primera corrida en `test` no ejecutó nada).

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Stack completo no levanta en el contenedor | H3 sin evidencia real | Declarar `BLOQUEADO` con lo intentado; doble del contrato en 3 niveles en los specs (regla 65) |
| Versión nueva sin conceptos | cotizar falla tras ponerla vigente | Registrado como `DECISION_REQUIRED`, aviso en la UI |
