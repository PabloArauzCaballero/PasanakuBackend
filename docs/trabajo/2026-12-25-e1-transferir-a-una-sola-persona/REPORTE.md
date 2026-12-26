> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Transferir por nombre exige que sea una sola persona

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h42` (sobre el tramo 2A sin la cuota con segundo factor)
- Peldaño: `TESTED` en cada servicio, con PostgreSQL y el rol real; entre ellos, un doble del otro.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Con dos personas del mismo nombre visible no se elige a ninguna. Cuentan como el mismo nombre las mayúsculas, tildes, espacios y signos. Sin nombre cargado, o de un grupo ajeno, no se encuentra. Cuentan todas las que la lista muestra; quien todavía no está activa no puede recibir | `*HomonimoAlTransferir*`, `*AliasDeTransferencia*` | PASS |
| H1.S1.M2 | Si entre ver a quién va y confirmar aparece otra con ese nombre, no se manda nada y el código no se gasta. Una app vieja recibe el mismo rechazo | `*CU12TransferenciaConfirmada*` | PASS |
| H1.S1.M4 | Repetir con la misma clave una transferencia hecha devuelve su comprobante, con un solo débito: `grupos` caído, lento, o el nombre repetido, inexistente o de otra persona; también si la primera todavía no se confirmó. Sin transferencia previa y `grupos` caído o lento, 503 y no se gasta el código. La clave de otra persona no muestra nada suyo | `*CU12TransferenciaRepetida*` | PASS |
| H1.S1.M3 | Regresión de `grupos` y `nucleo-financiero`, y barrido | [pruebas.txt](./evidencia/pruebas.txt) | 0 fallas |

## A medias
ninguna

## Pendiente
Elegir a la persona de la lista: #1138 (PRODUCCIÓN).

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos, reversa y redondeo | No cambian: esto pasa antes de mover nada |
| Idempotencia | Dos, tres y cuatro envíos con la misma clave: el mismo comprobante y un solo débito de 40,00 |
| Cuadre | Rechazada, el saldo queda en 1.000,00 / 0,00 |

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Control | A quién se puede encontrar lo decide la política de fila de quien pregunta, sin elevar. «Ninguna» y «más de una» dan el mismo AP-CU12-02 en la billetera |
| Prueba negativa | `*HomonimoAlTransferir*` (grupo ajeno), con `svc_grupos` |
| Riesgo residual | El de abajo |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Los dos servicios encendidos juntos, ni TEST.
- Letras de otro alfabeto que se dibujan igual que las latinas no se igualan. Escribiendo el nombre con el teclado se encuentra a la persona correcta.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- Con la misma clave no se compara el nombre: pedir otra persona con una clave ya usada devuelve el comprobante original, que dice quién recibió.
- Quedan unos milisegundos, antes de que la primera transferencia tome su candado, en que un reintento con el nombre ya repetido puede contestar AP-CU12-02. La app lo trata como en duda y no suelta la clave.

## Decisiones y ambigüedades
ninguna
