# Plan — Un reverso no se deshace, y el rechazo dice qué hacer (E11, condición 178)

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: `-h14` (condición 172)
- Resultado observable: un operador que quiere deshacer el reverso de una cuota recibe un rechazo que le dice qué hacer, y no se mueve nada.
- Kill-test: reversar el reverso de una cuota y ver que la plata vuelve al grupo con la cuota pendiente.

## Alcance
- IN: el rechazo en `nucleo-financiero`, el rastro en `aportes` si llega un aviso de antes, quien aprobó un reembolso que se cerró.
- OUT: que `aportes` vuelva a dar por pagada la cuota (segunda pasada); una pantalla de reembolsos, que hoy no existe.
- Ambigüedades registradas: ninguna. La orquestadora decidió que por defecto ningún reverso se deshace, y que un tipo entra a la lista de
  permitidos solo con una prueba de que billetera, libro y servicio dueño vuelven atrás juntos.

## H1 — Lo que no se sabe deshacer entero no se deshace a medias
**CA:** Dado el reverso de una cuota o de su reembolso, cuando un operador lo quiere reversar, entonces se rechaza diciendo qué hacer y no
se mueve nada. **DoD:** pruebas con PostgreSQL y rol real, regresión de los dos servicios. **Estado:** A MEDIAS (falta la revisión y el PR)
### H1.S1 — Núcleo y aportes
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Núcleo lo rechaza al pedir y al autorizar | AP-CU14-01; saldos y asientos iguales | `*CU14ReversoDeUnReverso*` | HECHO |
| H1.S1.M2 | Deshacer el reverso de otro movimiento sigue andando | — | — | DESCARTADO: R5 mostró que en retiros y compras el mayor no vuelve atrás; lo reemplaza M10 |
| H1.S1.M3 | Ninguna reversa automática queda trabada | Lista de quién llama a CU-14 | `git grep` en el tronco | HECHO |
| H1.S1.M4 | `aportes` deja rastro si llega un aviso así de un núcleo de antes | Una fila para operaciones; la cuota no cambia | `*CU19ReversaDelPago*` | HECHO |
| H1.S1.M5 | Quien aprobó un reembolso que la reversa cerró no vuelve a ver «ejecutado» | AP-CU19-01 | `*CU19ReversaDelPago*` | HECHO |
| H1.S1.M7 | Reversos de un reembolso y de su pago que llegan al revés no dejan un caso falso (P3 de R1) | Sin fila para operaciones | `*CU19ReversaDelPago*` | HECHO |
| H1.S1.M8 | Revisión de R1 y PR | Conforme sobre un commit exacto | URL | HECHO (cierre 2026-12-27): en `dev` (#1169, `9c8e418b9`); `CU14ReversoDeUnReversoTest` |
| H1.S1.M9 | La base también lo frena (R-BIL-53), y los que ya existan no impiden aplicar el esquema (R5) | Alta directa rechazada; el esquema aplica dos veces con uno viejo adentro | `*CU14ReversoDeUnReverso*` y `evidencia/regresion.txt` | HECHO |
| H1.S1.M10 | Ningún reverso se deshace, de ningún tipo; la lista de permitidos empieza vacía (P1 de R5, decisión de la orquestadora) | Cada tipo que admite la base, y un retiro real con su asiento | `*CU14ReversoDeUnReverso*`, `*CU148MayorDelSocio*` | HECHO |
| H1.S1.M11 | Un reverso deshecho antes de la regla: el texto no manda a cobrar de nuevo (P2 de R5) | Dice que la operación sigue en pie y que la revisa Operaciones | `*CU14ReversoDeUnReverso*` | HECHO |
| H1.S1.M12 | La base también lo frena si se cambia el original (P3 de R5) | UPDATE rechazado | `*CU14ReversoDeUnReverso*` | HECHO |
| H1.S1.M6 | Regresión de `aportes` y `nucleo-financiero` | 0 fallos | suites completas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Una solicitud pedida antes del despliegue | Se autorizaría después | Se rechaza también al autorizar |
