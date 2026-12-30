> **AVANCE: 7 / 9 — 77,8 %.**

# Reporte — novena tanda · tarifas y negocios

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-novena-tarifas-y-negocios-20261230`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `CATALOGO_EDITAR` recibe 403 en las 10 rutas que cambian un precio. El código ya lo cumplía (`TarifasController.java`, permisos `TARIFARIO_*` y `TESORERIA_OPERAR`); se agregó la prueba. La única ruta que abre es crear segmentos, que no entra en ningún cálculo (`PrecioDeUnaOperacion.java` no lee segmentos) | pruebas dirigidas (Evidencia) | PASS |
| H2.S1.M1 | Designar representante exige `COMPLETO`; se quitó la variable `SOCIOS_KYB_NIVEL_KYC_MINIMO` | pruebas dirigidas (Evidencia) | PASS |
| H2.S1.M2 | `representanteLegal.verificacionPendiente` marca a quien ya representa con menos; sigue representando. La ficha del backoffice lo muestra | pruebas dirigidas (Evidencia) | PASS |
| H3.S1.M1 | Establecido qué existe del envío: ver «Pendiente» | búsqueda | ver abajo |
| H4.S1.M1 | Confirmar un reclamo por una compra lo tiene solo `TESORERIA`; los `DELETE` lo retiran de bases ya sembradas. El interruptor `PUBLICIDAD_RECLAMOS_HABILITADOS` sigue apagado | pruebas dirigidas (Evidencia) | PASS |
| H6.S1.M1 | `tarifas` cotiza en cero la cuota (`APORTE_ACREDITADO`) con cualquier tarifario | pruebas dirigidas (Evidencia) | PASS |
| H6.S1.M2 | Cambio que falta en `aportes`, escrito abajo | lectura | escrito |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M2 | BLOQUEADO · DECISION_REQUIRED | El dueño define quién «va a pagar» (abajo) |
| H5.S1.M1 | TODO | No se empezó: pide tabla nueva (modelo, DDL generado, catálogo de datos, siembra, contrato, pantalla) y no entró en este turno |

### Aviso de cambio de tarifa (decisión 1)
- Hoy **no se le avisa a nadie**: `tarifas` publica `tarifas.tarifario_en_preaviso` (`CU34PublicarTarifario.java`) y **ningún código de `notificaciones` lo consume**. Nadie produce `notificaciones.aviso_de_tarifario_guardado`, que `tarifas` espera (`ConsumidorDeAvisoDeTarifarioKafka.java`). Los dos pactos existen en `contratos/pactos/` y las plantillas `TARIFARIO_MODIFICADO` están sembradas. Por eso `TARIFAS_PREAVISO_DESDE_CONSTANCIA` debe seguir apagado.
- Ambigüedad: un grupo congela su tarifario (R-TAR-07), así que a sus miembros **no** se les cobra el precio nuevo. Con la comisión de entrega, «quien la va a pagar» todavía no es miembro de nada.
- Para construirlo falta además la lista de personas, que la tienen `grupos` e `identidad` (fuera de este lote).

### Anular una factura (decisión 4)
Propuesta sin construir: tabla `tarifas.pedido_anulacion_factura` (PEDIDA → APROBADA | RECHAZADA, un pedido vivo por factura, aprueba otra persona, R-TAR-33), permisos de pedir y aprobar para Contabilidad, interruptor apagado, y **sin** pasar la factura a `ANULADA` mientras no se defina el registro ante el SIN.

### Cambio que falta en `aportes` (decisión 2)
1. `CU21EmitirOrdenDeCobro.java`: quitar la llamada a `comision.cotizar(...)`; el total de la orden es la cuota, `monto_comision` 0 y `cotizacion_comision_id` nulo. Hoy esa clase **no tiene quién la llame** fuera de las pruebas.
2. Borrar `ComisionDePasanaku.java`, `ComisionDePasanakuPorHttp.java`, la propiedad `aportaya.comisiones.codigo-tarifario` y el pacto `contratos/pactos/aportes-tarifas-cotizar-comision.json`.
3. **No** tocar `AcreditacionDeOrdenDeCobro.java` ni `DevengarComisionDeOrdenCobrada`: las órdenes ya emitidas con comisión se cobran y se asientan como se vieron.

Mientras no se haga, `aportes` sigue cotizando y recibe cero: la orden sale por la cuota.

## Evidencia
Con `pesado-db.sh` (PostgreSQL local) y Gradle `test`, `webTest`, `integrationTest` filtrados por `*CU30*`, `*CU31*`, `*CU34*`, `*CU143*`, `*CU145*`, `*ConfiguracionDeSociosTest` y las pruebas web tocadas:
```text
tarifas:test tests=6 skipped=0 failures=0 errors=0
tarifas:webTest tests=20 skipped=0 failures=0 errors=0
tarifas:integrationTest tests=183 skipped=0 failures=0 errors=0
publicidad:test tests=7 skipped=0 failures=0 errors=0
publicidad:webTest tests=12 skipped=0 failures=0 errors=0
publicidad:integrationTest tests=113 skipped=0 failures=1 errors=0
conversaciones:test tests=6 skipped=0 failures=0 errors=0
conversaciones:webTest tests=2 skipped=0 failures=0 errors=0
--- unica falla (sin Docker ni Kafka en esta Mac):
CU143AvisoAntesDelControlTest > fuera de orden con Kafka real: el que llega antes se aplica al reintentar, y el que nunca aparece queda en la cola de fallos sin frenar a los demás FAILED
    java.lang.IllegalStateException: Could not find a valid Docker environment. Please see logs and check configuration
