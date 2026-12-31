# Plan — Cierre de los tableros (lo pendiente de `25-e16-*`)

- Fecha: 2026-12-27 · Predecesor: `2026-12-25-e16-motor-tableros` (rama `claude/e16-motor-tableros-20261225`) y `2026-12-25-e16-declaracion-con-vencimiento`
- Rama: `claude/f1-cierre-tableros-20261227` · Alarmas nuevas: ALR-80 a ALR-82
- Resultado observable: cada cargo ve las tarjetas de su área, con descarga, metas y avisos.
- Kill-test: un cargo lee por la API un indicador de otra área; o el archivo bajado trae algo que la pantalla oculta.

## Alcance
- IN: las 16 filas de `PENDIENTES.txt` de estas dos carpetas.
- OUT: roles y permisos (`claude/f1-cierre-roles-20261227`), metas con números, `dev`/`test`/`main`, PR de otros.

## Ambigüedades
- D1 (quién fija metas): propone la jefatura del área y aprueba otra persona con `TABLERO_META_APROBAR`, permiso que hoy no tiene ningún cargo. Lo asigna la sesión de roles.
- «Dirección y Auditoría ven todo» (CATALOGO): por cargo, configurable. `AUDITORIA_LEER` deja de abrir todas las áreas.

## H1 — Lo pendiente
| ID | Tarea (ID original) | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Áreas por cargo (E16 H1.S1.M4) | Contabilidad no recibe Sistemas; Dirección todo | pruebas de `auditoria` | HECHO |
| H1.S1.M2 | Portal: a cuál expediente reemplaza (DECL H1.S1.M17) | El nuevo enlaza al anulado | spec del backoffice | HECHO |
| H1.S1.M3 | Descarga CSV y PDF (H3.S1.M8) | Lo oculto sale oculto | prueba del archivo | HECHO |
| H1.S1.M4 | CU-58 genera y entrega el archivo (H3.S1.M9) | Permiso, rastro, vencimiento | integración | HECHO |
| H1.S1.M5 | Metas antes del período (H2.S1.M4) | Período empezado se rechaza | prueba de API | HECHO |
| H1.S1.M6 | Avisos de umbral (H2.S1.M5) | Dos cruces el mismo día, un aviso | integración | HECHO |
| H1.S1.M7 | Valor en curso (H1.S2.M6) | Un importe en curso no se publica | integración | HECHO |
| H1.S1.M8 | Retención y comisiones (H1.S2.M9) | Versión nueva, lo publicado no cambia | pruebas de `grupos` | HECHO |
| H1.S1.M9 | Desgloses (H1.S3.M15) | — | se escribe con el primer desglose | DESCARTADO |
| H1.S1.M10 | Contabilidad (H3.S1.M1) | Coincide con el mayor | `nucleo-financiero`, `erp` | HECHO |
| H1.S1.M11 | Riesgos y mora (H3.S1.M2) | Coincide con consulta directa | `aportes`, `garantia` | HECHO |
| H1.S1.M12 | Cumplimiento y Soporte (H3.S1.M3) | Sin reportes reservados | `cumplimiento` | HECHO · 2026-12-30: pedidos vencidos decididos por el dueño y construidos (solo la cantidad, solo Cumplimiento); en la pila 13/13 y pruebas 16/16 → `evidencia/H1.S1.M12-sin-reservados.txt` |
| H1.S1.M13 | Operaciones (H3.S1.M4) | Coincide | `kyc`, `notificaciones` | HECHO |
| H1.S1.M14 | Marketing (H3.S1.M5) | Coincide | `publicidad` | HECHO |
| H1.S1.M15 | Comercial (H3.S1.M6) | Coincide | `grupos` | HECHO |
| H1.S1.M16 | Sistemas y Dirección (H3.S1.M7) | Dirección ve todo | prueba web | HECHO |
| H1.S1.M17 | El aviso de umbral comprueba el permiso al mandar (revisión) | Quien perdió el área o el cargo no lo recibe y puede apagarlo | `CU80AvisoDeUmbralTest`, `CU98PermisoVigenteTest`, `CUAvisosDeUmbralTest` | HECHO |
| H1.S1.M18 | Pruebas del recorte por área: descarga del tablero y CU-58 (revisión) | Cada una falla sin su control | `IndicadoresPermisosWebTest`, `CU58EntregarArchivoTest` | HECHO |
| H1.S1.M19 | La cobertura automática aplica solo sobre expedientes abiertos, con el candado del expediente | Dado anular y cubrir a la vez, en cualquier orden, el fondo paga solo por expedientes abiertos | `CUCoberturaYAnulacionTest` contra PostgreSQL real | HECHO · `CUCoberturaYAnulacionTest` 15/15 |

`H1.S1.M9` (desgloses) queda descartado en este cierre: no hay ningún desglose sobre el que probarlo; la regla se aplica con el primero. Decisión de la ejecutora, a confirmar.

