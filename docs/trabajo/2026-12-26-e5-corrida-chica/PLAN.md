# Plan — Corrida chica para TEST, paso 1

- Fecha: 2026-12-26 · Repos afectados: este · Predecesor: última unión, `61372503e`
- Resultado observable: una sola punta con las piezas del paso 1, compilada y probada.
- Kill-test: `git merge-base --is-ancestor <pieza> HEAD` falla para alguna pieza de la lista.

## Alcance
- IN: 285, 296, 262 (partes 2 y 3), 300, 299, 281, 303, guion del operador, guía (dos arreglos), AP-CU11-25, contrato «3» de la app y tablas con otra letra. La 302 solo si llega con vistos.
- OUT: el extracto, la 224, la 306 y lo demás del paso 2. Sin CI hasta el aviso de F1.
- Ambigüedades registradas: ninguna.

## H1 — La punta única
**CA:** Dada la última unión, cuando se suman las piezas, entonces todas quedan y nada de la base se pierde. **DoD:** controles, Java, web y app en verde. **Estado:** A MEDIAS
### H1.S1 — Unir y probar
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir las piezas | todas son antecesoras de la punta | `git merge-base --is-ancestor` | HECHO |
| H1.S1.M2 | Regenerar | ningún generado cambia | `scripts/regenerar.sh` | HECHO |
| H1.S1.M3 | Controles de scripts | sin fallas | verificadores de `scripts/` | HECHO |
| H1.S1.M4 | `chat-socios`: tipos, lint y pruebas | en verde | `ng test` | HECHO |
| H1.S1.M5 | Java: pruebas de los servicios tocados | en verde | `test`, `webTest`, `integrationTest`, `testBarrido`, `contractTest` | HECHO |
| H1.S1.M6 | Portal, backoffice y `ui`: tipos, lint, build y pruebas | en verde | `ng build`, `ng test` | HECHO |
| H1.S1.M7 | App: análisis y pruebas | en verde | `flutter analyze`, `flutter test` | HECHO |
| H1.S1.M8 | Sumar AP-CU11-25 y la versión de contrato de la app | unidas y probadas | ídem | HECHO |
| H1.S1.M9 | El extracto corregido | — | — | DESCARTADO |
| H1.S1.M10 | El ticket vencido avisa sin nombrar roles | control en verde sin tocar su lista | `RutasPorRolContratoTest` | HECHO |
| H1.S1.M11 | E2E completo del backoffice en DejaVu Sans | las tres partes en verde | `correr_e2e_backoffice.sh` | HECHO (2026-12-27 sobre `1b090be67c`: 6, 610 y 597 pruebas) |

El extracto pasa al paso 2 por decisión de F1. La M11 la corre E14 sobre la misma unión.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Volver a unir el extracto no trae lo ya revertido | faltaría la mitad del cambio | revertir primero el revert |
