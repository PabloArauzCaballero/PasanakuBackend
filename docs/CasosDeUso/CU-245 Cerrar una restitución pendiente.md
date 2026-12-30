---
tags:
  - caso-uso
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-245
criticidad: alta
actores: [Tesorería, Contabilidad]
normas: [ASFI riesgo operativo, contabilidad]
---

# CU-245 — Cerrar una restitución pendiente

> **Objetivo.** Que un reverso que no se pudo hacer porque la plata ya se había gastado no quede abierto para siempre: se recupera, se acuerda en pagos o lo asume la empresa. Lo deciden dos personas y queda en el libro.

## Actores y disparador

- **Actor principal:** una persona de Tesorería que pide el acto.
- **Actor secundario:** una persona de Contabilidad que lo autoriza. Dar por perdida la plata es distinto: la pide Contabilidad y la autoriza Dirección, y sigue apagado.
- **Disparador:** un reverso autorizado que no movió plata ([[CU-14 Reversar una transacción]], `AP-CU14-03`).

## Precondiciones

1. El [[reverso_transaccion]] está `EJECUTADO` y sin transacción espejo.
2. Contabilidad definió con qué cuentas se asienta. Mientras no, no se puede pedir ningún acto.

## Flujo principal

1. Una persona pide un acto, con su motivo y su constancia: `RECUPERADA` (volvió todo lo que faltaba), `ACUERDO` (vuelve en pagos, cada uno con su fecha e importe), `PAGO` (volvió una parte) o `ASUMIDA` (lo que falta es pérdida de la empresa).
2. Otra persona lo autoriza, en otra petición y con su propio token. Ninguna de las dos pidió ni autorizó el reverso, ni tiene una billetera en la operación, propia, de su negocio o de su grupo (`R-BIL-62`).
3. En una sola transacción se escribe el asiento y el acto queda `AUTORIZADO`. Un acuerdo no lleva asiento: todavía no volvió nada.
4. Lo que falta se calcula siempre desde los actos autorizados.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Contabilidad no definió las cuentas de ese acto | `AP-CU245-05`; no se registra nada |
| 1b | El importe es más de lo que falta, o las cuotas del acuerdo no lo suman | `AP-CU245-03` (`R-BIL-63`) |
| 1c | Ya hay un acto esperando para ese reverso | `AP-CU245-02` |
| 1d | Esa constancia ya respalda otro pago | `AP-CU245-06` |
| 1e | Se pide `ASUMIDA` y la empresa no habilitó absorber pérdidas (apagado en todos los entornos) | `AP-CU245-08`; no se registra nada |
| 2a | Autoriza quien lo pidió, o alguien que participó en el reverso | `AP-CU245-04`; nada se escribe |
| 2b | No corresponde | Lo rechaza otra persona, o lo retira quien lo pidió, con su motivo. Se puede pedir de nuevo |
| 3a | Se autoriza dos veces | Hay un solo asiento; la segunda recibe `AP-CU245-02` |
| 4a | El acuerdo se atrasa más que su tolerancia | Vuelve a contar en la alarma de Tesorería. Se pide otro acuerdo o se asume lo que falta |
| — | Un acto autorizado estaba mal | No se deshace: se pide su `CORRECCION`, con las mismas dos personas, que escribe el contra-asiento y vuelve a subir lo que falta |

## Postcondiciones

- Nunca se cobra solo del saldo de una persona. Con `RESTITUCION_DEVOLVER_HABILITADO` (apagado), lo recuperado entra al saldo de quien lo esperaba; si no se le puede entregar, `AP-CU245-09` y no se registra nada.
- Lo que falta está a la vista, con cada pago.

## Contrato · `openapi/nucleo-financiero.yaml`

`listarRestituciones`, `pedirActoDeRestitucion`, `autorizarActoDeRestitucion`, `rechazarActoDeRestitucion`; reclamo: `listarMisCobrosPorReclamar`, `presentarReclamoDeRestitucion`,
`listarReclamosDeRestitucion`, `resolverReclamoDeRestitucion`.

| Error | Cuándo se devuelve |
| --- | --- |
| `RESTITUCION_NO_ENCONTRADA` | `AP-CU245-01`: ese reverso no existe o no dejó nada pendiente |
| `ACTO_NO_PENDIENTE` | `AP-CU245-02`: ya hay un acto esperando, o el que se quiere resolver ya se resolvió |
| `IMPORTE_NO_COINCIDE` | `AP-CU245-03`: no coincide con lo que falta |
| `NO_LO_DECIDE` | `AP-CU245-04`: lo pidió, o participó en el reverso |
| `SIN_DEFINICION_CONTABLE` | `AP-CU245-05`: Contabilidad no definió la cuenta |
| `CONSTANCIA_REPETIDA` | `AP-CU245-06`: ya respalda otro pago |
| `PEDIDO_INVALIDO` | `AP-CU245-07`: falta un dato de ese tipo de acto, o la clave ya identifica otro pedido |
| `PERDIDA_NO_HABILITADA` | `AP-CU245-08`: asumir la pérdida está apagado |