--
--- backoffice (yarn ng test: matriz de roles, libro, socios)
 Test Files  15 passed (15)
      Tests  134 passed (134)
--- verificadores
19 verificadores corridos
```

## No cubierto
- Peldaño: `TESTED`. Nada corrido contra Kafka, Docker ni un servidor (queda para la CI la prueba de CU-143 con Kafka). Sin prueba visual del cambio en la ficha del representante. La suite completa no se corrió; la prueba del backoffice de la pantalla del representante tampoco.
- La siembra con los `DELETE` no se aplicó dos veces sobre una base ya sembrada.

## Desvíos del plan
- Se cambió una prueba de `conversaciones` (`RespuestasConLaSemillaWebTest`), fuera del lote: fijaba que la jefatura de soporte confirma reclamos, y la decisión lo cambia.
- Orden real: 3, 6, 5, 2 (1 quedó en la pregunta, 4 sin empezar).
- Las pruebas de `publicidad` que ponían al representante en `INTERMEDIO` pasan a `COMPLETO`: cambió el requisito. Se agregó el caso que rechaza `INTERMEDIO`.

## Riesgos residuales
- **Ningún negocio nuevo se puede aprobar** hasta que alguien pueda verificarse con nivel `AVANZADO` (→ `COMPLETO`): el alta de hoy otorga `BASICO`.
- En TEST hay que borrar la variable `SOCIOS_KYB_NIVEL_KYC_MINIMO` (ya no se lee).
- Un rol personalizado que ya tenga `RECLAMO_DE_ENTREGA_CONFIRMAR` lo conserva.

## Decisiones y ambigüedades (para el dueño)
1. ¿Quién recibe el aviso de una tarifa nueva? Recomendación: quienes tienen billetera activa y no están en un grupo con tarifa congelada, solo si algo sube o es nuevo.
2. ¿«Reclamos» es el Punto de Reclamo? Hoy proponen los cargos de soporte (`TICKET_ATENDER`), y `PUNTO_RECLAMO` no lo tiene. Recomendación: dejarlo en soporte.
3. Tesorería confirma ahora las dos salidas (devolver y pagar al negocio). Recomendación: dejarlo así.
4. ¿Qué exige el SIN para anular (plazo, registro, nota)? Lo responde el contador. ¿Aprueba otra persona de Contabilidad o Dirección? Recomendación: otra persona de Contabilidad.
