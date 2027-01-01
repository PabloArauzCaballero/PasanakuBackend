# Plan — aviso del resultado de la admisión y motivos solo de lo medido

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2027-01-01 · Repo: PasanakuBackend · Rama: `claude/f1-aviso-admision-20270101`, desde `dev`
- Resultado observable: quien pidió entrar a un grupo ve en su campana si lo aceptaron o no, y nadie lee motivos que el sistema no midió.
- Kill-test: resolver una solicitud y que no nazca el aviso.

## Alcance
- IN: filas H14.S1.M9 y H14.S1.M10 del plan de endurecimiento: evento, consumidor, plantillas, pactos y motor de recomendación.
- OUT: `despliegue/`, permisos, cargos y backoffice; el puntaje y el orden. La app solo cambia lo que ve quien postula.
- Ambigüedades: ninguna que bloquee.

## H1 — La persona se entera y los motivos son ciertos
**CA:** Dado una solicitud resuelta, cuando backoffice decide, entonces quien pidió entrar recibe un aviso neutro, una sola vez, y los motivos no afirman nada sin medir.
**DoD:** pruebas que fallan sin el cambio, recorrido contra la pila real y CI en verde.
**Estado:** HECHO

### H1.S1 — Aviso y motivos
**CA:** el mismo del hito. **DoD:** el mismo del hito.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El evento dice a quién avisar y cómo se llama el grupo | Lleva los campos del pacto | `CU68EventoDeResultadoTest` | HECHO |
| H1.S1.M2 | Consumidor idempotente, plantillas y campana | Un aviso por persona; el de rechazo sin puntaje ni motivos | `CU68AvisoDeAdmisionTest` | HECHO |
| H1.S1.M3 | Sin medición no se anota afinidad | Ni zona, ni monto, ni riesgo parecido, ni grupos compartidos; mismo puntaje | `CU68MotivosSinMedirTest`, `MapeoDePostulacionTest` | HECHO |
| H1.S1.M4 | Recorrido de punta a punta | Avisos nuevos: 1 y 1 | corrida 53209891792 | HECHO |
| H1.S1.M5 | La app no muestra códigos internos | Ningún código, conocido o no; sin título ni hueco si no queda nada | `pedido_enviado_motivos_test.dart` | HECHO |
| H1.S1.M6 | La campana muestra los dos avisos y abre los grupos | Texto sembrado entero; al tocar se llega a una pantalla real | `aviso_de_admision_test.dart`, `CU68AvisoDeAdmisionTest` | HECHO |
| H1.S1.M7 | Queda dicho qué se siembra y qué temas se crean | Con quién lo hace | sección «Al desplegar» del reporte | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Entorno sin las semillas nuevas | El aviso termina en la cola muerta | Sembrar antes de desplegar |
