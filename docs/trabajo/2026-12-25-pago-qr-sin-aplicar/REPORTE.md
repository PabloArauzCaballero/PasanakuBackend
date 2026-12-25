> **AVANCE: 11 / 11 — 100 %.**

# Reporte — Todo pago QR confirmado queda registrado (condición 74)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h14`
- Peldaño alcanzado: `VERIFIED` en servidor (servicios reales) y en pantalla (capturas con API simulada). Falta la CI completa.

**Qué cambia:** si la pasarela confirma un pago y no corresponde a la cuota, la plata queda en el libro y en una pantalla de Tesorería. Antes se descartaba en silencio. Si la cuota se sigue debiendo, se acredita sola aunque la orden haya vencido.

**Hallazgo del recorrido, ya corregido:** un aviso firmado de pago **rechazado** dejaba la cuota pagada, porque nadie miraba el tipo de aviso. Existía antes de este trabajo.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | La falla reproducida con el servicio real | aviso firmado por HTTP | [reproduccion.txt](./evidencia/reproduccion.txt) |
| H1.S2.M1 | `pago_sin_aplicar` y `resolucion_pago_sin_aplicar`, selladas en la base (R-BIL-41) | `:servicios:aportes:integrationTest` | PASS |
| H1.S2.M2 | Ya pagada, otro monto, sin importe, orden inexistente: una fila cada una | `CU173PagoSinAplicarTest` | PASS |
| H1.S2.M3 | Orden vencida con cuota pendiente: se acredita | recorrido, paso 1 | PASS |
| H1.S2.M4 | Diez avisos de dos QR a la vez: un cobro y un pago sin aplicar | recorrido, paso 8 | PASS |
| H1.S3.M1 | Asiento y contra-asiento, en cualquier orden de llegada | `CU24PagoPorAplicarEventosTest`; recorrido, pasos 6, 7 y 9 | PASS |
| H1.S4.M1 | Quien propone no aprueba | recorrido, paso 6: `422 AP-CU173-03` | PASS |
| H1.S4.M2 | Pantalla «Pagos sin aplicar» | 30 capturas miradas, 3 anchos y 2 temas | PASS |
| H1.S5.M1 | Cuatro pactos y sus esquemas | `PagoSinAplicarPactoContratoTest` | PASS |
| H1.S6.M1 | Solo un aviso que confirma el pago mueve dinero | [aviso-rechazado.txt](./evidencia/aviso-rechazado.txt); recorrido, paso 5b | PASS |
| H1.S6.M2 | Suites, guardias y recorrido | abajo | PASS |

## A medias
Ninguna.

## Pendiente
| Qué | Estado | Qué lo destraba |
|---|---|---|
| Devolver un pago que no es de la cuota | Apagado: no existe la acción | El usuario decide si vuelve al saldo de la app o al banco |
| Avisos a la persona | Los eventos se publican con su pacto | E12 |

## Evidencia
```text
aportes: test 139, integrationTest 400 (con base), webTest 160, contractTest 7, testBarrido 4 -> 710 casos, 0 fallas; cobertura OK
nucleo-financiero: las mismas cinco tareas -> 0 fallas (su codigo no cambio desde esa corrida)
corepack yarn ng test --watch=false                   -> 319 archivos, 1949 pruebas
Playwright visual-pagos-sin-aplicar                   -> 30 de 30, consola sin errores
guardias del repositorio                              -> todas en 0
```
Dinero (regla 91.6), de [recorrido.txt](./evidencia/recorrido.txt):
1. **Asientos:** entra `1.1.01 debe 500.00 / 2.1.04 haber 500.00`; al resolverlo, el contra-asiento `2.1.04 debe 500.00 / 1.1.01 haber 500.00`.
2. **Idempotencia:** el mismo aviso dos veces da `DUPLICADO` y el libro no cambia.
3. **Cuadre:** pendientes en `aportes` 2830.00; cuenta 2.1.04 en el libro 2830.00.
4. **Reversa:** pasos 6 (acreditar) y 7 (anular).
5. **Redondeo:** no hay divisiones; el importe es el del aviso.

Entre servicios (98.8): pasarela → `aportes` → Kafka → `nucleo-financiero`. Con núcleo apagado se pagó dos veces; al volver asentó las dos solo. En el medio, la cuota figura pagada y el libro todavía no lo sabe.

Seguridad (90.6): amenaza, que una sola persona haga desaparecer o mueva plata ajena. Control: permiso `TESORERIA_OPERAR` y cuatro ojos en el servicio y en la base (R-BIL-41). Pruebas: `PagosSinAplicarWebTest` (sin token, sin permiso) y `CU173ResolucionEntreDosPersonasTest`.

- Capturas: se generan con `e2e/visual-pagos-sin-aplicar.e2e.ts`; no se versionan.

## No cubierto
- Una pasarela real: no hay ninguna integrada. Su adaptador tiene que decir qué aviso confirma un pago (`confirmaPago`).
- La pantalla contra el servidor real: las capturas usan la API simulada; el servidor se recorrió por HTTP.

## Desvíos del plan
- Las pruebas de CU-100 y CU-21 que esperaban `DESCARTADO` cambiaron porque cambió el requisito: ahora esperan que se acredite o que quede sin aplicar.
- El plan decía «con deuda con el fondo no se aplica solo». Se acredita igual que un QR en término: el reparto de D22 no está conectado para ninguno.
- En el primer recorrido el núcleo mandó dos cobros a la cola muerta: mi entorno local tenía mal la cuenta puente. Corregido el entorno, se repitió entero.

- **Corrección (después de abrir el PR):** la primera versión de este reporte citaba 139 pruebas de `aportes`. Eran solo las unitarias: `test` no incluye las de base. Se corrieron las cinco tareas completas y pasan, sin cambios de código.

## Riesgos residuales
- **D22 sin conectar:** ningún pago por QR descuenta primero la deuda con el fondo de garantía. Ya era así.
- **Mismo pago avisado con otro identificador:** el contrato no trae el número de operación del banco, así que queda como un segundo pago. Tesorería lo compara con el extracto y lo anula entre dos personas.
- **Aviso firmado con cuerpo ilegible o sin identificador:** no se puede saber si es dinero. Queda un error en el registro del servicio, sin caso.
- **Al desplegar:** correr `despliegue/host/crear-topicos.sh`; hay temas nuevos. Entra después de #1064 y de la pila de `aportes` de E1.

## Decisiones y ambigüedades
| Tema | Supuesto | Quién confirma |
|---|---|---|
| Cuenta de los pagos por aplicar | 2.1.04 «Saldos en suspenso no identificados» | Contabilidad |
| Un tipo de aviso desconocido | No mueve dinero y queda guardado | Quien integre la pasarela |
