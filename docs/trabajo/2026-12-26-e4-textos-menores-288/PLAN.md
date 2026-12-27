# Plan — Lo menor de la prueba por pantalla (condición 288)

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend (app Flutter) · Predecesor: `2026-12-25-e4-prueba-por-pantalla`
- Resultado observable: quien organiza sabe a quién acepta aunque no vea la pantalla, y quien mira un grupo sin empezar sabe cuándo se abren las cuotas.
- Kill-test: recorrer «Quién pidió unirse» con dos pedidos y leer los nombres de los botones.

## Alcance
- IN: puntos 1, 3, 6 y 7 de la 288, y un texto de «Cambiar contraseña». PRODUCCIÓN: no va a TEST.
- OUT: 2 (E2), 4 (E1) y 5 (E11).
- Ambigüedades: ninguna. El «puntaje» de un pedido es `puntaje_compatibilidad`, de 0 a 1 (`CriterioDeEmparejamiento`), no la reputación.

## H1 — La app dice lo que corresponde
**CA:** Dado cada caso, cuando se abre la pantalla, entonces el texto es cierto y se entiende. **DoD:** pruebas dirigidas, suite y goldens. **Estado:** A MEDIAS

### H1.S1 — Los cuatro puntos
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | «Aceptar» y «Rechazar» dicen a quién para el lector de pantalla | Cada botón lleva el nombre | `flutter test test/pasanaku/solicitudes_del_grupo_test.dart` → verde | HECHO |
| H1.S1.M2 | «Puntaje 0.50» pasa a «Coincide con el grupo en un 50 %» | Fuera de 0 a 1 no se muestra | la misma | HECHO |
| H1.S1.M3 | Un grupo sin empezar dice «Las cuotas se abren cuando el grupo empieza» | No pide la cuota | `flutter test test/pasanaku/aportar_obligacion_test.dart` → verde | HECHO |
| H1.S1.M4 | El borrador del alta se guarda recién con el correo confirmado | Ningún pedido antes | `flutter test test/identidad/estado_alta_test.dart` → verde | HECHO |
| H1.S1.M5 | «¿Olvidaste tu contraseña?» avisa la pausa de las salidas de dinero | Dice el plazo del servidor | `flutter test test/identidad/cambiar_clave_test.dart` → verde | HECHO |
| H1.S1.M6 | El enlace del grupo avisa si ya hay un pedido tuyo | Se ve al abrirlo | `:servicios:grupos:webTest --tests "*GruposEnlaceDelGrupoWeb*"` y `flutter test test/pasanaku/pantallas_enlace_del_grupo_test.dart` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El plazo de 24 horas es configurable en `identidad` | El texto quedaría viejo | Dice «unas 24 horas»; la fecha exacta la da la pantalla de recuperar |
