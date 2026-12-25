# Plan — Paso de CI: el catálogo de operaciones no puede desfasarse del OpenAPI

- Fecha: 2026-11-30 · Repos afectados: PasanakuBackend (`.github/workflows/ci.yml`, `docs/Arquitectura/dependency-impact.yaml`) · Predecesor: #550 (regeneró el catálogo tras ~11 000 líneas de desfase)
- Resultado observable: si un PR cambia un OpenAPI (o el generador, o el propio catálogo) y los catálogos comprometidos no coinciden con lo que genera `scripts/generar_catalogo_operaciones.py`, la CI falla con un mensaje que dice qué comando correr y qué archivos commitear.
- Kill-test: modificar a propósito una descripción de un OpenAPI sin regenerar ⇒ el paso falla con el mensaje; con el repo al día ⇒ pasa.
- Decisión: Pablo (relay 2026-11-30): «sí al paso de CI que compare catalogo-operaciones.json/operaciones.json con el OpenAPI, como el de Postman».

## Descubrimiento (hechos)
- El paso hermano es «Contrato Postman generado desde OpenAPI sin divergencia» en el job `contratos` (`.github/workflows/ci.yml`, ~línea 280): instala PyYAML, regenera y `git diff --exit-code -- postman/`.
- El job `contratos` corre si `contracts` o `frontend` son `true`; `contracts` se define en `docs/Arquitectura/dependency-impact.yaml` como `servicios/*/src/main/resources/openapi/**`, `clientes/**`, `postman/**`. Un PR que solo toque el generador o los catálogos NO lo dispararía.
- El generador es determinista (dos corridas = mismos bytes; `glob` ordenado, `scripts/generar_catalogo_operaciones.py:311`) y escribe tres archivos: `servicios/auditoria/.../catalogo-operaciones.json`, `apps/backoffice/.../operaciones/dominio/operaciones.json` y `.../flujos/dominio/flujos.json`. Sus entradas son los OpenAPI y `docs/entidades` (vía `scripts/modelo.py`).

## Alcance
- IN: un paso nuevo en el job `contratos`; ampliar `contracts` con el generador y los tres archivos generados; evidencia de que falla y de que pasa.
- OUT: cambiar el generador; hacer que el job dispare por cambios en `docs/entidades` (alargaría la CI para todo cambio de entidades; queda declarado); tocar los catálogos (ya al día tras #550).

## H1 — Paso de CI contra el desfase
**CA:** Dado el repo al día, el paso pasa; dado un OpenAPI cambiado sin regenerar, falla con el comando exacto a correr.
**DoD:** el bloque `run` del paso, extraído del YAML y ejecutado en local, pasa (exit 0) con el repo al día y falla (exit 1, mensaje) con un OpenAPI alterado · CI del PR en verde. **Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Paso en el job `contratos` con mensaje accionable | falla con el comando de regeneración | ejecución local del bloque `run` | HECHO |
| H1.S1.M2 | Ampliar `contracts` (generador + 3 archivos generados) | el job dispara por esos cambios | `detectar_cambios.py --base/--head` sobre una rama de prueba | HECHO |
| H1.S1.M3 | Kill-test: OpenAPI alterado ⇒ falla; repo al día ⇒ pasa | salida pegada | `evidencia/kill-test.txt` | HECHO |
| H1.S1.M4 | Push, PR contra `dev`, CI verde, aviso a `@parent` | PR verde | checks del PR | HECHO |
## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El generador depende de algo que el runner no trae | el paso falla siempre | instalar solo PyYAML como el de Postman y probar en un venv limpio con solo PyYAML |
| Un cambio en `docs/entidades` desfasa el catálogo sin disparar el job | desfase silencioso residual | declarado en No cubierto |