## H2 — Cierre de la tanda (2026-12-29)
| ID | Tarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Unir la séptima y `dev` | Sin conflictos; generados al día | `regenerar.sh --rapido`, `verificar_*.py` | HECHO |
| H2.S1.M2 | Avisos de `notificaciones` sin Docker | 27 pasan; la de Kafka queda declarada | `pesado-db.sh` | HECHO |
| H2.S1.M3 | Gates dirigidos del cierre | Compila, formato, barrido, unitarias, web y backoffice | `gradlew testClasses spotlessCheck testBarrido test webTest`, `typecheck`, `lint` | HECHO |
| H2.S2.M1 | §3 Reparto de lo incobrable según ADR-056 A5 | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `RepartoDelCierreA5Test` 3/3, `CUCierreDelModeloATest` 11/11 · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S2.M2 | §3 El cierre cuadra después de una cobertura | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CUCierreDelModeloATest` 11/11 · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S2.M3 | §3 `deuda_abonada` mueve la billetera del fondo en la misma transacción | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CU24RecuperacionEnBilleteraTest` 7/7 · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S2.M4 | §3 Un grupo no pasa por CU-29 y por el cierre | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CUCierreDelModeloATest` 11/11 · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S3.M1 | §2 Adaptador de `SaldoDelFondoEnElMayor` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `SaldoDelFondoPorHttpTest` 2/2, `SaldoDelFondoPactoWebTest` · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S3.M2 | §2 Adaptador de `CriterioDeResiduo` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CriterioDeResiduoPorIdentificadorTest` 1/1; criterio provisorio · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S3.M3 | §2 Crear el fondo de cada grupo | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CUFondoDelGrupoTest` 2/2 · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S3.M4 | §2 Llamar a `AporteAlFondoDelModeloA` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CUReintegroAlFondoTest` 8/8, `CU21CoberturaDelFondoTest` 7/7 · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S3.M5 | §2 Llamar a `CoberturaAutomatica` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CUCoberturaDeLasVencidasTest` 2/2 · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S3.M6 | §2 Llamar a `RecargoPorMoraAutomatico` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | DESCARTADO · reemplazada por el recargo por mora de `aportes` (D34), que ya entra al fondo; llamarla cobraría dos. Lo decide quien ejecuta, a confirmar por el dueño |
| H2.S3.M7 | §2 Llamar a `RecuperacionDeLaDeudaConElFondo` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | DESCARTADO · reemplazada por `ReintegrarAlFondo` (deuda de esa cuota, nunca de otro grupo). Lo decide quien ejecuta, a confirmar por el dueño |
| H2.S3.M8 | §2 Llamar a `SolvenciaPeriodicaDeLosFondos` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `TrabajosDelModeloATest` 1/1, `CUSolvenciaPeriodicaTest` 3/3 · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S3.M9 | §2 Llamar a `CierreDelCicloDelFondo` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | DESCARTADO · reemplazada por `CierreDelFondoDelModeloA` (ADR-056 A5); la vieja reparte mal y la guardia no deja encender mientras se la llame. Lo decide quien ejecuta, a confirmar por el dueño |
| H2.S3.M10 | §2 Oyente de `garantia.devolucion_calculada` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | DESCARTADO · reemplazada: el cierre nuevo publica `garantia.fondo_devuelto`, no `devolucion_calculada`. Lo decide quien ejecuta, a confirmar por el dueño |
| H2.S3.M11 | §2 Oyente de `garantia.cobertura_sin_saldo` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CU80AvisoDelFondoDelGrupoTest`, `ConsumidorDeAvisosDelFondoKafkaTest`; `grupos` es un doble · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |
| H2.S3.M12 | §2 Oyente de `garantia.fondo_en_alerta` | Ver `docs/operacion/modelo-a-como-encender.md` | prueba roja antes y verde después | HECHO · `CU80AvisoDelFondoDelGrupoTest`, `ConsumidorDeAvisosDelFondoKafkaTest`; `grupos` es un doble · rojo quitando el arreglo: `evidencia/rojo-por-fila-20261231.txt` |

Las 17 filas que frenaba T11-2 se destrabaron con la decisión 39 del dueño (programar el fondo separado, apagado). Se cerraron el
2026-12-30 contra el código de `dev` (#1260) y las pruebas corridas ese día (`evidencia/filas-modelo-a-20261230.txt`): 13 `HECHO` y 4 `DESCARTADO`. La parte del DoD
«prueba roja antes» **no quedó registrada** para el código que ya existía: lo marcado `HECHO` cumple su CA con la prueba en verde.
`MODELO_A_HABILITADO` sigue apagado.

Decidido por el dueño (2026-12-30): `BITACORA_RESERVADA_LEER` lo llevan los tres cargos de Cumplimiento; Cumplimiento lo confirma antes de usar plata real.
