# Plan — El freno de un negocio llega al dinero

- Fecha: 2026-12-27 · Repo: PasanakuBackend · Predecesor: `2026-12-25-e7-kyp-proveedores` (entrega 6 de su `PARTICION.md`) y `2026-12-27-cierre-vinculos`
- Resultado observable: cuando Cumplimiento confirma una coincidencia de un negocio, `nucleo-financiero` se entera y además lo pregunta antes de cada salida; cuando otra persona la libera, el negocio vuelve a poder retirar.
- Kill-test: `GET /socios/interno/{socioId}/freno` contesta 404 porque la ruta no existe, y nadie publica `publicidad.socio_frenado`.

## Alcance
- IN: el núcleo de la entrega 4 que el freno necesita (historia de controles, confirmar, pedir datos, liberar por otra persona, la pantalla), la entrega 6 y proveedores M13.
- OUT: entrega 5 (homónimos), 1, 2, 3 y 7; proveedores M14 y vínculos M6 (esperan a Cumplimiento); encender `SOCIOS_RETIROS_HABILITADOS`; prender ALR-50.
- Se copia por tema, commit por commit, desde `claude/e7-kyp-proveedores-20261225`. Lo generado se regenera.
- Ambigüedades registradas: la partición dice que la 6 depende de la 5; el freno no usa nada de los homónimos, así que se deja afuera. Lo confirma F1.

## H1 — Un negocio frenado no saca plata
**CA:** Dado un negocio con una coincidencia confirmada, cuando pide un retiro, entonces no sale hasta que otra persona de Cumplimiento la libera. **DoD:** suites de `publicidad`, `cumplimiento` y `nucleo-financiero`, y recorrido con los servicios reales. **Estado:** HECHO

### H1.S1 — Coincidencias con cuatro ojos (entrega 4, lo necesario)
**CA:** Dada una coincidencia, cuando la confirma una persona, entonces solo otra la libera, y cambiar de dueño no la borra. **DoD:** suites de `cumplimiento` y `publicidad`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tablas `cribado_de_socio` y `coincidencia_por_aclarar`, columnas de liberación | Se aplican dos veces sin error y la base rechaza lo prohibido | `aplicar.sql` dos veces y `prueba_humo.sql` | HECHO |
| H1.S1.M2 | Cumplimiento confirma, pide datos y libera | No libera quien confirmó; quien es parte no decide | `:servicios:cumplimiento:check integrationTest` | HECHO |
| H1.S1.M3 | Publicidad guarda cada control y consume lo resuelto y lo liberado | Un aviso que llega antes que el control no se pierde; repetido no hace nada | `:servicios:publicidad:check integrationTest` | HECHO |
| H1.S1.M4 | Pantalla para resolver y liberar | Los cuatro estados, tres anchos y dos temas | `ng test` y capturas | HECHO |

### H1.S2 — El freno llega al dinero (entrega 6)
**CA:** Dado un negocio frenado, cuando el núcleo pregunta, entonces la respuesta es la de ahora; si no se sabe, no sale. **DoD:** suites y recorrido. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Eventos `socio_frenado` y `socio_liberado` | Salen una vez por cambio, con versión creciente y sin el motivo | `CU143FrenoParaElDineroTest` y pactos | HECHO |
| H1.S2.M2 | `GET /socios/interno/{socioId}/freno`, confirmado con Cumplimiento | «Libre» solo si Cumplimiento lo dice en el momento; si no, 503 | `FrenoEnCumplimientoPorHttpTest` y el anterior | HECHO |
| H1.S2.M3 | Confirmada sin control anotado frena igual | Queda «por aclarar» y visible | `CU143CoincidenciaPorAclararTest` | HECHO |
| H1.S2.M4 | ALR-50 llega apagada | Está en las reglas y no avisa | `AlarmasContratoTest` | HECHO |
| H1.S2.M5 | Recorrido real: frenar, pedir retiro, liberar, y con cada servicio caído | Ninguna salida mientras está frenado o no se sabe | recorrido en `recorrido/` | HECHO · 2026-12-30: `recorrido/recorrido_freno_con_salida.py` 27 PASS, 0 FAIL: freno nacido del cribado, marca en la billetera y retiro 409 AP-CU149-06 (`evidencia/03-salida-con-freno-real.txt`); las caídas de publicidad y cumplimiento, en `evidencia/01-recorridos-reales.txt` (2026-12-27) |

### H1.S3 — Retiros que se cruzaron (proveedores M13)
**CA:** Dada una coincidencia confirmada, cuando Cumplimiento abre el caso, entonces ve qué retiros salieron después de la hora de confirmación, o que no hubo ninguno. **DoD:** pruebas de servidor, de pantalla y capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Localizar o crear la lectura en `nucleo-financiero` | Devuelve solo los retiros de ese negocio enviados después de la hora, con su hora | `:servicios:nucleo-financiero:integrationTest` | HECHO |
| H1.S3.M2 | Mostrarlo en el caso | Con uno figura; sin ninguno lo dice; si falla, lo dice | `ng test` y capturas | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Los servicios cambiaron desde que e7 se escribió | Unir a ciegas rompe un control que frena dinero | Cada choque se mira a mano y corren las suites completas |
| Se frena sin poder liberar | Un negocio queda trabado | La liberación entra en el mismo trabajo |
