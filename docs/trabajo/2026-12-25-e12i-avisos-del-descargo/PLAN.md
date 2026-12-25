# Plan — La persona se entera de que tiene plazo para defenderse

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e12-autenticador-20261225-h9`, encima de `-h6` · Predecesor: `-h6` (avisos de dinero)
- Resultado observable: a quien se le abre un expediente le queda un aviso en la app con el motivo, el monto, la fecha límite y
  cómo responder; se le recuerda el día anterior y se le avisa cada respuesta. `garantia` recibe la constancia de que el aviso quedó guardado.
- Kill-test: declarar un incumplimiento y que la persona no tenga ningún aviso.

## Alcance
- IN: campos que faltan en los eventos de `garantia`; dos eventos nuevos con su trabajo; avisos y constancia en `notificaciones`;
  la cuenta del plazo hábil en la plataforma; texto único para el aporte que no se pudo cobrar (pedido de E1).
- OUT (E4): el oyente de la constancia, la firmeza y el límite efectivo en `garantia`, y la pantalla de la app.
- Ambigüedades registradas: el plazo es de 5 días **hábiles** según la orquestadora; el número sale de la configuración de `garantia`.

## Hallazgos
- `garantia.incumplimiento_declarado` se publica y nadie lo escucha: el plazo corre sin que la persona se entere.
- `garantia.descargo_resuelto` y `garantia.apelacion_resuelta` no dicen de quién es el expediente.
- La firmeza se deduce y no publica nada.
- Las plantillas `DESCARGO_HABILITADO` existen, sin el monto ni cómo responder. Se les hace una versión nueva.
- `PlazoHabil` y `CalendarioDelCatalogo` ya están en la plataforma: los dos servicios pueden hacer la misma cuenta.

## Decisiones
- El plazo corre desde que el aviso se **guardó** (lo decidió E4). La fecha se calcula al guardar y vuelve en la constancia.
- La constancia sale en la misma transacción que guarda el aviso. Sin aviso guardado no hay constancia.
- Son avisos regulatorios: salen siempre, también tarde, y no se apagan.
- Un solo texto para todo aporte que no se pudo cobrar: si el neutro saliera solo con la cuenta bloqueada, avisaría el bloqueo.

## H1 — Avisos del expediente
**CA:** Dado un expediente, cuando `garantia` lo abre o lo responde, entonces la persona tiene un aviso guardado y `garantia` recibe la constancia.
**DoD:** pruebas con base real y rol `svc_notificaciones`; regresión de los dos servicios y la plataforma. **Estado:** HECHO
### H1.S1 — Eventos de `garantia`
**CA:** cada evento dice de quién es y qué plazo tiene. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `PlazoHabil.limite` en la plataforma | fin del último día hábil, hora de La Paz | `comun-dominio:test --tests *PlazoHabil*` → verde | HECHO |
| H1.S1.M2 | Persona, código, moneda y días en los eventos que ya existen | la carga cumple el pacto | `garantia:integrationTest --tests *EventosDelExpediente*` → verde | HECHO |
| H1.S1.M3 | `descargo_por_vencer` y `expediente_firme`, una vez cada uno | dos corridas, un evento | el mismo → verde | HECHO |
| H1.S1.M4 | Encender esos dos trabajos con el límite efectivo de E4 | recuerdan la fecha que leyó la persona | `garantia:integrationTest --tests *EventosDelExpediente*` sobre su rama → verde | HECHO |

### H1.S2 — Avisos y constancia
**CA:** un aviso y una constancia por hecho. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Expediente abierto: motivo, monto, fecha límite y cómo responder | el aviso los tiene | `AvisosDelExpedienteRepositorioTest` → verde | HECHO |
| H1.S2.M2 | Recordatorio, respuesta al descargo, firmeza y respuesta a la apelación | un aviso cada uno | el mismo → verde | HECHO |
| H1.S2.M3 | Constancia `notificaciones.aviso_guardado` | sale con correo y teléfono suprimidos | el mismo → verde | HECHO |
| H1.S2.M4 | Pantalla bloqueada sin monto ni «mora» | texto neutro | `AvisoEnPantallaBloqueadaTest` → verde | HECHO |
| H1.S2.M5 | Hecho publicado de nuevo por `garantia`: la constancia se repite con la fecha original | un aviso, dos constancias iguales | `AvisosDelExpedienteRepositorioTest.publicadoDeNuevo` → verde | HECHO |
| H1.S2.M6 | Publicado de nuevo con la fecha leída ya vencida: la persona recibe otro aviso con su fecha (hallazgo de R5) | dos avisos, y la constancia es la del segundo | `AvisosDelExpedienteRepositorioTest.publicadoDeNuevoConLaFechaVencida` → verde | HECHO |
| H1.S2.M7 | Con la cuenta restringida la constancia sale recién al aceptarse el correo o el push; `identidad` dice qué cuentas lo están (condición de la orquestadora) | sin envío aceptado, ninguna constancia | `AvisosDeCuentaRestringidaRepositorioTest` y `CuentasRestringidasRepositorioTest` → verde | HECHO |
| H1.S2.M8 | Los avisos entran en la bandeja con los datos más largos (error encontrado por E4 con servicios reales) | ninguno pasa de 300 caracteres | `AvisoEntraEnLaBandejaTest` → verde | HECHO |
| H1.S2.M9 | Bloqueada por seguridad: sin aviso con plazo ni constancia, y aviso nuevo al recuperar el acceso (hallazgo de R3) | cero constancias mientras no pueda entrar | `AvisosDeCuentaRestringidaRepositorioTest` → verde | HECHO |
| H1.S2.M10 | «Por vencer» y «firme» salen una vez por cada plazo, no una por expediente (P2 de R5) | misma fecha dos veces, un aviso; fecha nueva, otro | `AvisosDelExpedienteRepositorioTest.unaVezPorPlazo` → verde | HECHO |
| H1.S2.M11 | La apelación rechazada deja su constancia al recuperar el acceso (pregunta de R5) | una constancia `APELACION_RESUELTA`, recién al volver | `AvisosAlRecuperarElAccesoRepositorioTest` → verde | HECHO |

## H2 — Aporte que no se pudo cobrar, con un solo texto
**CA:** el texto no depende del motivo. **DoD:** prueba del aviso. **Estado:** HECHO
### H2.S1 — Texto
**CA:** igual para todos. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Versión nueva de `APORTE_RECHAZADO` | dos motivos, el mismo texto | `AvisosDeMovimientosRepositorioTest` → verde | HECHO |

## H3 — Cierre
**CA:** revisable por R3. **DoD:** regresión, controles y reporte. **Estado:** HECHO
### H3.S1 — Gates
**CA:** todo en verde. **DoD:** salidas pegadas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Regresión de `garantia`, `notificaciones` y `comun-dominio` | 0 fallos | suites completas | HECHO |
| H3.S1.M2 | Pactos, CU-80 y reporte | escritos | `verificar_boveda.py` → OK | HECHO |

## Simulación de lo que falta (regla 65)
SIMULACION-65: aceptado|limite|invalido, sobre el oyente de la constancia en `garantia`, que hace E4. **Aceptado:** la constancia
cumple el pacto. **Límite:** aviso repetido, correo y teléfono suprimidos. **Inválido:** evento sin persona o sin plazo.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La punta de E4 cambia | la fecha del aviso y la que se aplica podrían diferir | se vuelve a unir y se repite `EventosDelExpedienteRepositorioTest` |
| Mismos archivos que E4 | conflicto al unir | reparto acordado: yo solo los `outbox.emitir` |
