> **AVANCE: 13 / 14 — 92,9 %.**

# Reporte — Al terminar el grupo, cada uno recibe lo que le falta (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h12` (contiene #1007, #1048, #1052 y la rama -h9)
- Peldaño de evidencia alcanzado: `VERIFIED` en `grupos` y `nucleo-financiero`, con los 17 servicios reales, Kafka y un banco simulado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Tabla `reparto_del_cierre`, `turno.entrega_id` y `turno.cobrado_por` | comparación de tres bases, dos veces | PASS, 0 diferencias |
| H1.S1.M2 | `grupos` guarda con qué entrega se cobró cada turno y quién lo cobró | `*CU65*` | PASS |
| H1.S1.M3 | Un aviso por grupo terminado | `*CU65Reparto*` | PASS |
| H1.S2.M1 a M4 | Se calcula desde el libro, se paga en orden, espera si falta plata o billetera, y nunca paga dos veces | `*CU215*` | PASS, 12 |
| H1.S3.M1 | Cada persona ve lo suyo y nada ajeno | `*CU215*`, `*MisRepartosWebTest*` | PASS |
| H1.S3.M2 | Tesorería ve lo que espera, con su motivo; queda en la bitácora | `*RepartosPorRevisarWebTest*` | PASS; sin permiso, 403 |
| H1.S3.M3 | Quien se fue ve que espera al cierre, cuánto y desde cuándo | `*GruposRetiroWebTest*` | PASS |
| H1.S4.M1 | Con servicios reales: B recibe 100, C recibe 100 y el grupo queda en 0 | `ciclo_central_recorrido.py --con-retiro` | PASS, `evidencia/recorrido.txt` |
| H1.S4.M2 | Regresión de los dos servicios y controles | suites completas | PASS, 0 fallos, `evidencia/regresion.txt` |
| H1.S4.M3 | Cuatro pedidos de retiro a la vez: uno solo entra | `*CU65RetiroContraElCiclo*` | PASS |

## A medias
### H1.S4.M4 — PR
- Qué anda: el código, las pruebas y este reporte.
- Qué no anda: nada conocido.
- Qué falta exactamente: abrir el PR cuando estén en `dev` sus predecesores y F1 dé turno.
- Dónde quedó: rama subida, compila.

## Pendiente
Ninguna. Las pantallas de la app y del backoffice van en un PR aparte, fuera de este alcance.

## Dinero (regla 91.6)
1. **Asientos:** uno por pago. Debe 2.1.02 (grupos) 100,00, haber 2.1.01 (usuarios) 100,00. En el recorrido, los asientos 180 y 181.
2. **Una sola vez:** el mismo aviso, otro aviso del mismo cierre y dos vueltas a la vez no pagan de nuevo. La base no admite un segundo
   pago por la misma entrega (`uq_reparto_del_cierre_referencia`).
3. **Cuadre:** entran 700, salen 500 por turnos y 200 por reparto; el grupo queda en 0,00 según la suma de sus movimientos.
4. **Reversa:** un pago del reparto es una transacción de billetera y se corrige con CU-14, como las demás. No se probó en este trabajo.
5. **Redondeo:** no hay división; cada pago sale entero o espera.

## Para desplegar
- Después de #1007, #1048, #1052 y la rama -h9.
- El consumo de asientos tiene que estar encendido (`CONSUMO_DE_ASIENTOS_HABILITADO`): sin él no se sabe cuánto salió en cada entrega y no se
  reparte nada. En el compose de TEST ya viene encendido; en el local, no.
- Un turno cobrado antes de este cambio no dice con qué entrega se pagó. Los grupos terminados con alguno así no se reparten solos: quedan
  contados en un aviso del registro de `grupos`. Consulta: `evidencia/antes-de-desplegar.sql`.

## Evidencia
- `evidencia/recorrido.txt`, `evidencia/regresion.txt`, `evidencia/esquema.txt`, `evidencia/antes-de-desplegar.sql`. Artifact de capturas:
  ninguno, sin cambio visual.

## No cubierto
- TEST y un banco real. La reversa de un pago del reparto.
- Un grupo en dólares: el plan de cuentas no tiene esas cuentas y el pago se rechaza sin mover nada.

## Desvíos del plan
- La primera versión usaba la entrega como origen del pago y la base lo rechazó, porque admite una sola salida por entrega. El origen pasó
  a ser la fila del reparto.
- El primer recorrido no repartió nada: el consumo de asientos estaba apagado en el compose local y faltaba crear el tema nuevo en Kafka.
  El código esperó sin pagar de más. El guion del ensayo ahora enciende lo primero; lo segundo ya lo hacía el despliegue.

## Riesgos residuales
- Quien se retira con una cuota **vencida** deja ese período sin completar y el grupo no termina. Tiene regla decidida y va en un trabajo aparte.
- La saga de `entregas` de un turno sin dueño queda abierta y se consulta en cada vuelta, sin efecto. Lo señaló R2; queda anotado.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Quién lo confirma |
|---|---|---|
| A dónde va el pago | A la billetera de la persona | El usuario |
| Recargos por mora de quien esperó | Se apartan: no son de este reparto | E6 |
