> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Los eventos salen en el orden en que se escribieron (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h14`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La tanda se publica por antigüedad | `:plataforma:comun-mensajeria:integrationTest` | 29 pruebas, 0 rojas |
| H1.S1.M2 | Los eventos de una transacción no empatan | la misma | verde |
| H1.S1.M3 | Reintentos y oyentes, informados | lectura del código | abajo |

**Por qué empataban.** `ocurrido_en` se llenaba con `now()`, que en PostgreSQL es la hora en que empezó la transacción: todos sus
eventos tenían la misma. Además, una transacción que esperó un bloqueo quedaba con hora anterior a la que la hizo esperar. Ahora
se guarda `clock_timestamp()`, la hora de la escritura. No hizo falta una columna.

## Reintentos (informe, sin cambios)
Si un evento falla, vuelve a la cola con una espera de hasta 5 minutos y **los siguientes del mismo agregado lo pasan**. Además,
cada tipo de evento va a su propio tópico: entre dos tipos distintos Kafka no garantiza orden, aunque el relevo los publique bien.

| Oyente | Si llega al revés |
|---|---|
| garantia · reverso antes que el recargo | Lo guarda y lo aplica cuando llega el recargo |
| garantia · cuota en mora ya pagada | Comprueba si todavía se debe; no abre expediente |
| nucleo-financiero · anulación o reversa antes que el asiento | Lo rechaza y reintenta; tras 6 reintentos, cerca de un minuto, va a la cola de fallos |
| nucleo-financiero · comisión devuelta antes que devengada | Igual: rechaza y reintenta |
| aportes · reverso sin pago que coincida | Queda en la bitácora para resolver a mano |
| notificaciones · aporte aplicado antes que cobrado | Reintenta |
| notificaciones · correo atrasado | Lo descarta: compara fechas |
| **identidad · verificación aprobada antes que iniciada** | **Se pierde: la marca como atendida sin activar la cuenta, y la persona queda en revisión** |

## Quién usa esa hora
| Dónde | Para qué | ¿Le cambia algo? |
|---|---|---|
| notificaciones · movimientos | La fecha del texto y si el aviso ya es viejo | No: la hora queda más cerca del hecho |
| garantia · cuotas en mora | Días desde el aviso | No: cuenta por día |
| auditoria · cambios de acceso | La fecha del registro | No |
| garantia · alerta del fondo | Una por día | No |
| grupos · períodos por reconciliar | Una ventana de segundos | No |
| comun-mensajeria | Edad del atraso y rescate de fallidos | No |

Nadie la usa para deduplicar (se hace por `event_id`), ninguna tabla se particiona por ella en el outbox y cumplimiento no la lee.
El esquema no cambia.

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
con el arreglo: 29 pruebas, 0 rojas
sin ordenar:    rojas la tanda de 100 y la transaccion de 50 (salen «37, 4, 33, 45…»)
con now():      rojas la transaccion («expected: 50 but was: 1») y la que espero un bloqueo («2, 1»)
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- La tabla de oyentes sale de leer el código; no se provocó cada caso.
- No se leyeron los oyentes de publicidad, tarifas, transparencia ni los de acuerdos y turnos de grupos.

## Desvíos del plan
- Ninguno.

## Riesgos residuales
- `clock_timestamp()` sigue el reloj de la máquina: si el reloj se atrasa entre dos escrituras, el orden se invierte.
- El orden vale entre operaciones que se turnan con un candado. Dos que no lo comparten pueden confirmar al revés de como
  escribieron, y salir así: ningún oyente puede suponer un orden general (observación de R1).
- El candado del relevo dura 30 segundos. Si una tanda tarda más, otra réplica puede publicar a la vez y adelantar eventos.
- Los eventos escritos antes de este cambio siguen empatados.

## Decisiones y ambigüedades
- `ocurrido_en` pasa a ser la hora de la escritura y no la del inicio de la transacción. También viaja en la cabecera `occurred_at`.
