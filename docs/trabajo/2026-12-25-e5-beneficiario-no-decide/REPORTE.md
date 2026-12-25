# Reporte — Regla: quien tiene parte en un movimiento no lo decide (condición 105)

> **AVANCE: 12 / 12 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h10`
- Peldaño de evidencia alcanzado: `TESTED` (PostgreSQL real con los roles de producción; `publicidad` y `grupos` como dobles
  HTTP declarados del lado de `nucleo-financiero`). Falta verlo con los servicios desplegados.

Reversar una transacción, levantar un bloqueo, devolver una comisión y anular un desembolso los deciden personas sin parte en
ellos. Parte es: una billetera propia, la de un negocio donde se trabaja, o la de un grupo que se integra, se integró o se creó.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M4 | Reverso (CU-14): titular, miembro del negocio e integrante del grupo, rechazados al pedir y al autorizar | `CU14BeneficiarioNoDecideTest` | PASS |
| H1.S1.M5 | `grupos` contesta la pertenencia solo a `nucleo-financiero` | `PertenenciaAlGrupoWebTest`, `…RepositorioTest`, `PertenenciaAGruposPactoContratoTest` | PASS |
| H1.S1.M6 | Una solicitud que no se puede autorizar tiene salida: caduca sola si quien la pidió tiene parte, o se rechaza con motivo; después se pide otra | `CU14RechazarReversoTest` | PASS |
| H1.S2.M1 | Devolución de comisión (CU-33, R-TAR-24) | `CU33CuatroOjosTest` | PASS |
| H1.S2.M2 | Levantar un bloqueo (CU-17): titular, negocio y grupo | `CU17BeneficiarioNoDecideTest` | PASS |
| H1.S2.M3 | Anular un desembolso (CU-28, R-DES-07) | `CU28AnulacionTest` | PASS |
| H1.S2.M4 | Revisión de las demás operaciones | tabla de abajo | hecha |
| H1.S3.M1 y M2 | Esquema desde `test` y `dev`, y regresión | [`evidencia/suites.txt`](./evidencia/suites.txt) | diferencia cero; 3085 pruebas, 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Operaciones revisadas
| Operación | Quién decide | Resultado |
|---|---|---|
| Reverso (CU-14), bloqueo (CU-17), devolución de comisión (CU-33), anular desembolso (CU-28) | dos personas del personal | regla nueva, en servicio y en base |
| Autorizar una entrega y emitir su orden (CU-22, CU-28) | el sistema: las rutas de operador están retiradas (410) | sin cambio |
| Reembolso de una cuota (CU-19) | lo pide quien pagó y lo aprueba otra persona | sin cambio |
| Recarga (CU-10) | el proveedor: sin su confirmación por el importe exacto no se acredita, la consulte quien la consulte | sin cambio |
| Conciliar la custodia (condición 93, E13) | `CUSTODIA_CONCILIAR`, que tiene solo Contabilidad y es incompatible con acreditar recargas | lo trae la rama de E13 |
| Ajuste manual | no existe la operación | — |

## Evidencia
- [`evidencia/suites.txt`](./evidencia/suites.txt).
- Asientos, cuadre y contra-asiento: el reverso no cambió cómo escribe; `CU14Test` y las pruebas de contra-asiento siguen verdes.
- Idempotencia: repetir la solicitud o la autorización da el mismo resultado (`CU14Test`, `CU33CuatroOjosTest`).
- Redondeo: no aplica, no se calcula ningún importe nuevo.
- Artifact de capturas: ninguno, sin cambio visual.
- Versiones de contrato provisorias, dadas por F1: nucleo-financiero 3.9.0, grupos 3.3.0, tarifas 5.4.0, entregas 6.1.0.

## Saltos entre servicios (regla 98.8)
`nucleo-financiero` → `publicidad` (ya existía) y `nucleo-financiero` → `grupos` (nuevo, pacto
`contratos/pactos/nucleo-financiero-grupos-pertenencia.json`). Se pregunta antes de abrir la transacción, con tiempo máximo y
circuito, sin reintento. Con cualquiera de los dos sin responder no se escribe nada y sale AP-CU14-09 o AP-CU17-08.

## No cubierto
- La base solo compara billeteras **personales**: los miembros de un negocio y de un grupo viven en otros servicios (98.1), así
  que esa parte la sostiene el servicio, que sin respuesta no opera. Aceptado por la orquestadora.
- Los servicios desplegados hablando entre sí, y la caída real de `grupos` (acá se apagó un servidor local de prueba).

## Desvíos del plan
- Las pruebas anteriores de reverso y devolución usaban a la propia persona como solicitante o autorizador. Ahora usan a otra;
  sus aserciones no cambiaron.
- La salida de las solicitudes (H1.S1.M6) se agregó por la revisión.
- Se agregaron la billetera de grupo y la anulación de desembolsos, pedidas por la orquestadora.

## Riesgos residuales
- Una persona dada de baja de un **negocio** deja de contar enseguida; la que sale de un **grupo**, no. A confirmar: orquestadora.
- Con `grupos` o `publicidad` caídos no se reversan ni se desbloquean billeteras de grupos y negocios hasta que vuelvan.

## Decisiones y ambigüedades
- Quien **estuvo** en un grupo también cuenta, sin límite de tiempo (orquestadora, 2026-12-25); quien solo postuló o fue invitado, no.
- Si no se puede confirmar quién cobra una entrega, su orden no se anula (AP-CU28-13).
