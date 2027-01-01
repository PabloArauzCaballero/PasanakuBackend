> **AVANCE: 17 / 18 — 94,4 %.**

# Reporte — Volver a enviar una entrega cuya orden rechazó el banco

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-reenvio-entrega-20270101` · PR #1293 (borrador, sin fusionar)
- Peldaño: `TESTED` en servidor y backoffice. No hay `VERIFIED`: no se ejercitó contra el sistema levantado.
- La CI estaba en verde en `b7e2abe15e`, pero la revisión independiente encontró que **una devolución del banco sobre la orden rechazada no frenaba el reenvío** (bolsa 6000, devolución de 1000, salía una segunda orden). Corregido, con la CI en verde sobre `d7d2573ad0`. El #1293 se aprobó en la segunda revisión; los tres ajustes previos a encender el interruptor van en otra rama (`claude/f1-reenvio-ajustes-20270101`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Columnas y restricciones por el modelo; la base rechaza que apruebe quien pidió | `generar_ddl.py`; `aplicar.sql` dos veces | PASS · `evidencia/esquema.txt` |
| H1.S1.M2 | Contrato 7.6.0: consultar, pedir, aprobar | `:servicios:entregas:contractTest` | 16/17; la que falla necesita Docker · `evidencia/pruebas-servidor.txt` |
| H1.S1.M3 | Caso de uso, interruptor apagado, errores AP-CU28-30..34 | `integrationTest --tests '*Reenvio*'` | 12/12 |
| H1.S1.M4 | Negativas, dos a la vez, duplicado, tardía antes/durante/después, asientos | ídem + web + dominio | 12 + 5 + 5, 0 fallas |
| H1.S2.M1 | Acción y diálogo en la bandeja de desembolsos | `typecheck`, `ng test`, `lint` | 552/552, exit 0 · `evidencia/backoffice.txt` |
| H1.S3.M1 | Gates locales | `verificar_*`, `registrar_esquemas`, `regenerar --rapido`, `testBarrido`, spotless | PASS · `evidencia/gates.txt` |
| H1.S3.M2 | PR #1293 en borrador con CI en verde | `gh pr checks 1293` | 22 pass, 6 skipping · `evidencia/ci.txt` |
| H2.S1.M1 | Devolución parcial o total, o incidencia abierta, frena antes del pedido, entre pedido y aprobación y a la vez | `integrationTest --tests '*Reenvio*'` | PASS; rojas sin el control · `evidencia/revision.txt` |
| H2.S1.M2 | Firmas del reenvío atadas a la sesión e inmutables tras aprobar (R-DES-12) | `CU28ReenvioFirmasTest` | PASS; rojas sin los disparadores |
| H2.S1.M3 | Cuenta enmascarada para quien aprueba; no se reenvía a la rechazada; la aprobación lleva la cuenta mirada | `CU28ReenvioCuentaTest`, `ng test` | PASS; 3000/3000 |
| H2.S1.M4 | Constancia FINANCIERO en el catálogo y fuera del DETAIL de PostgreSQL | `CU28ReenvioCuentaTest` | PASS; roja con el DETAIL encendido |
| H2.S1.M5 | La escritura no aprueba con pago informado | `CU28ReenvioDeEntregaTest` | PASS; roja sin la condición |
| H2.S1.M6 | PLAN y REPORTE con la devolución | — | archivos |
| H2.S1.M7 | CI de las correcciones en verde | `gh pr checks 1293` | PASS en `d7d2573ad0` (corridas 53170876791 y 53170876126) · `evidencia/ci.txt` |

| H3.S1.M1 | La devolución frena aunque su incidencia se cierre | `integrationTest --tests '*Reenvio*'` | PASS; roja sin el cambio · `evidencia/ajustes.txt` |
| H3.S1.M2 | Cambiar la constancia anula el pedido; el número lo pone la base | `CU28ReenvioFirmasTest` | PASS; roja sin cada disparador |
| H3.S1.M3 | Rastro de lectura de la cuenta, también apagado | `CU28ReenvioCuentaTest` | PASS; roja sin el registro |

## A medias
### H3.S1.M4 — CI de los ajustes
- Qué anda: pruebas dirigidas y gates en la Mac (`evidencia/ajustes.txt`).
- Qué no anda: nada visto.
- Qué falta exactamente: la corrida de GitHub Actions.
- Dónde quedó: rama `claude/f1-reenvio-ajustes-20270101`, compila.

## Pendiente
Ninguna.

## Dinero (regla 91.6)
1. Asiento de la orden nueva acreditada: `DESEMBOLSO_CONFIRMADO haber=6000.00`, `POZO_GRUPO debe=6000.00`.
2. Idempotencia: la segunda aprobación devuelve la misma orden (`esNueva=false`); dos aprobadores a la vez dejan una sola (`CU28ReenvioCarrerasTest`).
3. Cuadre: debe 6000.00 = haber 6000.00 = neto de la entrega 6000.00.
4. Reversa: no hay reversa nueva. La devolución sobre la orden rechazada (parcial y total) deja incidencia, ningún asiento y ninguna orden nueva. La devolución de una orden ya reenviada no se ejercitó.
5. Redondeo: no hay división; el monto de la orden nueva es el neto de la entrega.

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Una persona sola reenvía plata | `ReenviarEntregaRechazada` (MismaPersona), condición en el `UPDATE` de `ReenvioRepositorio.aprobar`, `ck_orden_desembolso_reenvio` | `quienPideNoAprueba` |
| Aprobar sin segundo factor | AP-CU28-10 sin convivencia; validador real | `CU28ReenvioStepUpTest` |
| Sin permiso | `@Permiso` por acto en `DesembolsosController` | `ReenvioDeEntregaWebTest` |
| Doble envío o doble pago | `FOR UPDATE` de las órdenes | `CU28ReenvioCarrerasTest` |
| Aprobar sobre un pago informado | Impedimento bajo candado y, además, `referencia_proveedor IS NULL` en la escritura (redundante con el candado) | `laEscrituraNoApruebaConPagoInformado` |
| Reenviar plata que ya se movió (devolución sin referencia) | `ReenvioRepositorio.hayAvisoSinConciliar`, en una sentencia posterior al `FOR UPDATE`; la devolución toma el mismo candado de la orden | `CU28ReenvioAvisosDelBancoTest` |
| Reescribir quién pidió o cargó, o borrar la aprobación | `tg_orden_desembolso_firma_*`, `tg_orden_desembolso_reenvio_aprobado` (`docs/Restricciones.md`) | `CU28ReenvioFirmasTest` |
| Enviar a la cuenta que el banco rechazó, o a una distinta de la mirada | `LecturaDelReenvio`, `ExigenciasDelReenvio.exigirLaCuentaMirada` | `CU28ReenvioCuentaTest` |
| La referencia en un error de la base | `logServerErrorDetail: false` en `entregas` | `elErrorDeLaBaseNoRepiteLaReferencia` |
| Datos bancarios en logs o URL | La referencia va en el cuerpo, con patrón y largo acotados; la URL solo lleva el id de la orden | `entradaInvalida` |

Riesgo residual: el patrón de la referencia admite dígitos, así que nada impide que alguien escriba ahí un número de cuenta; la pantalla lo advierte.

## Evidencia
`evidencia/ajustes.txt` (ajustes), `evidencia/revision.txt` (segunda vuelta), `evidencia/esquema.txt`, `pruebas-servidor.txt`, `backoffice.txt`, `gates.txt`, `ci.txt`.

## No cubierto
- Capturas del diálogo (viewports y temas): no se tomaron. El cambio visual está verificado solo por pruebas de componente y axe sin contraste.
- Extremo a extremo contra el sistema levantado y contra un banco real. El proveedor es el simulado (regla 65).
- Las pruebas de `entregas` que necesitan Docker no corrieron en la Mac (16 de integración, 1 de contrato); corrieron en la CI.
- `ENTREGAS_REENVIO_HABILITADO` no se tocó en ningún servidor.

## Desvíos del plan
La primera corrida de CI falló: `SeguridadWebTest` no doblaba el caso de uso nuevo (en local lo había atribuido, mal, a la falta de Docker). Corregido en `b49615cf49`. Segunda vuelta (revisión): además de lo pedido, la aprobación exige `cuentaDestinoId`, para que no salga a una cuenta que quien aprueba no vio. Ninguno de alcance. Las rutas se implementan en `DesembolsosController`, no en un controlador aparte (las etiquetas del contrato generan una sola interfaz).

## Riesgos residuales
- Si el banco informa el pago de la orden vieja después de enviada la nueva, la nueva no se puede retirar: queda incidencia CRITICA.
- Una entrega con un pago informado sobre una rechazada queda sin reenvío aunque la incidencia se cierre.
- Una entrega con **cualquier** devolución avisada por el banco en alguna orden (anotada en la orden o en una incidencia, abierta o cerrada, parcial o total ya conciliada) queda sin reenvío. Es conservador a propósito y queda así; destrabarla hoy no tiene camino en el sistema.
- Las incidencias abiertas que no son devoluciones (diferencias de un pago) frenan mientras sigan abiertas.
- Una devolución que llegue después de aprobada la nueva orden no la retira: queda incidencia CRITICA.
- `logServerErrorDetail` cubre lo que recibe la aplicación `entregas`; el registro del propio servidor PostgreSQL sigue guardando el `DETAIL`. No se tocó ningún servidor.
- Los disparadores de firma confían en `app.usuario_id`, como las demás firmas de la base: quien ejecute SQL suelto con el rol del servicio puede fijarlo.

## Decisiones y ambigüedades
- Decidido sin confirmar: pide `ENTREGA_EJECUTAR`, aprueba `ENTREGA_AUTORIZAR` (permisos y cargos existentes); acto `EMITIR_DESEMBOLSO`; se usa el proveedor de la orden rechazada y la cuenta apta vigente; un pedido no aprobado se puede reemplazar.
- La pantalla, con un pedido vigente, no ofrece corregirlo; el servidor sí lo permite.
- Hoy una orden solo queda `RECHAZADA` por motivos de la cuenta (`ReintentoDeDesembolso.NO_EJECUTADA`), así que en la práctica **siempre hace falta otra cuenta**, y marcada como principal (la emisión prefiere la principal). Se usó la lista que ya impide repetir cuenta en una devolución, que incluye inactiva y moneda distinta. A confirmar con el dueño.
- Para Contabilidad: qué asiento lleva un pago informado sobre una orden rechazada, y cómo se destraba después esa entrega.
- Para el dueño: si la constancia necesita un archivo adjunto además de la referencia y la fecha.
