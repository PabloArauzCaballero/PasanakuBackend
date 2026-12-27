> **AVANCE: 14 / 14 — 100 %.**

# Reporte — El pago automático de la cuota, sobre la tercera tanda

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-pago-automatico-20261227`, desde `59570f1f7`
- Peldaño de evidencia (regla 30): `aportes` en `TESTED`, con PostgreSQL y el rol `svc_aportes` reales. No es más alto porque los servicios no se corrieron juntos: `grupos` es un doble.
- **El interruptor sigue apagado** (`PAGO_AUTOMATICO_HABILITADO=false`) y **no se puede encender todavía**: falta una ruta en `grupos` y hay decisiones abiertas (al final).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Lo propio de #1061 está sobre la base, sin nada de #1060 | `./gradlew :servicios:aportes:testClasses` | PASS |
| H1.S1.M2 | La columna `encendido_por` se agrega a una base anterior, y repetirlo no cambia nada | `psql -f sql/aplicar.sql`, dos veces | PASS · `evidencia/esquema.txt` |
| H1.S1.M3 | Apagado, encenderlo da AP-CU21-16. Habilitado sin la cuenta de servicio, `aportes` no arranca | `integrationTest` y `test` | PASS · `evidencia/pruebas.txt` |
| H1.S2.M1 | El mismo cobro dos veces, seguido o a la vez: un pago y un pedido de débito | `integrationTest --tests '*CU21PagoAutomatico*'` | PASS |
| H1.S2.M2 | A mano y automático a la vez, diez rondas: un solo pago | idem | PASS |
| H1.S2.M3 | Sin saldo suficiente no se debita nada y la cuota queda igual | idem, y `nucleo-financiero` `'*Aporte*'` | PASS |
| H1.S2.M4 | La participación cambió de manos: no se cobra a ninguna de las dos personas | idem | PASS |
| H1.S2.M5 | Apagado en medio de la tanda: no aparece ningún pago después | idem | PASS |
| H1.S2.M6 | Cuota en mora: no se intenta | idem | PASS |
| H1.S2.M7 | Se avisa solo el primer fallo y el del último día | idem | PASS |
| H1.S2.M8 | Caída entre el débito y la cuota pagada: no hay otro débito ni mora, y al volver queda pagada una vez | idem | PASS |
| H1.S3.M1 | Derivados al día | `bash scripts/regenerar.sh` (completo) | PASS · no cambió ningún archivo |
| H1.S3.M2 | Regresión de `aportes` y `notificaciones` | `./gradlew :servicios:aportes:check :servicios:notificaciones:check` | PASS, con la cobertura mínima · 1687 pruebas, 0 fallas (abajo) |
| H1.S3.M3 | Los 17 verificadores | `scripts/verificar_*.py` | PASS · `evidencia/verificadores.txt` |

## A medias
ninguna

## Pendiente
Ninguna microtarea del plan. Para poder encender el interruptor falta:

| Qué | De quién depende |
|---|---|
| La ruta `consultarTitularParaCobro` en `grupos` (persona de hoy y período abierto). El pacto ya está escrito: `contratos/pactos/aportes-grupos-titular-para-cobro.json` | `grupos` |
| Decidir si encenderlo pide confirmación | Dueño |
| Una alerta sobre `aportes.debitos{resultado="CONTRADICCION"}` y otra sobre `aportes.pago_automatico_sin_datos` en `despliegue/alertas/reglas.yml` | Operación |

## Evidencia
- `evidencia/pruebas.txt`: conteos por suite y el nombre de cada prueba del pago automático.
- `evidencia/cuidados.txt`: se quitó cada cuidado del código, de a uno, para ver qué prueba falla.
- `evidencia/esquema.txt` y `evidencia/verificadores.txt`.
- Capturas: ninguna, no hay cambio visual.

```text
BUILD SUCCESSFUL in 6m 6s
rc=0
aportes contractTest: 8 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes integrationTest: 510 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes test: 144 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes testBarrido: 4 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes webTest: 177 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas test: 72 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas testBarrido: 11 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones contractTest: 1 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones integrationTest: 401 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones test: 217 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones testBarrido: 2 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones webTest: 109 pruebas, 0 fallas, 0 errores, 0 salteadas
nucleo-financiero integrationTest: 31 pruebas, 0 fallas, 0 errores, 0 salteadas
TOTAL [1687, 0, 0, 0]
```

Las 1687 se corrieron el 27/12 en una sola regresión. `check` se pasó después: como el código era el mismo, Gradle reusó esos resultados. Un primer `check` dio rojo en la cobertura porque la medía sobre la última corrida parcial de `cuidados.txt`; con la suite completa de `aportes` pasa.

### Dinero (regla 91.6)
1. **Asientos.** `aportes` no asienta: pide el débito y `nucleo-financiero` lo hace. No se tocó ese código. Sus pruebas comprueban, para una cuota de BOB 500,00: DEBE saldo de usuarios 500,00 / HABER saldo de grupos 500,00. No se pegó un volcado del asiento.
2. **Idempotencia.** Dos corridas a la vez: un pago y un pedido de débito. El mismo débito avisado dos veces: la segunda da `DUPLICADO` y la cuota se paga una vez. Con la clave cambiada en cada corrida fallan 11 pruebas.
3. **Cuadre.** `CUConsumoDeAportesTest` compara el mayor, las billeteras y el saldo guardado.
4. **Reversa.** La misma clase prueba el contra-asiento y el reverso del libro: todo vuelve al punto de partida.
5. **Redondeo.** No hay divisiones: se pide el saldo pendiente exacto, como `Dinero` con su moneda. En lo que se agregó a `aportes` no hay `float` ni `double`.

### Seguridad (regla 90.6)
| Qué se cuida | Dónde | Prueba | Queda |
|---|---|---|---|
| Cobrarle a quien no lo encendió | `PagoAutomaticoAlVencer`, con `encendido_por` comparado antes y dentro del cobro | "la participación cambió de manos" | Depende de lo que conteste `grupos` |
| Tocar la participación de otra persona | `PagoAutomaticoDeLaPersona` | 404 en la web, sin escribir | — |
| Cobrar después de apagarlo | La preferencia se toma con `FOR UPDATE` en la transacción del cobro | "apagarlo y cobrar a la vez" | — |
| Datos de personas en el registro | Se anota solo la clase del error y los conteos | Revisión del código | — |

### Entre servicios (regla 98.8)
- Saltos: `aportes` pregunta a `grupos` (HTTP, antes de la transacción) → `aportes` guarda el pago y su evento juntos → `nucleo-financiero` debita → `aportes` da la cuota por pagada, o compensa → `notificaciones` avisa.
- Pactos: el de `grupos`, del lado de `aportes`, en tres niveles. Los del débito y del aviso, de los dos lados.
- Duplicado: probado en los dos servicios. Caída de `grupos`: con un doble que falla, tarda o no contesta. No se cobra y la corrida siguiente lo retoma.
- Mientras `nucleo-financiero` no contesta, la cuota sigue impaga con un pago en proceso, que impide otro pago y la mora.

## No cubierto
- `grupos` de verdad: la ruta no existe. Lo probado es contra un doble que cumple el pacto.
- Los servicios corriendo juntos con Kafka: cada uno se probó por separado, con la misma forma de evento. Tampoco se siguió un `correlationId` de punta a punta.
- La caída se prueba cortando entre los dos pasos, no matando el proceso.
- La app: ninguna pantalla usa todavía el pago automático.
- Que los avisos lleguen al teléfono.

## Desvíos del plan
- La prueba nueva de pagar a mano con la tanda empezada mostró que esa cuota se contaba como `fallidas`, sin cobrar dos veces. Se corrigió: antes de pedir se mira si la cuota todavía se debe, y cuenta como `noCorresponde`.
- No se trajo la prueba de la espera de 24 horas de #1061: necesita la confirmación de #1060.
- `noSeHereda` se volvió a escribir sin el segundo factor, por lo mismo. Sigue comprobando que la persona nueva lo ve apagado.

## Riesgos residuales
- Con cero días de gracia hay un solo intento. Si esa noche la corrida no ocurre, la cuota pasa a mora como cualquier otra.
- Las preferencias guardadas antes de esta columna no dicen quién las encendió: no se cobran hasta que la persona lo encienda de nuevo.

## Cambios de base y de contrato
- Base: `aportes.preferencia_pago_automatico.encendido_por UUID`, admite vacío. Compatible hacia atrás, sin datos que migrar. Las semillas cambian solo en sus comentarios.
- `aportes.yaml` 4.10.0 → 4.11.0: cambian descripciones; ninguna ruta ni campo.
- Evento `aportes.aporte_compensado`: suma `automatico` y `avisar`, opcionales. `notificaciones` ya los entiende.
- Pacto nuevo con `grupos`, propuesto.

## Decisiones y ambigüedades
| Pregunta | Qué se hizo mientras tanto | A quién |
|---|---|---|
| ¿Encenderlo pide confirmación? En #1061 la daba #1060, que no se trae, y la base no tiene una propia | Alcanza la sesión y ser titular; se guarda quién lo encendió | Dueño, por la coordinadora (consultado el 27/12, sin respuesta) |
| ¿Quién agrega la ruta en `grupos`? | No se tocó `grupos` | Coordinadora |
| Un intento por día hasta la mora, con dos avisos | Como en #1061 | Dueño |
