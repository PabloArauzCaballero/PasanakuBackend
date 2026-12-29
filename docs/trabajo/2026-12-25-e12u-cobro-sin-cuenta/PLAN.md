# Plan — Avisar a quien le toca cobrar y no tiene cuenta de cobro

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e12h-entrega-en-espera` · Origen: condición 170 (la encontró A1)
- Resultado observable: quien no puede recibir su turno porque le falta la cuenta se entera antes, cuando el pozo ya espera y una vez más a los tres días
- Kill-test: el pozo espera por falta de cuenta y la persona no recibió nada

## Alcance
- IN: `entregas` (escuchar el período abierto, mirar la cuenta, publicar `entregas.cobro_sin_cuenta`); `notificaciones` (cinco avisos, retirar los que quedaron en cola); destino «Mi cuenta de cobro» en la app
- IN (agregado por la orquestadora): la marca de la regla 65 en el plan del simulador de costos
- OUT: `grupos`, `identidad`; el alta de la cuenta; la condición 169 (E4)
- Ambigüedades registradas: ver el reporte

## Hallazgos
- `DesembolsoAutomatico` espera con `ESPERA_DESTINO` y solo lo escribe en la bitácora.
- `grupos.periodo_abierto` ya trae la fecha y la moneda; `entregas` no lo escuchaba. No hace falta tocar `grupos` ni la base.
- Regla acordada con E18 y la orquestadora: el aviso depende **solo** de si hay una cuenta apta. No consulta retenciones: callar también delataría.
- La copia local del turno conserva a quien se retiró: se le pregunta a `grupos` antes de avisar.

## H1 — Se entera a tiempo
**CA:** dado un turno sin cuenta apta, cuando faltan pocos días, cuando el pozo queda esperando y tres días después, entonces la persona recibe un aviso cada vez, y ninguno más. **DoD:** la tabla. **Estado:** HECHO
### H1.S1 — `entregas` publica
**CA:** una vez por período y momento. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Seguimiento por período | el evento repetido no lo duplica; un pozo que ya esperaba también entra | `CobroSinCuentaRepositorioTest` → verde | HECHO |
| H1.S1.M2 | Antes, retenido y recordatorio | con cuenta apta no sale, aunque se haya cargado recién; con el pago pedido tampoco | el mismo → verde | HECHO |
| H1.S1.M3 | Cuenta en espera de seguridad o sin verificar | dice desde cuándo, o que falta verificarla; no pide cargar otra | el mismo → verde | HECHO |
| H1.S1.M4 | Lo avisado vale para esa persona (revisión de R2) | si el turno pasa a otra después de cualquier aviso, la nueva empieza de cero | `CobroSinCuentaOtroTitularRepositorioTest` → verde | HECHO |
| H1.S1.M5 | Los períodos vencidos sin pozo completo no ocupan lugar (revisión de R2) | con tanda 1 y seis vencidos, sale el que espera | el mismo → verde | HECHO |
### H1.S2 — `notificaciones` avisa
**CA:** obligatorio, sin importe, abre «Mi cuenta de cobro». **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Cinco avisos | repetido, uno solo | `AvisosDeCobroSinCuentaRepositorioTest` → verde | HECHO |
| H1.S2.M2 | Lo que quedó en cola se retira | si el pago se pidió o la cuenta se cargó, no suena | el mismo → verde | HECHO |
| H1.S2.M3 | La app acepta el destino | la ruta abre; otra parecida, no | prueba de `ruta_del_aviso` → verde | HECHO |
### H1.S3 — Cierre
**CA:** nada roto alrededor. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Recorrido con los dos servicios y Kafka | con `notificaciones` apagado no se pierde ni se repite | `evidencia/recorrido.txt` | HECHO |
| H1.S3.M2 | Regresión | 0 fallos | suites, barrido y controles | HECHO |

## Simulación de lo que falta (regla 65)
SIMULACION-65: aceptado|limite|invalido. Doble de `grupos` para el titular (`DoblesDelPozo.Titulares`) y del evento `grupos.periodo_abierto`, con el ejemplo de su pacto real.
**Aceptado:** titular vigente. **Límite:** cuenta que sale de la espera hoy; aviso el último día. **Inválido:** `grupos` no responde; evento sin fecha.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El aviso promete una fecha de cobro | falso si hay otra espera | el texto solo habla de la cuenta |
| Choque con la condición 169 | dos cambios en el mismo barrido | trabajo y repositorio nuevos, aparte |
