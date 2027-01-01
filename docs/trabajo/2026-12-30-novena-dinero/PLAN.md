# Plan — Novena tanda, lote «dinero»

- Fecha: 2026-12-30 · Repos afectados: Pasanaku · Predecesor: `2026-12-28-reversos-octava`
- Resultado observable: las siete decisiones del dueño sobre reversos, recargos y mora llevadas al código, apagadas donde mueven plata.
- Kill-test: Tesorería intenta aprobar un cierre de restitución (debe recibir 403); una cuota de una cuenta suspendida no genera recargo.
- **Desvío declarado:** este archivo se escribió después de empezar el código de las decisiones 3, 6 y 7 (incumple la regla 20).

## Alcance
- IN: núcleo financiero, aportes, garantía, grupos y sus pantallas.
- OUT: tarifas/erp/publicidad, cumplimiento/auditoría, identidad/kyc; encender interruptores; cuentas contables fuera de desarrollo y pruebas. M8–M10 se sumaron a mitad de camino.
- Orden: 3, 6, 7, 5, 1, 4, 2.

## H1 — Las decisiones en el código
**CA:** Dado lo que decidió el dueño, cuando se ejerce cada caso, entonces el sistema hace eso y nada mueve plata sin interruptor.
**DoD:** pruebas dirigidas en verde, verificadores `scripts/verificar_*.py`, formato, `REPORTE.md`.
**Estado:** EN CURSO

### H1.S1 — Decisiones
**CA:** el de H1. **DoD:** el de cada fila. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | D3: aprueba Contabilidad; pide Tesorería | Tesorería no autoriza; pares incompatibles | CU245 y RestitucionesWebTest en CI | HECHO |
| H1.S1.M2 | D6: suspendida sin recargo; corre desde la reactivación | Suspendida vence sin recargo | aportes CU21* (277/277 antes del retiro de la comisión) | HECHO |
| H1.S1.M3 | D7: mora anulada se reemplaza | Se retoma con uno nuevo y su plazo | garantia CU25* local | HECHO |
| H1.S1.M4 | D5: recargos sobrantes, dos firmas, apagado | Sin dos personas no se reparte, ni por la base | CU29RecargosSobrantesTest 6/6 local; web en CI | HECHO (quedó A MEDIAS en la primera vuelta; lo cierra M12) |
| H1.S1.M5 | D1: cobra quien esperaba, apagado | Entra una vez y cuadra; sin cuentas no arranca | CU245EntregaDeLoRecuperadoTest en CI | HECHO |
| H1.S1.M6 | D4: aviso y reclamo antes de cobrar | No se cobra sin aviso ni con reclamo abierto | pruebas CU-245 | HECHO |
| H1.S1.M7 | D2: perdida con Contabilidad y Dirección, apagado | Una sola no alcanza | RestitucionesWebTest en CI | HECHO |
| H1.S1.M8 | Orden de cobro sin comisión | Total = cuota; la orden vieja no cambia | aportes CU21* en CI | HECHO |
| H1.S1.M9 | Cuentas de restitución: propuesta, solo dev y test | Real vacío | tabla del REPORTE; CI | HECHO |
| H1.S1.M10 | Reembolso de otros canales al saldo | Vuelve al saldo, apagado | pruebas CU-19 / reembolsos | A MEDIAS |
| H1.S1.M11 | Pantalla del portal para las dos firmas del reparto | Cada cargo ve su botón y se ve bien en los tres anchos | prueba propia y capturas | HECHO (capturas en la tercera pasada; el listado de pendientes sigue sin existir) |

## Segunda vuelta (rama `claude/f1-novena2-dinero-20261230`)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M12 | Reparto dentro del cierre del ciclo | Sin firmas no cierra; con ellas cuadra | `CUCierreDelCicloTest` | HECHO |
| H1.S1.M13 | La cifra nueva del reparto queda anotada | No mueve plata y se puede preparar de nuevo | `CU29RecargosSobrantesTest` | HECHO |
| H1.S1.M14 | La entrega nunca se omite en silencio | Se reparte o queda pendiente y listada | `CU245EntregaDeLoRecuperadoTest` | HECHO |
| H1.S1.M15 | Suspensión avisada tarde | Recargos sin pagar anulados una vez | `CU21RecargoSuspendidoTest` | HECHO |
| H1.S1.M16 | Informe de permisos incompatibles | Lista sin quitar | `CU08PermisosIncompatiblesJuntosTest` | HECHO |
| H1.S1.M17 | Deudas vivas contadas como sistema | RLS no oculta ninguna | `CU29RecargosSobrantesTest` | HECHO |
| H1.S1.M18 | Prepara solo Tesorería o Finanzas | Otro cargo recibe 403 | `RepartoDeRecargosWebTest` | HECHO |
| H1.S1.M19 | Pruebas de la pantalla del reparto | Cada cargo ve su botón y el error se entiende | `reparto-de-recargos.spec.ts` | HECHO |

