# Plan — Regla: quien tiene parte en un movimiento no lo decide (condición 105)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`nucleo-financiero`, `grupos`, `tarifas`, `entregas`, `docs/Restricciones.md`) · Predecesor: P-13 (cuatro ojos)
- Resultado observable: el reverso de una transacción, el levantamiento de un bloqueo, la devolución de una comisión y la
  anulación de un desembolso los deciden personas sin parte en ellos.
- Kill-test: `CU14BeneficiarioNoDecideTest` en verde con el rol real.

## Alcance
- IN: CU-14, CU-17, CU-33 y CU-28 (anular), en servicio y en base; códigos nuevos en los contratos; la pregunta de
  pertenencia a `grupos` con su pacto.
- OUT: permisos y roles, pantallas.
- Decidido por la orquestadora (2026-12-25): la billetera de un grupo donde la persona participa u organiza también cuenta;
  la base cubre lo personal y el servicio cubre negocios y grupos, y sin respuesta no opera.

## H1 — Quien tiene parte no decide
**CA:** Dado un reverso que toca una billetera de una persona, de su negocio o de su grupo, cuando esa persona lo pide o lo
autoriza, entonces se rechaza, no se mueve saldo y no queda solicitud.
**DoD:** suites de los cuatro servicios en verde con rol real; controles del CI.
**Estado:** HECHO

### H1.S1 — Reverso (CU-14)
**CA:** titular, miembro del negocio e integrante del grupo, como solicitante y como autorizador, rechazados.
**DoD:** `CU14BeneficiarioNoDecideTest` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El caso de uso rechaza al titular | AP-CU14-08 en los dos actos | prueba con rol real → PASS | HECHO |
| H1.S1.M2 | Rechaza al miembro del negocio, y sin respuesta no reversa | AP-CU14-08 / AP-CU14-09 | prueba HTTP con rol real → PASS | HECHO |
| H1.S1.M3 | La base lo impide para billeteras personales (R-BIL-46) | el INSERT y el UPDATE directos fallan | prueba de base → PASS | HECHO |
| H1.S1.M4 | Rechaza al integrante del grupo, y sin respuesta no reversa | AP-CU14-08 / AP-CU14-09 | prueba HTTP con rol real → PASS | HECHO |
| H1.S1.M5 | `grupos` contesta la pertenencia solo a la identidad de `nucleo-financiero` | 200, 404, 403 y 401 | pruebas web, de base y del pacto → PASS | HECHO |
| H1.S1.M6 | (Pedida en la revisión) la solicitud que no se va a autorizar se cierra con rastro y libera la transacción | RECHAZADA o CADUCADA, y se pide otra | `CU14RechazarReversoTest` → PASS | HECHO |

### H1.S2 — Devolución de comisión, bloqueo y desembolso
**CA:** quien pagó no decide su devolución; el titular no levanta su bloqueo; quien cobra no anula su desembolso.
**DoD:** pruebas nuevas en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | CU-33 en servicio y base (R-TAR-24) | AP-CU33-06 en los dos actos | pruebas → PASS | HECHO |
| H1.S2.M2 | CU-17 levantar, en servicio y base | AP-CU17-07 | pruebas → PASS | HECHO |
| H1.S2.M3 | CU-28 anular, en servicio y base (R-DES-07) | AP-CU28-28 | pruebas → PASS | HECHO |
| H1.S2.M4 | Revisar las demás operaciones que devuelven o sueltan plata | tabla con cada operación | REPORTE | HECHO |

### H1.S3 — Cierre
**CA:** nada más se rompió y el esquema evoluciona sin diferencias.
**DoD:** suites, base desde `test` y desde `dev` contra una nueva, controles.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Esquema desde `test` y `dev` = base nueva | diferencia cero | `pg_dump` comparado | HECHO |
| H1.S3.M2 | Regresión y controles | sin rojos | suites de los cuatro servicios y controles | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `publicidad` o `grupos` sin respuesta | no se reversa ni se desbloquea lo de negocios y grupos | es a propósito: cerrado y con código propio |
| La base no ve a los miembros de negocios y grupos (98.1) | esa parte vive solo en el servicio | declarado en el REPORTE |
