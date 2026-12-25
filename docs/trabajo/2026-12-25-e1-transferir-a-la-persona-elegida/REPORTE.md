> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Al transferir se sabe a quién, y un nombre repetido lo dice

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h32` (sobre #1113)
- Peldaño: `TESTED` en cada servicio, con PostgreSQL y el rol real; entre ellos, un doble del otro.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `grupos` identifica al compañero por nombre o por participación: una, ninguna o varias. De un grupo ajeno, retirado, inexistente o uno mismo: ninguna, sin distinguirlos | `*CompaneroParaTransferir*`, `*GruposPostulacionWeb*` | PASS |
| H1.S1.M2 | Nombre repetido: AP-CU12-20 sin mover saldo, al consultar y al transferir. Elegida de la lista (`PARTICIPANTE`), antes de confirmar se ve su nombre y el grupo | `*ResolverDestino*`, `*HechosPorHttpAlias*`, `*CU12TransferenciaConfirmada*` | PASS |
| H1.S1.M3 | Regresión de `grupos`, `nucleo-financiero` y `auditoria`, y barrido del repo | cinco corredores, `testBarrido` | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: la app (E2).

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos, reversa y redondeo | No cambian: solo cambia cómo se elige el destino, antes de mover nada |
| Idempotencia | La de siempre; el segundo factor sigue ligado a la cuenta que recibe |
| Cuadre | Con nombre repetido, el saldo queda en 1.000,00 / 0,00 |

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Amenaza | Usar la consulta para averiguar quién es alguien de otro grupo |
| Control | La política de fila de quien pregunta: solo compañeros activos. La respuesta al teléfono no trae el identificador de la persona |
| Prueba | Los cuatro casos de «ninguna» y el 403 sin permiso |
| Riesgo residual | Ninguno nuevo: el nombre y el grupo ya se ven en la app |

## Servicios (regla 98.8)
Un salto: `nucleo-financiero` → `grupos`, con el token de la persona y el tiempo máximo de siempre. Si `grupos` está caído, no hay transferencia. Si es una versión anterior, sin la ruta nueva, por nombre se resuelve como hoy y por participación no se manda a nadie. Pacto: `contratos/pactos/nucleo-financiero-grupos-companero.json`.

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Los dos servicios encendidos juntos, y TEST.
- La suite de los frentes: el contrato sube el largo máximo de un nombre de 40 a 60. Se corre antes de pedir turno.

## Desvíos del plan
- Después de la primera revisión, el nombre se compara con la misma definición que usa la lista del grupo (sin mirar mayúsculas, tildes, espacios ni signos) y cuentan todas las personas que la lista muestra, también las que hoy no pueden recibir.

## Riesgos residuales y deuda
- La ruta anterior, `resolverAliasPorCuerpo`, queda para la convivencia; se retira cuando todos estén en la nueva.

## Decisiones y ambigüedades
- Si comparten varios grupos se muestra uno solo, el primero por nombre.