Si una persona tiene parte en la operación se contesta como en el reverso: `AP-CU14-08`, y `AP-CU14-09` si no se pudo comprobar.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `RestitucionesRepositorio` | Los actos, las cuotas y lo que falta |
| Molécula | `AsientoDeRestitucion` | Con qué cuentas, si Contabilidad las definió |
| Organismo | `CU245CerrarRestitucion` | Pedir, autorizar y rechazar |
| Organismo | `ConsultarRestituciones` | El listado con sus actos, y su rastro |
| Página | `RutasDeRestituciones` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `restitucion_por_avisar` | `notificaciones` guarda el aviso y contesta `aviso_guardado` | — |
| `restitucion_de_negocio_por_avisar` | `publicidad` dice quiénes representan al negocio; a cada uno sale su aviso | — |
| — | — | `TESORERIA_OPERAR` para pedir, autorizar y rechazar; para mirar, también `CONTABILIDAD_LIBRO_LEER` |

## Interfaz

- **Backoffice:** *Contabilidad → Restituciones*: cuánto falta, cada acto y qué se puede hacer.

- **App:** *Cobros por revisar* (`/billetera/cobros-por-reclamar`): cuánto, hasta cuándo, y el reclamo (lo resuelve Contabilidad). Si el cobro es de un negocio, se dice que es del negocio; lo ve y lo reclama solo quien todavía lo representa (se le pregunta a `publicidad`; si no contesta, se rechaza y se reintenta). Al autorizar se comprueba de nuevo: el aviso de quien ya no representa no vale y se pide avisar a los de ahora.

## Restricciones aplicables

`R-BIL-62` · `R-BIL-63` · `R-BIL-64`

## Evidencia que deja

[[acto_de_restitucion]] · [[cuota_de_restitucion]] · [[asiento_contable]]

## Criterios de aceptación

```gherkin
Dada una billetera de un negocio
Cuando se quiere cobrarle
Entonces se avisa a quien lo representa y no se cobra hasta que venza su plazo

Dado un aviso guardado por otro negocio
Cuando se quiere cobrar al que debe
Entonces no se cobra hasta avisar también por él

Dado un caso de un negocio ya cerrado
Cuando llega quién lo representa
Entonces no se pide ningún aviso

Dado un aviso vencido a quien ya no representa
Cuando se quiere cobrar
Entonces no se cobra y se pide avisar al representante de ahora

Dado un representante con su reclamo ya rechazado
Cuando responde un segundo negocio suyo
Entonces queda anotado y se puede cobrar

Dado un reverso que no se pudo hacer por falta de saldo
Cuando una persona de Tesorería registra lo recuperado y otra lo autoriza
Entonces queda un asiento que cuadra, no falta nada y ninguna billetera se movió

Dado un acuerdo en dos pagos ya autorizado
Cuando se autoriza el primer pago
Entonces falta exactamente el resto y el acuerdo sigue al día

Dado un reverso al que le falta una parte
Cuando dos personas asumen lo que falta
Entonces esa parte queda como pérdida y la restitución se cierra

Dado un acuerdo cuyo primer pago no llegó
Cuando pasan sus días de tolerancia
Entonces vuelve a la alarma de Tesorería, y registrar el pago atrasado la saca

Dado alguien de Tesorería
Cuando intenta pedir que se dé por perdida una plata
Entonces recibe 403 y no se guarda nada: la pide Contabilidad y la autoriza Dirección

Dado un pedido de dar por perdida una plata
Cuando Contabilidad intenta autorizarlo
Entonces recibe 403: hace falta Dirección

Dado un pago registrado que espera autorización
Cuando Dirección intenta autorizarlo
Entonces recibe 403: lo aprueba Contabilidad

Dado un pago recuperado y la entrega encendida
Cuando otra persona lo autoriza, y se repite la autorización
Entonces entra una sola vez al saldo de quien lo esperaba, con un asiento que cuadra

Dado la entrega encendida y una cuenta contable sin definir
Cuando arranca el servicio
Entonces no arranca

Dado un movimiento que salió de dos billeteras
Cuando se recupera una parte
Entonces cada una recibe en proporción a lo que puso y la suma es exacta

Dada la billetera de quien esperaba inactiva
Cuando se autoriza lo recuperado y después se reactiva
Entonces se registra igual, queda listado y se entrega una sola vez

Dado el aviso previo encendido
Cuando se quiere cobrar sin aviso guardado o con el plazo corriendo
Entonces no se cobra; vencido sin reclamo, sí

Dado el rol real del servicio
Cuando quien debe reclama y alguien sin parte lo ve y lo acepta
Entonces queda aceptado y no se cobra

Dado un reclamo presentado dentro del plazo
Cuando se quiere cobrar antes y después de rechazarlo
Entonces primero no se cobra y después sí

Dado un aviso de otra persona, del futuro, repetido o un reclamo fuera de plazo
Cuando llegan
Entonces no cambian nada
```

## Decisiones pendientes

- Si la empresa puede absorber una pérdida: el dueño. Mientras no, `RESTITUCION_ASUMIR_PERDIDA_HABILITADO` queda en `false`.
- Las cuentas de lo recuperado y de la pérdida: Contabilidad.
- Cómo cobra la persona a la que se le debía el reverso: Tesorería y Contabilidad. Este caso no le acredita nada.

## Ver también

[[CU-14 Reversar una transacción]] · [[CU-24 Registrar el asiento contable de una operación]] · [[Restricciones]]
