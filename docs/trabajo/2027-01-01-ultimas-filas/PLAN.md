# Plan — últimas filas abiertas del 2027-01-01

- Fecha: 2027-01-01 · Rama: claude/f1-ultimas-filas-20270101 (desde dev, con #1300)
- Resultado observable: quien pide entrar lee lo que el organizador de verdad ve y no recibe códigos internos; el
  backoffice dice «sin medir» donde no se midió; las filas con prueba quedan cerradas.
- Kill-test: un código `REVISAR_` o `SIN_DATOS_` en la respuesta a quien postula.

## Alcance
- IN: lo de la tabla.
- OUT: entregas, Cobranza, notificaciones, garantia y restricciones, `despliegue/`, los pases, TEST.
- Supuesto: en evidencia vieja sin la marca, un valor 0.50 de afinidad se muestra «sin medir». Confirmar: dueño.

## H1 — Lo que se muestra es lo que hay
**CA:** Dado un pedido de ingreso, cuando se mira de cada lado, entonces nadie lee algo que no ocurre ni un código
interno. **DoD:** CI del PR en verde. **Estado:** A MEDIAS: falta la CI del PR en verde

### H1.S1 — Cambios y cierres
**CA:** el de H1. **DoD:** el de H1. **Estado:** A MEDIAS: falta la CI del PR en verde

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La tarjeta dice qué ve el organizador | Sin «motivos generales» | `pedido_enviado_motivos_test.dart` en CI | HECHO |
| H1.S1.M2 | Los códigos de revisión no viajan a quien postula | La evidencia los conserva | `GruposPostulacionWebTest`, `CU68MotivosSinMedirTest` en CI | HECHO |
| H1.S1.M3 | El backoffice muestra «sin medir» | Sin cambiar puntaje ni orden | `evidencia-legible.spec.ts` en CI | HECHO |
| H1.S1.M4 | Cerrar tareas-sueltas H1.S1.M1 | El dueño decidió dejar las menciones | `comun-pruebas:contractTest` en CI (decía `testBarrido`, que no mira las menciones) | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| En la Mac no se compila ni prueba | Los rojos se ven tarde | Todo se verifica en GitHub Actions |
