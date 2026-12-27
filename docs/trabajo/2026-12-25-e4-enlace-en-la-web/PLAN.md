# Plan — En el navegador, la app conserva el enlace con el que se abrió

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Predecesor: la prueba por pantalla de E4
- Resultado observable: quien abre el enlace de un grupo sin tener la app llega a pedir su lugar (o al ingreso, y después al grupo), no a la portada.
- Kill-test: abrir `/g#/g/<código>` en la app web y terminar en `/portada`.

## Alcance
- IN: el primer cuadro de `lib/app.dart`. OUT: las rutas, el ingreso y el enlace en sí.

## H1 — El enlace llega
**CA:** Dado un enlace de grupo, cuando se abre en el navegador, entonces la dirección no cambia hasta que el enrutador la lee. **DoD:** prueba que falla sin el arreglo y la app real en Chromium. **Estado:** HECHO

### H1.S1 — El enlace se guarda al arrancar
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Leer el enlace antes de dibujar la apertura y dárselo al enrutador | con y sin sesión se llega al grupo; la apertura conserva su Navigator | `test/widget/enlace_en_caliente_test.dart` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cambia el enlace en caliente de iOS y Android | se perdería ahí | sus pruebas siguen en verde |
