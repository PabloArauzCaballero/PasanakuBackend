# Reporte — El ciclo de un grupo termina y se sabe quién ya cobró (E11)

> **AVANCE: 12 / 12 — 100 %.**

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
- El aviso no lleva importes ni personas, y `grupos` lo rechaza si el turno, el período y el grupo no coinciden.

## Para desplegar
1. Correr `evidencia/antes-de-desplegar.sql`. La consulta 3 tiene que dar 0.
2. Crear los temas `aportaya.entregas.turno_entregado` y su `.DLT` (`crear-topicos.sh`).
3. `grupos` y `entregas` en cualquier orden: sin el oyente, el aviso espera en el tema.
4. Mirar la lista de la consulta 2, encender `ENTREGAS_COMPLETAR_TURNOS_HABILITADO`, esperar «completados en esta vuelta: 0» y apagarlo.

## Evidencia
- `evidencia/recorrido-dev.txt`, `evidencia/recorrido.txt`, `evidencia/regresion.txt`, `evidencia/antes-de-desplegar.sql`.
- Artifact de capturas: ninguno, sin cambio visual.

- En el mismo recorrido, `transparencia` otorgó «Grupo perfecto» y `garantia` respondió SIN_FONDO, como se esperaba. Las colas de
  fallidos de los tres temas quedaron en cero y el mayor, sin asientos descuadrados.

## No cubierto
- Un banco real: el recorrido usa el ACH simulado del repositorio.
- Una entrega acreditada que después se devuelve. No hay ningún evento de `entregas` que lo anuncie, así que el turno no vuelve
  atrás. Cuando exista, se agrega al mismo oyente.
- La app: no se tocó. El 422 nuevo llega con su mensaje; no lo miré en pantalla.

## Desvíos del plan
- El plan ampliaba `desembolso_acreditado`. Se hizo un aviso aparte: aquel lleva el asiento del mayor, y repetirlo para completar lo
  ya pasado podía asentar dos veces la misma entrega.
- La primera versión de la prueba del ciclo no corría, porque el corredor solo toma nombres que empiezan con `CU`. Se renombró.

## Riesgos residuales
- Un grupo del que alguien se fue puede terminar con cuotas de los demás sin pagar: siguen vivas y se pueden pagar.
- A quien se retira nadie le anula todavía las cuotas futuras: es el segundo PR.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Quién lo confirma |
|---|---|---|
| Turno de quien se retiró | Cierra sin entrega al día siguiente de su fecha | El usuario |
| Retirarse con el turno propio en curso | No se puede hasta que se entregue | El usuario |
| Aviso «Tu pasanaku terminó» | No se manda; E12 lo puede hacer si el evento lleva los usuarios | El usuario |
