---
tags:
  - caso-uso
  - modulo/03-aportes-pagos-qr-y-conciliacion
codigo: CU-24
criticidad: alta
actores: [Sistema]
normas: [Ley 393 (libros y conservación), plan de cuentas, NIIF]
---

# CU-24 — Registrar el asiento contable de una operación

> **Objetivo.** Que toda operación con dinero tenga su espejo en el mayor por
> doble partida, en la misma transacción, y que **nada se edite jamás**.

## Actores y disparador

- **Actor principal:** el sistema.
- **Disparadores:** acreditación de pago, entrega de fondo, cobertura, devengo o
  cobro de comisión, recarga, retiro, reverso, ajuste.

## Precondiciones

1. Existe la [[cuenta_contable]] destino para cada concepto (el plan de cuentas
   está sembrado y mapeado: `concepto_tarifa.cuenta_ingreso_id`,
   `impuesto.cuenta_contable_id`, `cuenta_billetera.cuenta_contable_id`).

## Flujo principal

1. La operación de negocio arma su juego de partidas.
2. **En la misma transacción que el hecho económico** se crea
   [[asiento_contable]] con `origen_tipo` / `origen_id` apuntando al hecho, y sus
   [[movimiento_contable]].
3. Un trigger valida `SUM(debe) = SUM(haber)` al confirmar el asiento (`R-AUD-05`), **en una sola moneda**: cada cuenta y cada movimiento llevan su moneda, un movimiento es de la moneda de su cuenta (`R-CTB-10`) y un asiento no mezcla monedas (`R-AUD-12`). Sin un tipo de cambio registrado con su fecha no se suman BOB con USD: una operación en dos monedas son dos asientos. Cada movimiento va al debe o al haber, nunca a los dos, y nunca es negativo (`R-AUD-13`); las líneas entran en la misma transacción que crea el asiento, y un asiento en firme no recibe líneas nuevas ni queda con menos de dos (`R-AUD-14`, `R-AUD-05`).
4. El saldo de cada [[cuenta_contable]] tocada avanza con cada línea, **por trigger**
   (`R-CTB-09`, `R-CTB-22`): la aplicación no lo escribe ni tiene permiso para hacerlo. Es
   una copia para mirar: **ningún caso de uso decide con él**, todos suman el mayor. Se
   emite `evento_dominio` en la misma transacción.
5. El asiento entra al [[cierre_diario]] de su fecha ([[CU-51 Ejecutar el cierre diario]]).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | Las partidas no cuadran | La transacción entera falla: **no existe operación sin asiento cuadrado** |
| — | Corrección de un asiento | No se edita: se crea el asiento inverso, se marca `estado = 'REVERSADO'` y se enlaza con `asiento_reversa_id` (`R-AUD-06`, `R-AUD-11`). El inverso **también** tiene que cuadrar (`R-AUD-05`) |
| 1a | Falta la cuenta contable del concepto | El devengo o la operación se rechazan en configuración, no en producción |
| — | Cierre del período contable | Los asientos del período cerrado no admiten inserciones retroactivas sin reapertura autorizada |

## Postcondiciones

- El mayor refleja exactamente la posición de dinero del sistema.
- La suma de saldos de billetera reconcilia contra las cuentas del mayor.

**El saldo guardado contra el mayor (`R-CTB-22`).** Todos los días se comparan todas las
cuentas en una sola lectura y queda una fila en [[control_saldo_contable]], aunque no haya
diferencias. El control no corrige: una diferencia la mira Contabilidad, y mientras exista
la base no deja cerrar el mes ([[CU-100 Abrir y cerrar el período contable]]).

## Contrato · `openapi/nucleo-financiero.yaml`

