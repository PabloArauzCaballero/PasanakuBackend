> **AVANCE: 4 / 5 — 80 %.**

# Reporte — Mandar dos veces lo mismo avisa antes de salir

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h56`, sobre `27d9d86e0`
- Peldaño de evidencia: `TESTED`. Falta la regresión completa sobre esta base.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Avisa (AP-CU12-25) sin mover saldo ni gastar el código; con `esOtro`, la misma clave y el mismo código, sale | `*CU12TransferenciaIgual*` | PASS |
| H1.S1.M2 | Avisa a los 4:50 y no a los 5:01; otro importe u otra persona, no; reversada, no; misma clave, la original | `*CU12TransferenciaIgual*` | PASS |
| H1.S1.M3 | Seis iguales a la vez con claves distintas: sale una y se gasta un solo código | `*CU12TransferenciaIgual*` | PASS |
| H1.S1.M4 | Pagar dos veces el QR fijo de una persona sigue saliendo | `*CU12PagoPorQrIgual*` | PASS |

## A medias
### H1.S1.M5 — Regresión
- Qué anda: todas las de CU-12 y las de rol real, 157 pruebas, 0 fallas, sobre esta base.
- Qué no anda: nada conocido.
- Qué falta exactamente: `nucleo-financiero` completo, `lint` y `test:front` sobre esta base.
- Dónde quedó: compila; un solo commit.

## Pendiente
ninguna

## Evidencia
```text
./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU12*' --tests '*CU13CU15CU16*' :servicios:nucleo-financiero:testBarrido
BUILD SUCCESSFUL in 3m 29s
157 pruebas, 0 fallas, 0 omitidas
```
Regla 91.6:
1. **Asientos:** no cambian; los de la transferencia son de la condición 270. El aviso sale antes de escribir nada.
2. **Idempotencia:** la misma clave devuelve la misma transacción, también después de confirmar que es otra.
3. **Cuadre:** dos transferencias de 40,00: 1000,00 → 920,00 en quien manda, 0,00 → 80,00 en quien recibe. Con el aviso, 960,00 sin cambios.
4. **Reversa:** una transferencia con su reverso ejecutado no cuenta como reciente.
5. **Redondeo:** no hay divisiones.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Dos personas que se mandan a la vez, cruzado: el orden de las billeteras no cambia y lo cubren las pruebas anteriores, sin el candado nuevo.
- Transferir y pagar el QR fijo a la misma persona en el mismo instante: el QR no toma el candado, y podrían salir los dos.
- La app.

## Desvíos del plan
ninguno

## Riesgos residuales
- Una app que no conoce el código ve un rechazo y no puede mandar lo mismo hasta pasados cinco minutos.

## Decisiones y ambigüedades
- La que se pagó con el QR fijo de la misma persona cuenta como igual. La ventana de cinco minutos la fijó la orquestadora.
