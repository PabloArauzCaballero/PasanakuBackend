# Plan — Grupos en problemas: reemplazo y disolución operables

- Fecha: 2026-12-25 · Rama: `claude/e7-kyp-proveedores-20261225`, en commits aparte · Predecesor: E7 KYP (espera a #977 y #993)
- Resultado observable: quien opera ve qué grupos están trabados por alguien que no paga y puede reemplazarlo o disolver, y
  la plata llega a cada integrante.
- Kill-test: después de «ejecutar», ¿el cupo cambió de titular? Después de «cerrar», ¿cada integrante tiene su plata?

## Diagnóstico (leído en el código sobre `690260de1`; lo marcado **ejecutado** lo corrió A1 con los servicios reales)
La pantalla sola no destraba nada: el servidor no exige lo que pide el encargo ni produce el efecto.

| # | Qué pide CU-66 / CU-67 | Qué hace hoy | Dónde |
|---|---|---|---|
| G1 | Reemplazar solo con el incumplimiento firme (`AP-CU66-01`) | No mira el plazo ni la firmeza; ese código significa «no existe». `CU66Test` propone apenas declara | `CU66ReemplazarParticipante.proponer` |
| G2 | Acuerdo de expulsión con quórum (`AP-CU66-02`) | No lo pide ni lo guarda (`acuerdo_grupo_id` queda nulo). `grupos` retiró ese tipo de acuerdo: quedan traspaso de cupo y disolución | `GestionRepositorio.proponerReemplazo`, `TipoDeAcuerdo` |
| G3 | Al ejecutar, el cupo cambia de titular y el saliente queda expulsado | Solo pasa la fila a `EJECUTADO`; nadie escucha `garantia.reemplazo_ejecutado` | `CU66…ejecutar` |
| G4 | Dos personas y código de confirmación | La misma persona propone, aprueba y ejecuta; no se guarda quién aprobó | `aprobar`, `ejecutar` |
| G5 | Disolver con acuerdo aprobado o causal del reglamento (`AP-CU67-01`) | Alcanza con elegir una causal y escribir un motivo | `CU67DisolverGrupo.iniciar` |
| G6 | No disolver con una entrega en curso (`AP-CU67-02`) | No se comprueba | igual |
| G7 | Vista previa antes de confirmar | Calcular ya guarda. Repetir devuelve la lista vacía, y no hay consulta para volver a verla | igual |
| G8 | Una liquidación por integrante, guardada | `liquidacion_participante` existe y nadie la escribe | `DisolucionRepositorio` |
| G9 | Pagar a cada uno y dejar la cuenta en cero | Nadie paga. El cierre exige saldo cero, así que con plata en el grupo no cierra | `cerrar`, `tg_disolucion_cuadra` |
| G10 | El grupo deja de aceptar aportes | Nadie lo suspende | `grupos` no escucha la disolución |
| G12 | Disolver sin fondo de garantía | **Ejecutado:** con permiso, 404 `AP-CU67-05`, porque busca el fondo y no el grupo. Lo resuelve [ADR-100](../../Arquitectura/ADR-100%20Garantía%20conoce%20los%20grupos%20por%20un%20evento%20de%20grupos.md) | `CU67DisolverGrupo` |
| G13 | Votar la disolución desde la app | El acuerdo existe en `grupos` y la app no lo ofrece | `apps/movil` |
| G11 | Alguien del backoffice puede hacerlo | **Ejecutado:** 403 también a quien creó el grupo. `GRUPO_ADMINISTRAR` lo tiene solo `ORGANIZADOR` | semilla `10-roles-y-permisos` |

Mostrar «reemplazo ejecutado» o «disuelto» sobre esto sería informar algo que no pasó.

## Alcance (decidido por la orquestadora)
- IN: 64-A, para TEST: cerrar lo inseguro y ver el problema (H1 a H3), y el contrato de eventos de 64-B (H4).
- OUT: 64-B (el flujo completo, para producción), fondo, coberturas, reversos y MODELO_A.
- Ambigüedades: voto del grupo y roles que proponen y aprueban, a confirmar por el usuario. Supuesto provisorio: aprueba
  quien tiene `RIESGOS_GESTIONAR`; proponer sigue en `GRUPO_ADMINISTRAR`.

## H1 — Nadie sale de un grupo sin debido proceso
**CA:** Dado un expediente con el descargo abierto, cuando alguien propone, aprueba o ejecuta un reemplazo, entonces se rechaza; y ninguna persona hace dos de los tres pasos. **DoD:** suites de `garantia`. **Estado:** HECHO

### H1.S1 — Firmeza y personas distintas
**CA:** servicio y base lo exigen. **DoD:** `CU66DebidoProcesoTest`. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Firmeza al proponer, aprobar y ejecutar | `AP-CU66-07` | `CU66DebidoProcesoTest` → verde | HECHO |
| H1.S1.M2 | Tres personas distintas, con quién y cuándo | `AP-CU66-08`, R-GAR-40 y bitácora | `CU66DebidoProcesoTest` → verde | HECHO |
| H1.S1.M3 | Quien organiza no aprueba | 403 | `AdministracionDelGrupoWebTest` → verde | HECHO |

## H2 — Nada informa lo que no pasó
**CA:** Dado el interruptor apagado, cuando se ejecuta un reemplazo o se disuelve, por HTTP o por acuerdo, entonces se rechaza con un código claro y no se toca nada. **DoD:** suites de `garantia`. **Estado:** HECHO

### H2.S1 — Interruptor
**CA:** apagado por omisión en todos los entornos. **DoD:** pruebas y compose. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Ejecutar reemplazo apagado | `AP-CU66-09`, sigue aprobado, sin aviso | `CU66DebidoProcesoTest` → verde | HECHO |
| H2.S1.M2 | Iniciar, cerrar y acuerdo apagados | `AP-CU67-07`, no se preguntan cifras | `CU67ApagadaYVistaPreviaTest` → verde | HECHO |

## H3 — Ver el problema
**CA:** Dado un grupo con alguien que no paga, cuando quien opera abre «Grupos en problemas», entonces ve días, situación, a quién frena y cuánto recibiría cada integrante, sin guardar nada. **DoD:** suites, specs y capturas miradas. **Estado:** HECHO

### H3.S1 — Lectura y pantalla
**CA:** solo lee y deja rastro. **DoD:** matriz negativa y capturas. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Lista paginada, sin decir quién es la persona | Un expediente cerrado no cuenta | `CU67ApagadaYVistaPreviaTest`, `GruposTrabadosWebTest` → verde | HECHO |
| H3.S1.M2 | Vista previa que cuadra y no guarda | Ninguna fila nueva | `CU67ApagadaYVistaPreviaTest` → verde | HECHO |
| H3.S1.M3 | Pantalla de solo lectura | Sin botones que no funcionan | specs y `e2e/grupos-en-problemas.e2e.ts` → verde | HECHO |
| H3.S1.M4 | Contra los servicios reales | Mismo resultado que con el doble | `recorrido/recorrido_grupos.py` → 41 de 41 | HECHO |

## H4 — Contrato de eventos de 64-B
**CA:** cada servicio sabe qué escucha, qué hace y qué contesta. **DoD:** la tabla de abajo, revisada por E11 y E1. **Estado:** A MEDIAS (revisado; falta decidir la prorrata)

Todos llevan `event_id` y `correlation_id`. La clave de idempotencia es el identificador del caso, no el del evento. Importes como cadena
decimal con su moneda. Quien no puede hacer su parte contesta un rechazo con código; nadie deja a otro esperando.

Revisado con lo que contestaron E11 (`grupos`, `entregas`) y E1 (`aportes`, `nucleo-financiero`). Nada de esto está programado.

**Reemplazo**
| Paso | Quién emite | Evento | Lleva | Quién actúa |
|---|---|---|---|---|
| 1 | garantia | `garantia.reemplazo_solicitado` | reemplazoId, grupoId, cupoId, salienteId, entranteId, conservaOrdenDeTurno | grupos: en una transacción cambia el titular, deja al saliente `REEMPLAZADO` y republica `grupos.turnos_asignados` con el dueño nuevo y una versión mayor |
| 2a | grupos | `grupos.cupo_reemplazado` | reemplazoId, grupoId, cupoId, salienteId, entranteId | garantia: recién acá pasa a `EJECUTADO`. aportes: abre a nombre del entrante desde el período siguiente |
| 2b | grupos | `grupos.reemplazo_rechazado` | reemplazoId, codigo | garantia: pasa a `FALLIDO` y se ve en la pantalla |

- `grupos` rechaza si el turno del saliente está abierto (puede estar cobrando) o si ya cobró su turno (**provisorio**, orquestadora).
- Las cuotas ya nacidas quedan del saliente; el período en curso lo debe quien sale (**provisorio**). Ninguna se anula ni se traspasa.
- El saliente puede seguir pagando lo que debe: `grupos` no contesta «no es integrante» por sus cuotas viejas.
- Lo que aportó se le devuelve al cierre, neto de su deuda, como a quien se retira (**provisorio**).
- El pago automático no se hereda. Estado nuevo en garantia: `EJECUTANDO`. `garantia.reemplazo_ejecutado` se retira: nadie lo escucha.

**Antes de encender el interruptor (R6, P2):**
- Al ejecutar se vuelve a preguntar por quien entra. Hoy se pregunta solo al proponer: si después sale del grupo, el reemplazo se
  ejecuta igual. Con el paso 1, `grupos` lo comprueba en la misma transacción y contesta `grupos.reemplazo_rechazado`.
- Quien entra acepta. Hoy **no existe** ningún paso donde diga que sí, y se le puede asignar parte de la deuda del que sale. Hace falta
  su conformidad registrada antes de aprobar. Mientras no exista, no se ejecuta ninguno. **Provisorio** (orquestadora, 25-12): acepta
  en la app con código, viendo la cuota, las fechas que faltan, el turno que le toca y lo que debe el cupo; la invitación vence, y sin
  aceptación no hay reemplazo. **No asume deuda ajena: la debe quien sale.** Se coordina con E11, que tiene la plata de la salida.

**Disolución**
| Paso | Quién emite | Evento | Lleva | Quién actúa |
|---|---|---|---|---|
| 1 | garantia | `garantia.disolucion_solicitada` | disolucionId, grupoId | grupos: `SUSPENDIDO` |
| 2a | grupos | `grupos.grupo_suspendido` | disolucionId, grupoId, desde | aportes: deja de cobrar, sin mora ni pago automático, y vence los QR. entregas: deja de ordenar pagos |
| 2b | grupos | `grupos.suspension_rechazada` | disolucionId, codigo | garantia: la cancela |
| 3a | aportes | `aportes.grupo_en_pausa` | disolucionId | sale cuando no queda ningún pago en proceso |
| 3b | entregas | `entregas.grupo_sin_ordenes` | disolucionId | sale cuando no queda ninguna orden viva. Una ya mandada al banco todavía figura en la cuenta: sin este paso la plata saldría dos veces |
| 4 | garantia | — | — | con 3a **y** 3b lee las cifras, calcula las partes y espera a la segunda persona. Antes, no calcula |
| 5 | garantia | `garantia.liquidacion_ordenada` | disolucionId, grupoId, moneda, totalDelPozo, totalDelFondo, partes: liquidacionId, usuarioId, concepto, monto | nucleo: antes de pagar lee en `garantia` la disolución firmada; comprueba cada total contra su billetera; paga todo en un asiento o nada y cierra las billeteras del grupo |
| 6a | nucleo | `nucleo_financiero.liquidacion_pagada` | disolucionId, asientoId, totales | garantia: `PAGADA` y `CERRADA`, y emite `garantia.disolucion_cerrada`, que ya existe |
| 6b | nucleo | `nucleo_financiero.liquidacion_rechazada` | disolucionId, codigo, liquidacionId si es una sola | garantia: vuelve a `CALCULADA`, visible |
| 7 | garantia | `garantia.disolucion_cerrada` | el de hoy | grupos: `DISUELTO_ANTICIPADAMENTE`, y cierra los retiros sin anunciarlos. aportes: anula lo pendiente |
| c | garantia | `garantia.disolucion_cancelada` | disolucionId, grupoId, desde, hasta | grupos, aportes, entregas: reanudan. Las fechas se corren para todos lo que duró la pausa y nadie entra en mora por ella (**provisorio**). Solo antes del paso 5 |

- **Partes.** Entran también quienes se retiraron antes: en una disolución paga solo esta liquidación. Orden: primero completar las bolsas de
  quienes cobraron de menos, después devolver; una línea por cada cosa (`concepto`). El redondeo lo asigna `garantia`: la suma da exacta.
- **Pozo y fondo** son dos billeteras (`GRUPO`, `FONDO_GRUPO`): dos totales, nunca uno mezclado.
- **Lectura firmada.** `GET /garantia/disoluciones/{id}/liquidacion`, solo `SERVICIO_NUCLEO_FINANCIERO`: quiénes firmaron (dos personas) y las mismas
  partes. Si no contesta, núcleo no paga y reintenta. Con pacto.
- **Idempotencia.** Clave `disolucionId`: igual, devuelve lo mismo; con otras cifras, rechaza.
- **Cuentas.** Bloqueada: se acredita retenido, sin decir por qué. Cerrada: 6b nombra esa `liquidacionId` y lo resuelve Operaciones.
- **QR pagado tarde**: va a pagos sin conciliar, para devolverlo. `liquidacion_ordenada` no va a logs ni a `notificaciones`.
- `garantia` conoce el grupo por `grupos.grupo_activado` ([ADR-100](../../Arquitectura/ADR-100%20Garantía%20conoce%20los%20grupos%20por%20un%20evento%20de%20grupos.md)).
- Antes del paso 5 no puede quedar una fila abierta en `garantia.devolucion_sin_saldo` (#1012, de E6): esa plata ya tiene dueño.
- La app ofrece votar la disolución y muestra el resultado.

**Falta decidir (del usuario):** si lo que hay no alcanza, esperar a cobrar o pagar a prorrata (CU-67 dice prorrata; el código de hoy lo rechaza).

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Escribir el contrato | Cada evento con dueño y respuesta | esta sección → escrita | HECHO |
| H4.S1.M2 | Que E11 y E1 lo revisen | Lo que pidieron está en la tabla | respuesta de las dos → incorporada arriba | HECHO |

## H5 — Los tres P1 de R6 (agregado)
**CA:** Dado un reemplazo, cuando alguien lo propone, aprueba o ejecuta, entonces no es quien sale ni quien entra, el cupo y la persona son los de ese expediente y ese grupo, y hay uno solo en curso. **DoD:** suites de `garantia` y `grupos`, migración sobre filas viejas. **Estado:** HECHO

### H5.S1 — Reemplazo
**CA:** servidor y base dicen lo mismo. **DoD:** `CU66DelExpedienteTest`. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Ni quien sale ni quien entra interviene en ningún paso; si no se sabe quién entra, no se propone | `AP-CU66-08`, `AP-CU66-06`, R-GAR-40 | `CU66DelExpedienteTest` → verde | HECHO |
| H5.S1.M2 | El cupo es el del expediente y quien entra es de ese grupo y está al día | `AP-CU66-11`, `AP-CU66-03`, R-GAR-41 | `CU66DelExpedienteTest`, `TitularDelParticipantePorHttpTest` → verde | HECHO |
| H5.S1.M3 | Uno en curso por expediente, también a la vez; el que no va se descarta | `AP-CU66-10`, índice único | `CU66DelExpedienteTest` → verde | HECHO |
| H5.S1.M4 | Los que quedaron a medias sin autor terminan en `FALLIDO`; lo escrito no cambia | Aplicar dos veces da lo mismo | base de dev con filas viejas, actualizada dos veces → `EJECUTADO 1, FALLIDO 5` | HECHO |
| H5.S1.M5 | La pantalla no dice «ejecutado» de algo que no cambió el cupo, y muestra la diferencia con el libro | Tres anchos, dos temas | specs y `e2e/grupos-en-problemas.e2e.ts` → verde | HECHO |
| H5.S1.M6 | Contra los servicios reales | La base rechaza y el descarte funciona por HTTP | `recorrido/recorrido_grupos.py` → 41 de 41 | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Alguien prende el interruptor antes de 64-B | Se informaría algo que no pasó | Avisado en `application.yml` y en compose; apagado por omisión |
| E6 también cambia `garantia.yaml` (#1012) | Choque de texto | Se resuelve al integrar |