```ts
export const EntradaCU24 = z.object({
  origenTipo: z.enum(['PAGO','ENTREGA','COBERTURA','COMISION','BILLETERA','AJUSTE']),
  origenId: z.string().uuid(),
  partidas: z.array(z.object({ cuentaCodigo: z.string(), debe: MontoSchema, haber: MontoSchema, moneda: z.enum(['BOB','USD']) })).min(2),
  glosa: z.string().max(200),
}).strict()

export const SalidaCU24 = z.object({
  asientoId: z.string().uuid(),
  numero: z.number().int(),
  totalDebe: MontoSchema,
  totalHaber: MontoSchema,
}).strict()

export const ErroresCU24 = {
  ASIENTO_DESCUADRADO: 'AP-CU24-01',
  CUENTA_INEXISTENTE: 'AP-CU24-02',
  PERIODO_CERRADO: 'AP-CU24-03',
  MONEDA_INCOHERENTE: 'AP-CU24-04',
  REVERSA_NO_COINCIDE: 'AP-CU24-05',
  ORIGEN_PENDIENTE: 'AP-CU24-06',
  EVENTO_ILEGIBLE: 'AP-CU24-07',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU24-08',
  ASIENTO_NO_ENCONTRADO: 'AP-CU24-09',
  HECHO_EN_ESPERA: 'AP-CU24-10',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `ASIENTO_DESCUADRADO` | Debe y haber no coinciden (R-AUD-05) |
| `CUENTA_INEXISTENTE` | El código de cuenta no está en el plan |
| `PERIODO_CERRADO` | El período contable ya se cerró |
| `MONEDA_INCOHERENTE` | El asiento mezcla monedas, o la partida no es de la moneda de su cuenta (`R-AUD-12`, `R-CTB-10`) |
| `REVERSA_NO_COINCIDE` | Las partidas del evento de reversa no son el inverso del asiento original |
| `ORIGEN_PENDIENTE` | El asiento que el evento reversa todavía no llegó: se reintenta, no se descarta |
| `EVENTO_ILEGIBLE` | El asiento propuesto por el evento no se puede leer (origen, importe o moneda inválidos) |
| `FILTRO_DE_LISTADO_INVALIDO` | Libro de asientos: `hasta` es anterior a `desde` |
| `ASIENTO_NO_ENCONTRADO` | Libro de asientos: no hay asiento con ese identificador |
| `HECHO_EN_ESPERA` | Interno: el hecho del ERP está guardado y todavía no se puede asentar; se reintenta solo |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `cuadrarPartidas` | Verifica la igualdad y normaliza signos; puro con pruebas de propiedad |
| Molécula | `AsientoRepositorio` | Alta del asiento y sus movimientos, append-only |
| Molécula | `CuentaContableRepositorio` | Resuelve el código a la cuenta |
| Organismo | `CU24RegistrarAsiento` | Se ejecuta dentro de la transacción del hecho económico |
| Página | — | Sin endpoint: lo dispara el planificador o un evento |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `asiento.registrado` | Actualiza saldos de cuenta y alimenta el cierre diario | Interno |
| `asiento.reversado` | Asiento inverso enlazado al original; dice de qué documento es | `CONTABILIDAD` |

**Consume** los eventos de `garantia` que traen un `asiento` propuesto (`respaldo_reservado`, `respaldo_ampliado`, `respaldo_liberado`, `respaldo_recuperado`, `cobertura_empresarial_aplicada`, `cobertura_empresarial_reversada`) con cuentas **lógicas** que contabilidad mapea al plan por moneda (`aportaya.contabilidad.cuentas-logicas.<LOGICA>.<MONEDA>`; sin mapeo el evento se rechaza y no se asienta). La marca de evento consumido y el asiento van en la misma transacción: un evento repetido produce un solo asiento, y una reversa produce el contra-asiento enlazado, nunca un `UPDATE`.

**Consume** también lo que avisa el ERP (`erp.hecho_contable` y `erp.hecho_contable_anulado`), que no trae cuentas. Cada aviso
queda en [[hecho_contable_recibido]] y se asienta una sola vez (`R-CTB-23`), con la fecha del documento; si ese mes ya cerró, cae
en el primero abierto. Una anulación es el contra-asiento del original. Si el ERP repite un aviso ya asentado, el libro no cambia y
vuelve a avisarle con el mismo asiento, por si el primer aviso se perdió.

| Hecho | Debe | Haber |
| --- | --- | --- |
| `FACTURA_APROBADA` | La cuenta de gasto elegida, o 5.3.02 | 2.3.01 Proveedores |
| `PAGO_REGISTRADO` | 2.3.01 Proveedores | Banco propio |
| `CUENTA_ABIERTA` de publicidad | 1.2.03 Por cobrar, publicidad | 4.2.01 Ingresos por publicidad |
| `COBRO_REGISTRADO` de publicidad | Banco propio | 1.2.03 Por cobrar, publicidad |
| `NOTA_DE_CREDITO_EMITIDA` de publicidad | 4.2.01 Ingresos por publicidad | 1.2.03 Por cobrar, publicidad |

Las cuentas son **provisorias, a confirmar por Contabilidad**. El banco propio (1.1.04) no se usa hasta que alguien lo ponga en
`CUENTA_LOGICA_BANCO_PROPIO_BOB`: mientras tanto los pagos y los cobros esperan, se reintentan solos cada diez minutos, y a los treinta avisa la alarma `ALR-59`. Lo mismo
las ventas de otro tipo, que no tienen cuenta definida. La plata de la empresa no se mezcla con la de la gente (`R-CTB-24`).

## Interfaz

- **App:** No tiene pantalla: sostiene lo que el usuario ve en el panel de transparencia.
- **Backoffice:** Libro mayor con filtro por cuenta, período y origen: `GET /contabilidad/asientos` (2.2.0), con `CONTABILIDAD_LIBRO_LEER`; cada lectura deja rastro en `registro_acceso_datos`.

## Restricciones aplicables

`R-AUD-01` · `R-AUD-05` · `R-AUD-06` · `R-AUD-11` · `R-AUD-12` · `R-AUD-13` · `R-AUD-14` · `R-CTB-02` · `R-CTB-09` · `R-CTB-10` · `R-CTB-22` · `R-CTB-23` · `R-CTB-24`

## Evidencia que deja

[[asiento_contable]] · [[movimiento_contable]] · [[cuenta_contable]] ·
[[cierre_diario]]

## Criterios de aceptación

```gherkin
Dada una entrega de fondo liquidada
Cuando se confirma el asiento
Entonces SUM(debe) = SUM(haber) para ese asiento

