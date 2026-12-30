# Plan — El relevo conserva la causa de un envío vencido

- Fecha: 2026-12-30 · Repos afectados: Pasanaku · Predecesor: `2026-12-25-e10-errores-latencia`
- Resultado observable: quien mira un aviso que no salió encuentra el tipo de la falla en `ultimo_error`, no la palabra «null».
- Kill-test: congelar Kafka, relevar y leer `ultimo_error`.

## Alcance
- IN: `Relevo.marcarFallo`, su prueba contra Kafka, y las correcciones documentales pedidas en revisión.
- OUT: listar los envíos fallidos; concesiones de base; plazos del relevo.

## H1 — La causa no se pierde
**CA:** Dado un envío cuya espera vence, cuando el relevo marca el fallo, entonces queda el tipo de la excepción y nada del contenido.
**DoD:** prueba contra Kafka en rojo antes y en verde después; `testBarrido`. **Estado:** HECHO

### H1.S1 — Relevo
**CA:** el de H1. **DoD:** el de H1. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir con un envío que falla contra Kafka | queda «null» | `integrationTest --tests '*CausaDelFalloKafkaRepositorioTest'` en rojo | HECHO |
| H1.S1.M2 | Guardar el tipo cuando no hay mensaje | queda `java.util.concurrent.TimeoutException` | la misma prueba en verde, y la suite del módulo | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Congelar el broker compartido de la JVM | otras pruebas del módulo | se descongela en `finally` |
