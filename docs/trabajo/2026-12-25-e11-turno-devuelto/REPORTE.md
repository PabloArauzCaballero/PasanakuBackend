> **AVANCE: 6 / 7 — 85,7 %.**

# Reporte — El banco devuelve una entrega y el turno deja de figurar cobrado (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h11` (sobre #1048; entra junto con #1064)
- Peldaño de evidencia alcanzado: `TESTED`, con PostgreSQL y el rol real. Los avisos de `entregas` son un doble armado con su pacto.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Columnas `turno.cobrado_por` y `turno.devuelto_en`; el esquema actualiza una base existente | comparación de tres bases | PASS, 0 diferencias |
| H1.S1.M2 | El turno vuelve a pendiente, el período a abierto y el grupo no termina hasta el pago nuevo | `integrationTest --tests '*CU65TurnoDevuelto*'` | PASS |
| H1.S1.M3 | Avisos al revés o repetidos dan el mismo resultado; decide la fecha | ídem | PASS |
| H1.S1.M4 | Quien se fue antes de cobrar vuelve a esperar lo que aportó; quien cobró, pagó todo y se fue sigue siendo dueño de su turno | ídem | PASS, 9 en total |
| H1.S1.M5 | La lectura rechaza un aviso incompleto; oyente propio, para que un mensaje trabado no frene al otro | `test --tests '*ConsumidorDeTurnos*'` | PASS |
| H1.S2.M1 | Regresión de `grupos` y controles del repositorio | suites completas | PASS, 0 fallos |

## A medias
### H1.S2.M2 — PR
- Qué anda: el código, las pruebas y este reporte.
- Qué no anda: nada conocido.
- Qué falta exactamente: abrir el PR cuando F1 dé turno, unido a #1064.
- Dónde quedó: rama subida, compila.

## Pendiente
Ninguna.

## Dinero
- No mueve plata ni toca el mayor: el contra-asiento y el pago nuevo son de #1064. Cambia a quién se le debe.
- Idempotencia: el mismo aviso dos veces, o el mismo hecho con otro identificador, no cambia nada.
- Amenaza: pagar la bolsa y además devolver lo aportado. Control: la marca de quien cobró sigue valiendo mientras su turno figure
  cobrado, y la devolución vieja no deshace un pago nuevo.

## Evidencia
- `evidencia/regresion.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Los dos servicios juntos con Kafka real: hace falta #1064 en la misma base. La lectura se probó contra el ejemplo de su pacto.
- TEST y un banco real.

## Desvíos del plan
- El primer intento, sobre una versión anterior de #1048, rechazaba la devolución que llegaba antes que su entrega y esperaba el
  reintento. Se cambió: queda anotada, así no se reintenta para siempre.

## Riesgos residuales
- En un turno cobrado antes de guardar quién lo cobró, la marca no se puede deshacer: si el banco lo devuelve y esa persona se había
  retirado antes de cobrar, no se le anuncia su devolución. Solo pasa con cobros anteriores a este cambio.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Quién lo confirma |
|---|---|---|
| Quien cobró, pagó todas sus cuotas y se fue, y el banco devuelve su pago | El turno sigue siendo suyo y se le vuelve a pagar | La orquestadora |
| Un grupo ya terminado | No se reabre; el pago nuevo marca el turno | La orquestadora |
