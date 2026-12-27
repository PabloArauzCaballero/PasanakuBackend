> **AVANCE: 9 / 9 — 100 %.** Falta la revisión de otra persona.

# Reporte — La cuenta de cobro rechazada se corrige, y el operador decide la cuenta que miró

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cuentas-rechazadas-20261227`, sobre `74df444e3`
- Segunda entrega (H2): las correcciones de la primera revisión, sobre `6e5cf2033`.
- Peldaño de evidencia: `TESTED`. Servidor con base y rol reales; la pantalla contra un servidor doble. No se recorrió la pantalla
  contra el servicio levantado ni se tocó TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M2 | El operador ve la cuenta y decide solo sobre lo que vio; si cambió, AP-CU18-20 y la misma evidencia sigue sirviendo | `integrationTest --tests '*CU18DecidirLoQueSeVio*'` | PASS, 6 |
| H1.S1.M3 | El código del titular vale para un solo rechazo; la verificada y la principal no cambian | `integrationTest --tests '*CU18CorregirNoSalta*'` | PASS, 4 |
| H1.S1 (rojo) | Sin cada control, las pruebas fallan | [salida](./evidencia/rojo-sin-el-cambio.txt) | 4 de 10 y 2 de 4 en rojo |
| H1.S1 (servicio) | `entregas`: unitarias, web, contrato y base real | [conteos](./evidencia/conteos-entregas.txt) | PASS: 111, 132, 9 y 348 en cuatro tandas |
| H1.S1.M4 | La pantalla muestra la cuenta, exige mirarla y manda la huella | `ng test` de cuentas-destino; `playwright test verificacion-cuenta-destino` | PASS, 35 y 5 |
| Backoffice | Suite de componentes completa | `yarn workspace @aportaya/backoffice test:front` | PASS, 2444 |
| Simulado | Ejemplo de la operación nueva | `test:front` | PASS, 819 |
| App | Cuenta destino, cobro y sus capturas | `flutter test` de los tres archivos | PASS, 32 |

### H2
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1–M2 | Una rechazada sin decisión de operador vuelve a PENDIENTE; mirar rechaza lo mismo que decidir | `integrationTest --tests '*CU18RechazadaSinDecision*'` | PASS, 9 |
| H2.S1.M3 | El operador ve el motivo y qué cambió; la escritura solo toca una RECHAZADA | `integrationTest --tests '*CU18QueCambio*'` | PASS, 2 |
| H2.S1.M4 | Aviso `CUENTA_DE_COBRO_EN_REVISION` a su titular | `:servicios:notificaciones:integrationTest --tests '*AvisosDeMovimientosRepositorio*'` | PASS, 27 |
| H2.S1.M5 | Foco, error por cuenta, qué cambió y cuenta elegida | `ng test` de cuentas-destino; `playwright test verificacion-cuenta-destino` | PASS, 47 y 5 |
| H2 (rojo) | Sin cada control, las pruebas fallan | [salida](./evidencia/rojo-h2.txt) | 2 de 8, 3 de 8, 1 de 27, 3 de 9 y 3 de 47 en rojo |
| H2 (servicio) | `entregas` completo, por tandas | [conteos](./evidencia/conteos-entregas.txt) | PASS: 111, 132, 9 y 356 (82, 86, 174 y 14); después de los últimos ajustes, CU-18 de nuevo: 85 |
| H2 (resto) | Backoffice completo y simulado | `test:front` de cada uno | PASS, 2452 y 819 |
| H2 (notificaciones) | Unitarias, web, contrato y las de base real de avisos | `test`, `webTest`, `contractTest`, `integrationTest` por clases | PASS: 218, 109, 1 y 49 |

Capturas miradas de H2: el aviso en 390×700, y el rechazo que se revisa en 390 claro y 1440 oscuro. Sin cortes ni desbordes.

Capturas miradas: datos de la cuenta en 390 claro y 1440 oscuro, y el aviso de cambio en 768 claro. Sin cortes ni desbordes. El
resto de anchos se generó y no se miró. No se suben: el repo las ignora.

## No cubierto
- Los E2E completos del backoffice, la suite completa de la app y la cobertura mínima de `entregas` (se corrió por tandas).
- La pantalla no muestra el nombre del titular: a confirmar con el dueño.

## Desviaciones
- La pantalla no traía los datos de la cuenta, así que hizo falta una operación de lectura nueva.

## Para desplegar
- Primero la base (tres columnas que admiten NULL y las semillas del aviso) y el tema `aportaya.entregas.cuenta_destino_revision_pedida`;
  después `notificaciones`; al final `entregas` con el backoffice.
- **Pedidos viejos.** El tema ya existía y nadie lo leía. Al arrancar, `notificaciones` lee desde el principio lo que Kafka conserve y
  avisa cada pedido, con la fecha del hecho: el corte de 24 horas no los frena, porque los avisos de seguridad salen igual. Para que
  no salgan, con `notificaciones` detenido y antes de levantar la versión nueva, dejar su grupo al final de ese tema:

  ```bash
  docker exec aportaya-kafka kafka-consumer-groups --bootstrap-server kafka:9092 --group notificaciones-avisos-de-movimientos \
    --topic aportaya.entregas.cuenta_destino_revision_pedida --reset-offsets --to-latest --dry-run   # y después --execute
  ```

  **Una sola vez, en el primer despliegue de esta versión de `notificaciones`.** No va en un procedimiento que se repita: correrlo de
  nuevo saltea los pedidos que todavía no se avisaron, y esos son avisos de seguridad que la persona no recibiría.

  Solo mueve ese tema; los demás del grupo siguen donde estaban, y lo que se pida desde ese momento sí se avisa. No se ejecutó: es
  una decisión de quien despliega. Si se omite, los pedidos conservados avisan una vez.
- `despliegue/diagnosticos/cuentas_rechazadas_sin_decision.sql`, antes y después: dice cuántas no tienen decisión y si se pueden decidir.
- `entregas` 7.0.0 pide `huellaRevisada`: el servicio y el backoffice van juntos.

## Cierre
- PROBLEMA PRINCIPAL A LARGO PLAZO: RESUELTO en código y pruebas; falta verlo contra el servicio levantado.
