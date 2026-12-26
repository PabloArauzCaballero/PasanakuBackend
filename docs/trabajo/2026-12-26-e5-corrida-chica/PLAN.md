# Plan — Corrida chica para TEST, paso 1

- Fecha: 2026-12-26 · Repos afectados: este · Predecesor: última unión, `61372503e`
- Resultado observable: una sola punta con las piezas del paso 1, compilada y probada.
- Kill-test: `git merge-base --is-ancestor <pieza> HEAD` falla para alguna pieza de la lista.

## Alcance
- IN: 285, 296, 262 (partes 2 y 3), 300, 299, 281, guion del operador, guía que no se baja; después el texto de AP-CU11-25, la versión de contrato de la app y el extracto corregido. La 302 solo si llega con vistos.
- OUT: 224 y lo que va al paso 2. Sin PR ni CI hasta el aviso de F1.
- Ambigüedades registradas: ninguna.

## H1 — La punta única
**CA:** Dada la última unión, cuando se suman las piezas, entonces todas quedan y nada de la base se pierde. **DoD:** controles, Java, web y app en verde. **Estado:** A MEDIAS
### H1.S1 — Unir y probar
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir ocho piezas | todas son antecesoras de la punta | `git merge-base --is-ancestor` | HECHO |
| H1.S1.M2 | Regenerar dos veces | ningún generado cambia | `scripts/regenerar.sh` | HECHO |
| H1.S1.M3 | Controles de scripts | sin fallas | `gates.sh` | HECHO |
| H1.S1.M4 | `chat-socios`: tipos, lint, build y pruebas | en verde | `ng test` | HECHO |
| H1.S1.M5 | Java: `check` completo e integración de los servicios tocados | en verde | `./gradlew check` | A MEDIAS |
| H1.S1.M6 | Portal y backoffice: tipos, lint, build y pruebas | en verde | `ng build`, `ng test` | A MEDIAS |
| H1.S1.M7 | App: análisis y pruebas | en verde | `flutter analyze`, `flutter test` | TODO |
| H1.S1.M8 | Sumar AP-CU11-25 y la versión de contrato de la app | unidas y probadas | ídem | TODO |
| H1.S1.M9 | Sumar el extracto corregido, con visto de R2 | unido y probado | ídem | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Volver a unir el extracto no trae lo ya revertido | faltaría la mitad del cambio | revertir primero el revert |
