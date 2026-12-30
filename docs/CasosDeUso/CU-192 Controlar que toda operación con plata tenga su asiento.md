---
tags:
  - caso-uso
  - modulo/03-aportes-pagos-qr-y-conciliacion
codigo: CU-192
criticidad: alta
actores: [Contabilidad, Auditoría, Tesorería]
normas: [Ley 393 (libros y conservación), Regla 91.1.5, Regla 90.2.7]
---

# CU-192 — Controlar que toda operación con plata tenga su asiento

> **Objetivo.** Que contabilidad llegue de una operación a su asiento y vuelva, y que
> encuentre lo que se movió sin asiento y los asientos que no cuadran **antes que un
> auditor**. Es solo lectura: acá no se crea, corrige ni borra nada.

## Actores y disparador

- **Actor principal:** quien tiene `CONTABILIDAD_LIBRO_LEER`: contabilidad, finanzas, tesorería y auditoría; el superadministrador conserva la lectura que ya tenía. Leer la bitácora (`AUDITORIA_LEER`) no alcanza.
- **Disparadores:** revisar el libro, abrir el asiento de una recarga, un retiro, un pago o
  una entrega, o el control periódico de contabilidad.

## Precondiciones

1. La persona tiene sesión de operador con uno de los dos permisos.

## Flujo principal

1. El libro ([[CU-24 Registrar el asiento contable de una operación]]) se filtra por fecha, cuenta, tipo de
   operación, moneda y situación, del asiento más nuevo al más viejo.
2. Cada asiento muestra sus líneas, el total de cada lado **sumado de las líneas**, si
   cuadra, la operación que lo originó y, si fue corregido, el asiento que lo corrige; el que
   corrige muestra el corregido.
3. De una operación se llega a su asiento por cualquiera de los caminos con que se enlazan: el
   movimiento nació con él, el asiento llegó después por evento, o un solo asiento cubre los
   movimientos de varias personas (devolución del fondo).
4. El control parte de los **movimientos** ([[transaccion_billetera]]), no de los asientos: un
   asiento que falta no aparece en ningún listado de asientos.
5. Toda lectura deja su fila en [[registro_acceso_datos]] en la misma transacción. Si el libro no conoce a la
   persona (una entrega), el motivo lo dice.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | Ese tipo de operación todavía no genera asiento | `SIN_REGLA_CONTABLE`: falta la definición de Contabilidad, no es una falla puntual |
| 3b | Debería tenerlo y no lo tiene (también una transferencia de antes de R-CTB-19 a la que todavía no se le agregó) | `SIN_ASIENTO` |
| 3d | Lo tiene, por otro importe o en otra moneda | `ASIENTO_NO_COINCIDE`. Un asiento que cubre a varias personas se compara con la suma de sus movimientos |
| 3c | El libro no conoce plata movida por esa operación | `SIN_MOVIMIENTO`, sin afirmar que falte |
| 4a | La operación es de otro servicio y su evento no llegó (entrega) | El libro no puede saberlo: se cruza con los desembolsos acreditados de `entregas` |
| 2a | El asiento está roto (sin líneas, con dos monedas o descuadrado) | Se muestra igual, marcado: los totales van por moneda y nunca se suman |
| 1a | El período va al revés o pasa los 366 días | `PERIODO_NO_VALIDO` |

## Postcondiciones

- Nada cambió en el mayor. Quedó registrado quién leyó y de quién.

## Contrato · `openapi/nucleo-financiero.yaml`

`GET /contabilidad/asientos` y `GET /contabilidad/asientos/{asientoId}` (de CU-24, con filtros nuevos),
`GET /contabilidad/operaciones/{clase}/{operacionId}`, `GET /contabilidad/operaciones/{clase}?ids=`,
`GET /contabilidad/control`, `GET /contabilidad/control/movimientos-por-revisar` y
`GET /contabilidad/control/asientos-que-no-cuadran`.

