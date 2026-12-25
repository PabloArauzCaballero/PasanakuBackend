# Plan — El correo se reparte por prioridad y no pasa su tope

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e12b-correo-verificado` (PR #1070)
- Resultado observable: cuando los correos del día se acaban, los avisos de seguridad siguen saliendo y los obligatorios esperan sin perderse
- Kill-test: con el tope lleno, un aviso de seguridad no sale, o un obligatorio termina en la cola muerta

## Alcance
- IN: reparto en tres prioridades, tope configurable de 24 horas, parte reservada, alarma al 70 %, reintento sin gastar intentos
- OUT: un proveedor de envío masivo; contar los códigos e invitaciones que manda `identidad` por la misma casilla
- Ambigüedades registradas: ver el reporte

## Hallazgos
- `CU83` gastaba un intento con cada rechazo por cuota: a los pocos, el aviso iba a la cola muerta y se perdía.
- Google cuenta 24 horas corridas y corta toda la casilla, también para los códigos de ingreso.

## H1 — Reparto y tope
**CA:** la seguridad sale siempre; lo demás no ocupa su lugar. **DoD:** la tabla y la regresión de `notificaciones`. **Estado:** HECHO
### H1.S1 — Servicio
**CA:** nada se pierde. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tres prioridades; lo que solo confirma queda en la app | nueve casos | `PrioridadDelCorreoTest` → verde | HECHO |
| H1.S1.M2 | Tope de 24 horas con parte reservada | con el tope lleno sale el de seguridad y el otro espera | `CU83TopeDeCorreoTest.topeDiario` → verde | HECHO |
| H1.S1.M3 | El corte de Google no gasta intentos | seis rechazos y sigue en la cola | `CU83TopeDeCorreoTest.gmailCortaPorCuota` → verde | HECHO |
### H1.S2 — Operación
**CA:** alguien se entera antes de llenarse. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Alarma ALR-05 con su procedimiento | con 350 de 500 suena; con 349, no | `AlarmasContratoTest` y el detector contra la base | HECHO |
| H1.S2.M2 | Variables en el compose y la guía | generador en verde | `generar_compose.py --coolify` → 0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se carga la llave de contacto antes que esto | salen todos los avisos y Google corta la casilla | la guía dice que esto va primero |
