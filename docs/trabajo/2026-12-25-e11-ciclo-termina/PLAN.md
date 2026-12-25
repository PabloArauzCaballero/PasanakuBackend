# Plan — El ciclo de un grupo termina y se sabe quién ya cobró (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno (desde `dev` b95f22c96)
- Rama: `claude/e11-libro-asientos-20261225-h7`. Primero de tres PR: después van las cuotas de quien se retira y la devolución.
- Resultado observable: cuando el banco confirma la entrega de un turno, ese turno figura cobrado, el período liquidado y, tras el
  último, el grupo terminado. Quien ya cobró no puede retirarse como si no hubiera cobrado.
- Kill-test: en `dev`, un grupo de tres con las tres entregas acreditadas sigue `EN_CURSO` para siempre.

## Alcance
- IN: `entregas` (el aviso dice de qué turno y período es), `grupos` (lo escucha y marca), arreglo de lo ya pasado, consulta para D1.
- OUT: anular cuotas de quien se retira (PR 2, `aportes`); pagar la devolución (PR 3, `nucleo-financiero`); el fondo (E6, `garantia`).

## Hechos (dev b95f22c96)
| # | Hecho | Dónde |
|---|---|---|
| C1 | Nadie escribe `turno.estado = 'COBRADO'` ni `periodo.estado` en CERRADO o LIQUIDADO | búsqueda en `servicios/*/src/main` y `sql` |
| C2 | El cierre del grupo espera el último período CERRADO o LIQUIDADO | `CalendarioDelGrupoRepositorio.cerrarLosCiclosTerminados` |
| C3 | El retiro pregunta si ya cobró leyendo turnos COBRADO: siempre responde que no | `ConsultasRepositorio.yaCobroSuTurno` |
| C4 | `entregas.desembolso_acreditado` no dice el turno ni el período; `entrega_fondo` sí los tiene | `AcreditacionDePago`, `04_entregas_fondo.puml` |
| C5 | Con el período LIQUIDADO, una cuota atrasada ya no se podría pagar (`AP-CU21-04`) | `ConsultasRepositorio.periodoAdmitePago` |
| C7 | Un grupo iniciado queda `CONFORMADO` para siempre: nadie lo pasa a `EN_CURSO`. El cierre pide `ACTIVO` o `EN_CURSO`, y el retiro cree que no arrancó y promete devolver todo ya, aun a quien ya cobró | `CU69IniciarGrupo`, `CU65Retirarse` |
| C6 | Si quien tenía el turno se retiró, ese período no tiene a quién entregar | `RetiroRepositorio.retirar` deja el cupo LIBRE |

## H1 — El ciclo termina
**CA:** Dado un grupo de tres con sus tres entregas acreditadas, cuando corre el cierre, entonces el grupo queda FINALIZADO una vez.
**DoD:** pruebas con PostgreSQL y rol real, y el recorrido con servicios reales. **Estado:** HECHO

### H1.S0 — Reproducir
**CA:** se ve el hueco con servicios reales. **DoD:** salida del recorrido. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S0.M1 | Ciclo de tres personas hasta el final en `dev` | El grupo no termina | `ciclo_central_recorrido.py` y consulta | HECHO |

### H1.S1 — Marcar lo cobrado
**CA:** repetido, tardío o de otro grupo, el aviso no deja un estado falso. **DoD:** `integrationTest` de `grupos` y `entregas`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El aviso de `entregas` lleva turno y período (aditivo) | Pacto y esquema al día | `*CU28*`, `*Pacto*` | HECHO |
| H1.S1.M2 | `grupos` marca turno COBRADO y período LIQUIDADO, una sola vez | Repetido no cambia nada | `*TurnoCobrado*` | HECHO |
| H1.S1.M3 | Quien ya cobró y debe cuotas no se retira | 422 `AP-CU65-02` | `*CU65*` | HECHO |
| H1.S1.M6 | «Arrancó» sale de los períodos, no del nombre del estado; el cierre acepta los tres estados en curso | Retirarse a mitad de ciclo no es inmediato | `*CU65*`, `*CierreDelCiclo*` | HECHO |
| H1.S1.M4 | Una cuota atrasada se puede pagar aunque el período esté liquidado | 201 | `*PeriodoAdmitePago*` | HECHO |
| H1.S1.M5 | El período de un turno sin dueño cierra al pasar su fecha | CERRADO, sin entrega | `*TurnoSinDueno*` | HECHO |

### H1.S2 — Lo ya pasado
**CA:** los grupos con entregas hechas quedan al día sin que nadie escriba en la base. **DoD:** pruebas y consulta. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Consulta para D1: entregas acreditadas con turno sin marcar | Solo lectura | `evidencia/antes-de-desplegar.sql` | HECHO |
| H1.S2.M2 | Completado, apagado por omisión | Encendido marca; repetido, nada | prueba | HECHO |

### H1.S3 — Entrega
**CA:** nada se rompe y se sabe qué despierta el cierre. **DoD:** regresión, recorrido y PR. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Lista de lo que se dispara al cerrar un grupo | Acordada con E6 y E12 | REPORTE | HECHO |
| H1.S3.M2 | Recorrido real hasta FINALIZADO | Tres entregas, un cierre | recorrido | HECHO |
| H1.S3.M3 | Regresión, controles y PR | 0 fallos | suites y URL | HECHO |

### H1.S4 — Nadie cobra dos veces ni se va debiendo (hallazgos de R1 y R2)
**CA:** quien se retira recibe solo la devolución, nunca además la bolsa, y nadie se retira debiendo por una lectura vieja. **DoD:** pruebas de las tres partes y el recorrido con los otros dos pagando el período 3. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S4.M1 | `entregas` le pregunta a `grupos` quién es hoy el dueño del turno, al fondear y al ordenar | Sin dueño, ni entrega ni orden: antes, en el medio y después | `*CU133TurnoSinDueno*`, `*TitularDelTurno*` | EN CURSO |
| H1.S4.M2 | A quien se retiró y terminó cobrando no se le anuncia la devolución | 0 anuncios | `*CU65RetiroContraElCiclo*` | EN CURSO |
| H1.S4.M3 | Si ya cobró se lee dentro del retiro, con sus turnos tomados | 422 `AP-CU65-02` con la entrega entrando en el medio | ídem | EN CURSO |
| H1.S4.M4 | Con un período abierto sin sus cuotas confirmadas, el retiro espera | 422 `AP-CU65-05` | ídem | EN CURSO |
| H1.S4.M5 | El saldo de una cuota pagada en parte cuenta como lo que falta | 500 con 200 pagados: 300 | `*CU21EstadoDelParticipante*` | EN CURSO |
| H1.S4.M6 | El cierre toma solo los grupos que terminaron | Otro grupo se escribe sin esperar | `*CU65RetiroContraElCiclo*` | EN CURSO |
| H1.S4.M7 | Cadena entera por Kafka: se va uno y los otros dos pagan el período 3 | Ni entrega ni orden; el grupo termina | `ciclo_central_recorrido.py --con-retiro` | EN CURSO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cerrar grupos despierta trabajos que nunca corrieron | Avisos, reputación y devolución del fondo de golpe | Lista previa y completado apagado |
| Avisos viejos sin turno ni período | No se pueden aplicar | Los cubre el completado |