La clase `REEMBOLSO` (3.32.0) abre un reembolso con su propio identificador. `reverso` dice qué movimiento se puede pedir reversar y, si hoy no se puede, por qué ([[CU-14 Reversar una transacción]]).

```ts
export const ErroresCU192 = {
  PERIODO_NO_VALIDO: 'AP-CU192-01',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PERIODO_NO_VALIDO` | `hasta` es anterior a `desde`, o el período pasa los 366 días |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `SituacionContable` | Qué significa que un movimiento no tenga asiento; qué tipos no tienen regla |
| Átomo | `AsientoDelLibro` | Totales por moneda y si cuadra |
| Átomo | `PeriodoDeControl` | Días de Bolivia, extremos incluidos y tope |
| Molécula | `ControlContableRepositorio` | Movimientos cruzados con el mayor |
| Molécula | `LibroDeAsientosRepositorio` | Asientos, líneas y rastro |
| Organismo | `CU192ControlarElLibro` · `ConsultarLibroDeAsientos` | Lectura y rastro en una transacción |
| Página | `RutasDelControlContable` · `RutasDelLibroDeAsientos` | Traducen y delegan |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (solo lectura) | — | `CONTABILIDAD_LIBRO_LEER` |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Contabilidad › Libro de asientos, su detalle, la ficha contable de una operación y
  Contabilidad › Control de asientos. Desde recargas, desembolsos y reversos hay un enlace al asiento.

## Restricciones aplicables

`R-AUD-05` · `R-AUD-12`

## Evidencia que deja

[[registro_acceso_datos]]

## Criterios de aceptación

```gherkin
Dado un retiro pagado
Cuando contabilidad abre la operación
Entonces ve su movimiento y el asiento enlazado
Y desde ese asiento vuelve a la misma operación

Dada una compra cuyo asiento llegó después por evento
Cuando contabilidad abre la operación
Entonces ve el asiento aunque el movimiento no lo tenga enlazado

Dada una devolución del fondo a dos personas con un solo asiento
Cuando se controla el período
Entonces ninguno de los dos movimientos figura como faltante

Dada una transferencia entre personas de antes de que naciera con su asiento
Cuando contabilidad abre la operación
Entonces dice que le falta

Dada una operación que el libro no conoce
Cuando contabilidad la abre
Entonces responde que no hay movimiento, sin inventar un asiento

Dada una recarga aplicada sin asiento
Cuando se controla el período
Entonces aparece como faltante con su importe y su moneda
Y las que tienen asiento no aparecen

Dado un movimiento cuyo asiento es por otro importe o en otra moneda
Cuando se controla el período
Entonces aparece como asiento que no coincide
Y el que coincide no aparece

Dada una recarga cuyo asiento entra y sale de la misma cuenta
Cuando se controla
Entonces no coincide, porque la plata nunca llegó a la custodia
Y una transferencia sí puede ser de una sola cuenta

Dada una operación real de cada tipo y su reverso
Cuando se controla
Entonces ninguna figura como asiento que no coincide

Dados más movimientos sin asiento que los que entran en una página
Cuando se recorren las páginas
Entonces salen todos sin repetir ni saltear

Dados un asiento descuadrado, uno sin líneas y uno con dos monedas
Cuando se controla el período
Entonces aparecen los tres y no el que cuadra
Y el libro los lista sin fallar y sin sumar monedas distintas

Dada una entrega asentada y otra que no
Cuando se cruzan con el libro
Entonces cada una dice si tiene su asiento

Dado un asiento corregido por su contra-asiento
Cuando se filtra por situación
Entonces el original sale como reversado y el otro como reversa
Y cada uno nombra al otro

Dados asientos de distinta moneda y tipo de operación
Cuando se filtra por moneda y por tipo
Entonces sale solo lo pedido
```

## Ver también

[[CU-24 Registrar el asiento contable de una operación]] · [[CU-193 Exportar el libro de asientos]] · [[CU-51 Ejecutar el cierre diario]] · [[CU-50 Conciliar la custodia y verificar el encaje]] · [[ADR-091 Libro de asientos del backoffice]]
