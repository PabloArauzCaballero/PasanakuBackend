> **AVANCE: 7 / 7 — 100 %.**

# Reporte — Volver a enviar una entrega cuya orden rechazó el banco

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-reenvio-entrega-20270101` · PR #1293 (borrador, sin fusionar)
- Peldaño: `TESTED` en servidor y backoffice. CI del PR en verde en `b49615cf49` (22 en verde, 6 omitidas por el flujo). No hay `VERIFIED`: no se ejercitó contra el sistema levantado.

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

## A medias
Ninguna.

## Pendiente
Ninguna.

## Dinero (regla 91.6)
1. Asiento de la orden nueva acreditada: `DESEMBOLSO_CONFIRMADO haber=6000.00`, `POZO_GRUPO debe=6000.00`.
2. Idempotencia: la segunda aprobación devuelve la misma orden (`esNueva=false`); dos aprobadores a la vez dejan una sola (`CU28ReenvioCarrerasTest`).
3. Cuadre: debe 6000.00 = haber 6000.00 = neto de la entrega 6000.00.
4. Reversa: no hay reversa nueva; la devolución por el banco (R-DES-10) no se ejercitó sobre una orden reenviada.
5. Redondeo: no hay división; el monto de la orden nueva es el neto de la entrega.

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Una persona sola reenvía plata | `ReenviarEntregaRechazada` (MismaPersona), condición en el `UPDATE` de `ReenvioRepositorio.aprobar`, `ck_orden_desembolso_reenvio` | `quienPideNoAprueba` |
| Aprobar sin segundo factor | AP-CU28-10 sin convivencia; validador real | `CU28ReenvioStepUpTest` |
| Sin permiso | `@Permiso` por acto en `DesembolsosController` | `ReenvioDeEntregaWebTest` |
| Doble envío o doble pago | `FOR UPDATE` de las órdenes; `referencia_proveedor IS NULL` en la escritura | `CU28ReenvioCarrerasTest` |
| Datos bancarios en logs o URL | La referencia va en el cuerpo, con patrón y largo acotados; la URL solo lleva el id de la orden | `entradaInvalida` |

Riesgo residual: el patrón de la referencia admite dígitos, así que nada impide que alguien escriba ahí un número de cuenta; la pantalla lo advierte.

## Evidencia
`evidencia/esquema.txt`, `pruebas-servidor.txt`, `backoffice.txt`, `gates.txt`, `ci.txt`.

## No cubierto
- Capturas del diálogo (viewports y temas): no se tomaron. El cambio visual está verificado solo por pruebas de componente y axe sin contraste.
- Extremo a extremo contra el sistema levantado y contra un banco real. El proveedor es el simulado (regla 65).
- Las pruebas de `entregas` que necesitan Docker no corrieron en la Mac (16 de integración, 1 de contrato); corrieron en la CI.
- `ENTREGAS_REENVIO_HABILITADO` no se tocó en ningún servidor.

## Desvíos del plan
La primera corrida de CI falló: `SeguridadWebTest` no doblaba el caso de uso nuevo (en local lo había atribuido, mal, a la falta de Docker). Corregido en `b49615cf49`. Ninguno de alcance. Las rutas se implementan en `DesembolsosController`, no en un controlador aparte (las etiquetas del contrato generan una sola interfaz).

## Riesgos residuales
- Si el banco informa el pago de la orden vieja después de enviada la nueva, la nueva no se puede retirar: queda incidencia CRITICA.
- Una entrega con un pago informado sobre una rechazada queda sin reenvío aunque la incidencia se cierre.

## Decisiones y ambigüedades
- Decidido sin confirmar: pide `ENTREGA_EJECUTAR`, aprueba `ENTREGA_AUTORIZAR` (permisos y cargos existentes); acto `EMITIR_DESEMBOLSO`; se usa el proveedor de la orden rechazada y la cuenta apta vigente; un pedido no aprobado se puede reemplazar.
- La pantalla, con un pedido vigente, no ofrece corregirlo; el servidor sí lo permite.
- Para Contabilidad: qué asiento lleva un pago informado sobre una orden rechazada, y cómo se destraba después esa entrega.
- Para el dueño: si la constancia necesita un archivo adjunto además de la referencia y la fecha.
