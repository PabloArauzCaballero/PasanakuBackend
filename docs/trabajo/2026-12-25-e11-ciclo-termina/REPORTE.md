# Reporte — El ciclo de un grupo termina y se sabe quién ya cobró (E11)

> **AVANCE: 19 / 19 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h7`
- Peldaño de evidencia alcanzado: `VERIFIED` en `entregas` y `grupos`, con servicios reales y un banco simulado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S0.M1 | En `dev`, con los 17 servicios, la entrega del turno 1 se hizo y el turno, el período y el grupo no cambiaron | `ciclo_central_recorrido.py` y consulta | hueco reproducido, `evidencia/recorrido-dev.txt` |
| H1.S1.M1 | `entregas.turno_entregado`: de qué turno y período fue la entrega, en la misma transacción que la acredita | `contractTest --tests '*TurnoEntregado*'` | PASS, 2/0 |
| H1.S1.M2 | `grupos` marca el turno COBRADO y el período LIQUIDADO, una sola vez; un aviso ajeno o adelantado se rechaza sin marcarse | `integrationTest --tests '*CU65*'` | PASS, 19/0 |
| H1.S1.M3 | Quien ya cobró no se retira debiendo; mientras su turno se entrega, AP-CU65-04 | ídem y recorrido real | PASS |
| H1.S1.M4 | Una cuota atrasada se puede pagar aunque el turno de su período ya se haya entregado | ídem | PASS |
| H1.S1.M5 | El período de un turno sin dueño cierra al pasar su fecha, sin entrega | ídem | PASS |
| H1.S1.M6 | «Arrancó» sale de los períodos; el cierre acepta el estado en que queda un grupo iniciado | ídem | PASS |
| H1.S2.M1 | Consultas para D1, sin nombres ni importes | `evidencia/antes-de-desplegar.sql` | corren sin error |
| H1.S2.M2 | Completado de lo ya pasado, apagado por omisión | prueba y servicios reales | PASS: marcó 1 y la vuelta siguiente 0 |
| H1.S3.M1 | Lista de lo que se dispara al cerrar un grupo, vista con E6 y E12 | abajo | hecha |
| H1.S3.M2 | Con servicios reales: tres entregas, tres turnos COBRADO, tres períodos LIQUIDADO, grupo FINALIZADO y un `ciclo_cerrado` | `ciclo_central_recorrido.py --ciclo-completo` | PASS, `evidencia/recorrido.txt` |
| H1.S3.M3 | Regresión, controles y PR | `evidencia/regresion.txt` | 0 fallos; PR a `dev` |
| H1.S4.M1 | Quien se retiró no cobra la bolsa: `entregas` le pregunta a `grupos` quién es hoy el dueño del turno, al juntar el pozo y al ordenar el pago. La salida se probó antes, en el medio y después | `*CU133TurnoSinDueno*`, `*TitularDelTurno*` | PASS |
| H1.S4.M2 | A quien se retiró y terminó cobrando no se le anuncia la devolución | `*CU65RetiroContraElCiclo*` | PASS |
| H1.S4.M3 | Si ya cobró se lee dentro del retiro, con sus turnos tomados; la entrega que entra en el medio hace esperar al retiro | ídem | PASS |
| H1.S4.M4 | Con un período abierto cuyas cuotas `aportes` no confirmó, el retiro espera (AP-CU65-05) | ídem | PASS |
| H1.S4.M5 | De una cuota de Bs 500 con 200 pagados faltan 300 | `*CU21EstadoDelParticipante*` | PASS |
| H1.S4.M6 | El cierre toma solo los grupos que terminaron; otro grupo se escribe sin esperar | `*CU65RetiroContraElCiclo*` | PASS |
| H1.S4.M7 | Con servicios reales y Kafka: se va uno, los otros dos pagan el período 3, y no hay entrega ni orden | `ciclo_central_recorrido.py --con-retiro` | PASS, `evidencia/recorrido-con-retiro.txt` |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Qué se dispara cuando un grupo termina
| Qué | Dónde | Qué esperar |
|---|---|---|
| «Grupo perfecto» se evalúa | `transparencia`, encendido | Pregunta a `aportes` y `garantia`; con un expediente en proceso reintenta cada 300 s |
| Devolución del fondo | `garantia`, solo si hubo «Grupo perfecto» | Hoy, SIN_FONDO: ningún código crea fondos (E6) |
| Devolución a quien se retiró | `grupos.retiro_liquidado` | Se anuncia; el pago llega en el tercer PR |
| La persona puede entrar a otro grupo | tope de participaciones de `grupos` | Deja de contar el terminado |
| Cerrar la billetera | `nucleo-financiero`, CU-16 | Deja de frenar por el grupo; una cuota pendiente la sigue frenando |
| Avisos e inversiones | — | Nada escucha el cierre (E12) |

## Seguridad y dinero
- Este cambio no mueve plata. Amenaza: que alguien que ya cobró se retire y se le prometa lo que aportó.
- Control: el turno COBRADO sale del aviso de `entregas`, no de la persona; a quien ya cobró se le cuentan las cuotas de los
  períodos sin abrir. Prueba: `CU65CicloCompletoTest.quienYaCobroNoSeVaDebiendo` y el recorrido (422, Bs 100 por aportar).
- Amenaza: pagarle a quien se retiró la bolsa y además la devolución. Control: AP-CU22-26 al fondear (`CU22EntregarPozoCompleto`)
  y AP-CU28-26 al ordenar (`CondicionesDeEmision`). Si `grupos` no contesta, no se paga y se reintenta. No queda una carrera: el
  período se recauda después de abrir, y `grupos` no deja retirarse con el turno propio abierto (AP-CU65-04).
- La plata de ese período queda en la billetera del grupo. La saga lo anota (`retenida: TURNO_SIN_TITULAR`) y se mide con
  `aportaya.entregas.periodos_retenidos_sin_titular`. La pantalla para Tesorería llega con el tercer PR.
- La ruta nueva `GET /grupos/turnos/{turnoId}/titular` es solo para `SERVICIO_ENTREGAS`: 403 para personas y otros servicios.
- El aviso no lleva importes; de la persona, solo su participante; y `grupos` lo rechaza si el turno, el período y el grupo no coinciden.

## Para desplegar
1. Correr `evidencia/antes-de-desplegar.sql`. La consulta 3 tiene que dar 0.
2. Crear los temas `aportaya.entregas.turno_entregado` y su `.DLT` (`crear-topicos.sh`).
3. `grupos` y `entregas` en cualquier orden: sin el oyente, el aviso espera en el tema.
   `entregas` nuevo necesita a `grupos` nuevo para pagar: mientras `grupos` sea el viejo, las entregas esperan y no se pierde ninguna.
4. Si la consulta 9 da filas, arrancar `grupos` con `APORTAYA_GRUPOS_TRABAJOS_CIERRE_DE_CICLO_CRON=-` hasta terminar el paso 5: si
   no, el cierre da por «sin dueño» un turno que ya se había entregado. Las órdenes de la consulta 10 se miran antes de desplegar.
5. Mirar la lista de la consulta 2, encender `ENTREGAS_COMPLETAR_TURNOS_HABILITADO`, esperar «completados en esta vuelta: 0» y apagarlo.

## Evidencia
- `evidencia/recorrido-dev.txt`, `evidencia/recorrido.txt`, `evidencia/recorrido-con-retiro.txt`,
  `evidencia/regresion.txt`, `evidencia/antes-de-desplegar.sql`.
- Artifact de capturas: ninguno, sin cambio visual.

- En el mismo recorrido, `transparencia` otorgó «Grupo perfecto» y `garantia` respondió SIN_FONDO, como se esperaba. Las colas de
  fallidos de los tres temas quedaron en cero y el mayor, sin asientos descuadrados.

## No cubierto
- Un banco real: el recorrido usa el ACH simulado del repositorio.
- Un cupo que otra persona toma después de un retiro: `grupos` nombra a la nueva y `entregas` espera hasta que su copia la conozca. Se
  probó con un doble, no con un reemplazo real.
- Una entrega acreditada que después se devuelve. No hay ningún evento de `entregas` que lo anuncie, así que el turno no vuelve
  atrás. Cuando exista, se agrega al mismo oyente.
- La app: no se tocó. El 422 nuevo llega con su mensaje; no lo miré en pantalla.

## Desvíos del plan
- La primera versión de este PR daba por resuelto el turno sin dueño, pero el recorrido no hacía pagar a los demás ese período. R2
  mostró que entonces se le pagaba a quien se había ido. R1 encontró las lecturas viejas del retiro. Se agregó H1.S4.
- `recorrido.txt` (`--ciclo-completo`) es de la versión anterior; `recorrido-con-retiro.txt` es de la final.
- El plan ampliaba `desembolso_acreditado`. Se hizo un aviso aparte: aquel lleva el asiento del mayor, y repetirlo para completar lo
  ya pasado podía asentar dos veces la misma entrega.
- La primera versión de la prueba del ciclo no corría, porque el corredor solo toma nombres que empiezan con `CU`. Se renombró.

## Riesgos residuales
- Un grupo del que alguien se fue puede terminar con cuotas de los demás sin pagar: siguen vivas y se pueden pagar.
- A quien se retira nadie le anula todavía las cuotas futuras: es el segundo PR.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Quién lo confirma |
|---|---|---|
| La plata del período sin dueño | Queda en el grupo; el tercer PR completa primero las bolsas cortas y después devuelve | Decidido por la orquestadora |
| Turno de quien se retiró | Cierra sin entrega al día siguiente de su fecha | Decidido: sí |
| Retirarse con el turno propio en curso | No se puede hasta que se entregue | Decidido: sí |
| Aviso «Tu pasanaku terminó» | Se manda, en un PR aparte: el evento va a llevar los usuarios | Decidido: sí |