## Tercera pasada (rama `claude/f1-decima3-dinero-20261230`)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M20 | Avisos de suspensión y vuelta atrasados | El recargo posterior a la vuelta queda | `CU21RecargoSuspendidoTest` | HECHO |
| H1.S1.M21 | Oyente del aviso previo y su constancia | Aviso una vez, con plazo, y núcleo lo anota | pruebas de notificaciones y núcleo (sin Kafka) | HECHO |
| H1.S1.M22 | Aviso a quien representa al negocio | No se cobra sin su aviso | `CU245AvisoYReclamoTest`, `CobroAUnNegocioTest` | HECHO |
| H1.S1.M23 | Pantalla del reclamo en la app | Cuatro estados y reclamo | `cobros_por_reclamar_test.dart` y captura en un equipo | HECHO — 2027-01-01, en un EMULADOR Android en la nube, no en un teléfono (decisión del dueño): vacío contra `nucleo-financiero` de la pila local; cargando, error, datos y envío del reclamo con un **doble declarado** del proveedor, en claro y oscuro, capturas miradas ([salida](../2027-01-01-emulador-2/evidencia/emulador.txt), [corrida 53146971424](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53146971424), job `pago`); `test/cobros_por_reclamar_test.dart` 6/6. Sin probar contra el servicio: la lista con cobros reales y el reclamo (piden un reverso con dos operadores y el interruptor de avisos, apagado). La pantalla sigue sin entrada desde la billetera. |
| H1.S1.M24 | Lista de cobros sin asiento (transferencia y tarjeta) | Solo lectura, sin asiento inventado | correr la consulta | HECHO |
| H1.S1.M25 | La reposición de un recargo se avisa (outbox, una vez); lo anulado antes no se toca | El aviso sale una sola vez | `CU21RecargoSuspendidoTest` | HECHO |
| H1.S1.M26 | No se repone si la cuota ya no lo sostiene o el atraso se desestimó; consulta solo de la persona del aviso | Sigue anulado | `CU21RecargoSuspendidoTest.sinSostenNoSeRepone` | HECHO |
| H1.S1.M27 | Con varios negocios deudores, un aviso por cada uno | Sin el de uno no se cobra | `CU245CobroAUnNegocioTest` | HECHO |
| H1.S1.M28 | Caso cerrado: no se pide aviso | No sale evento | `CU245CobroAUnNegocioTest` | HECHO |
| H1.S1.M29 | A quien representa se le dice que el cobro es del negocio (aviso y app) | El texto lo dice | notificaciones y `cobros_por_reclamar_test.dart` | HECHO |
| H1.S1.M30 | Quien dejó de representar no ve ni reclama | Lista vacía y 422 | `CU245CobroAUnNegocioTest` | HECHO |
| H1.S1.M31 | Salidas literales versionadas de M11 y M20–M24 | Archivos `.txt` en `evidencia/` | `git ls-files` | HECHO |
| H1.S1.M32 | Un recargo vuelto a anular tras reponerlo avisa otra vez, una sola | Anular → reponer → anular deja tres avisos; el reintento ninguno | `CU21RecargoSuspendidoTest`, `AvisosDeRestriccionYRecargoRepositorioTest` | HECHO |
| H1.S1.M33 | El recargo anulado por suspensión tiene texto propio | El aviso no dice «lo que nos contaste» | `AvisosDeRestriccionYRecargoRepositorioTest` | HECHO |
| H1.S1.M34 | Al autorizar, el aviso de quien ya no representa no vale y se avisa al nuevo | 422 y pedido de aviso; sin respuesta de publicidad no se autoriza | `CU245CobroAUnNegocioTest` | HECHO |
| H1.S1.M35 | El segundo negocio queda anotado aunque el reclamo esté resuelto | Se anota y se puede cobrar | `CU245CobroAUnNegocioTest` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Turno único de la Mac compartido | Pruebas en cola | Pruebas dirigidas |
