# Plan — Avisar que se apagó el pago automático

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e12n-avisos-apagados` · Origen: condición 162
- Resultado observable: quien tenía encendido el pago automático se entera, una sola vez, de que tiene que pagar su cuota
- Kill-test: una persona con dos grupos recibe dos avisos, o uno a las 00:30

## Alcance
- IN: el aviso de `aportes.pago_automatico_apagado` (#1052); a dónde abre «cobré mi turno»; buscar quién ofrece el pago automático
- IN (agregado por F1): la frase del inicio del sitio que se podía leer como cobro automático
- OUT: `aportes` (E1); textos de otras ejecutoras
- Ambigüedades registradas: ver el reporte

## Hallazgos
- El oyente, la plantilla y la cola de fallidos ya estaban en #1114; salía uno por grupo, se podía apagar y no iba por correo.
- El evento sale a las 00:30, uno por participación; todos los de una corrida comparten la correlación.
- Un aviso obligatorio sale a cualquier hora: este no puede sonar a las 00:30.
- Encender el pago automático hoy se rechaza (AP-CU21-16) y no hay pantalla: «volvé a activarlo con tu código» sería falso.

## H1 — El aviso llega
**CA:** dado un pago automático encendido, cuando se apaga, entonces la persona recibe un aviso que no puede desactivar. **DoD:** la tabla. **Estado:** HECHO
### H1.S1 — Aviso
**CA:** uno por persona, de día. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Uno por persona | dos grupos en la misma corrida, un aviso; repetido, uno | `AvisosQueFaltabanRepositorioTest` → verde | HECHO |
| H1.S1.M2 | No se puede apagar y respeta el horario | con la baja puesta sale; a las 03:00 espera a las 8:00 | el mismo → verde | HECHO |
| H1.S1.M3 | No se pierde si llega tarde | de hace tres días sale igual por el teléfono, o por correo si no hay | el mismo → verde | HECHO |
| H1.S1.M4 | «Cobré mi turno» abre la bandeja | no lleva a unos movimientos donde esa plata no está | suites de `notificaciones` → verde | HECHO |
| H1.S1.M5 | Nadie ofrece hoy el pago automático | lista de lugares, con dueña | búsqueda en `dev` → reporte | HECHO |

## Simulación de lo que falta (regla 65)
SIMULACION-65: aceptado|limite|invalido, contra el doble `pactos-en-camino/aportes-notificaciones-pago-automatico-apagado.json`, comparado con `ApagarPagosAutomaticos` de #1052.
**Aceptado:** el ejemplo. **Límite:** dos grupos, repetido, de hace tres días, de noche. **Inválido:** sin persona.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #1052 cambia el evento | el aviso no sale | la prueba pasa a leer el pacto real cuando exista |