Dado un asiento confirmado
Cuando se intenta hacer UPDATE de un movimiento_contable
Entonces la base de datos lo rechaza

Dada una corrección contable
Cuando se ejecuta
Entonces existe un asiento nuevo con asiento_reversa_id apuntando al original

Dado un asiento que mezcla BOB y USD
Cuando se intenta confirmar
Entonces la base de datos lo rechaza (R-AUD-12)

Dado un evento de garantía con un asiento propuesto
Cuando se consume dos veces
Entonces existe un solo asiento que cuadra en su moneda

Dado un evento de reversa de una cobertura ya asentada
Cuando se consume
Entonces nace un contra-asiento enlazado al original y el original queda intacto

Dado un pago confirmado que no se pudo acreditar
Cuando el libro lo consume
Entonces queda como plata que se le debe a alguien, y al resolverlo un contra-asiento lo deja en cero

Dado un evento de entrega devuelta por el banco
Cuando se consume
Entonces nace el contra-asiento y la plata vuelve a la billetera del grupo, una sola vez

Dado el pago nuevo de una entrega cuya devolución todavía no llegó
Cuando se consume
Entonces se rechaza con AP-CU24-06 sin marca, y entra al reintentar cuando la devolución ya está

Dado un evento de devolución del fondo de garantía con su asiento propuesto
Cuando se consume dos veces
Entonces existe un solo asiento que saca la reserva del fondo y cuadra

Dado un evento de devolución del fondo de un fondo cerrado en cero
Cuando se consume
Entonces no se registra ningún asiento

Dado un evento de devolución del fondo cuya cuenta de saldo de usuarios no tiene código en el plan
Cuando se consume
Entonces se rechaza con AP-CU24-02 sin asiento ni marca

# Libro de asientos para operadores (nucleo-financiero 2.2.0)
Dada una operación asentada
Cuando un auditor la busca por su origen
Entonces ve el asiento con sus líneas y sus totales iguales
Y queda registrado a quién se leyó

Dados más asientos de una cuenta que los que entran en una página
Cuando se recorren las páginas
Entonces salen todos, del último al primero, sin repetir ni saltear

Dado un asiento de las 23:30 de Bolivia
Cuando se filtra por ese día
Entonces aparece, porque los días son los de Bolivia y los dos extremos se incluyen
Y un rango al revés se rechaza con AP-CU24-08

Dada una entrega que el banco devolvió
Cuando una persona quiere reversarla
Entonces CU-14 la rechaza (AP-CU14-01) y la plata vuelve una sola vez

Dada una entrega que una persona ya reversó
Cuando el banco avisa que la devolvió
Entonces no vuelve otra vez, y el pago nuevo sale

Dado un reverso pedido y todavía sin autorizar
Cuando el banco devuelve la entrega
Entonces la plata vuelve por el banco y autorizarlo después se rechaza

Dado asientos de publicidad, de comisiones y el reverso de uno de publicidad
Cuando se calculan los ingresos por publicidad del mes
Entonces es el haber menos el debe de las cuentas 4.2 y solo lo ve el libro

Dado un mes sin asientos de publicidad
Cuando se calculan los ingresos por publicidad del mes
Entonces no hay valor
```

## Ver también

[[CU-173 Resolver un pago por QR sin aplicar]] · [[CU-174 Resolver una recarga sin acreditar]] · [[CU-245 Cerrar una restitución pendiente]] · [[CU-35 Cerrar la liquidación mensual de ingresos]] · [[CU-50 Conciliar la custodia y verificar el encaje]] · [[CU-51 Ejecutar el cierre diario]] · [[CU-67 Disolver el grupo anticipadamente]] · [[CU-103 Registrar y pagar una factura de proveedor]] · [[CU-192 Controlar que toda operación con plata tenga su asiento]] · [[CU-193 Exportar el libro de asientos]] · [[CU-210 Anular un documento de compra o de cobro]]
[[CU-35 Cerrar la liquidación mensual de ingresos]] · [[CU-50 Conciliar la custodia y verificar el encaje]] · [[CU-51 Ejecutar el cierre diario]] · [[CU-67 Disolver el grupo anticipadamente]] · [[CU-103 Registrar y pagar una factura de proveedor]] · [[CU-230 Controlar el libro contable todos los días]]
