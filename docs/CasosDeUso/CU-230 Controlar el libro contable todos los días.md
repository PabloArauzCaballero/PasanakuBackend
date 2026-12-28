---
tags:
  - caso-uso
  - modulo/03-aportes-pagos-qr-y-conciliacion
codigo: CU-230
criticidad: critica
actores: [Sistema, Contabilidad, Tesorería]
normas: [NIIF, ASFI control interno]
---

# CU-230 — Controlar el libro contable todos los días

> **Objetivo.** Que si falta un asiento, alguien se entere esa misma noche; y que la
> diferencia no se dé por resuelta porque lo dice una sola persona.

## Actores y disparador

- **Actor principal:** el sistema, dos veces por noche.
- **Actores secundarios:** Contabilidad y Tesorería, que explican y cierran los casos.

## Precondiciones

1. El plan de cuentas está sembrado.
2. Para comparar con el banco hace falta la conciliación de cada cuenta de custodia
   ([[CU-50 Conciliar la custodia y verificar el encaje]]). Sin ella se informa «sin dato».

## Flujo principal

1. El sistema compara, en una sola foto de la base (`R-CTB-25`):
   - la cuenta de cada masa —personas, grupos, fondo de garantía, sin identificar y
     negocios— con la suma de sus billeteras;
   - el saldo de cada billetera con la suma de sus movimientos;
   - la cuenta de custodia con lo que el banco informó en la última conciliación completa.
2. Deja la constancia en [[control_contable]] y [[resultado_control_contable]], también
   cuando todo coincide.
3. Una diferencia que sigue en la corrida siguiente, por el mismo importe, queda **confirmada** y abre un
   [[caso_contable]]. Con una sola corrida no alcanza: algunos asientos llegan un momento
   después que su movimiento.
4. Suena ALR-73 hasta que no quede ningún caso sin cerrar.
5. Una persona busca la causa y la explica.
6. **Otra persona** revisa la explicación. La devuelve con un motivo, o cierra el caso si
   el último control ya da igual (`R-CTB-26`).

El control no corrige nada. La corrección es un asiento o un contra-asiento, por su camino.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | No hay conciliación de alguna cuenta de custodia | `SIN_DATO`: se muestra, no cuenta como igual ni abre caso (ALR-04 avisa que falta) |
| 1b | El control no corrió en 26 horas | ALR-74 |
| 3a | La diferencia ya tiene un caso sin cerrar | No se abre otro |
| 3b | Vuelve después de cerrada | Se abre un caso nuevo |
| 6a | Lo cierra o lo devuelve quien lo explicó | Rechazo `ES_LA_MISMA_PERSONA` |
| 6b | El último control todavía no da igual | Rechazo `LA_DIFERENCIA_SIGUE` |
| 6c | El caso cambió mientras se miraba | Rechazo `EL_CASO_YA_CAMBIO` |

## Postcondiciones

- Hay constancia de cada corrida, con diferencias o sin ellas.
- Todo caso cerrado tiene explicación y dos personas distintas.

## Contrato · `openapi/nucleo-financiero.yaml`

```ts
export const EntradaExplicacionCU230 = z.object({
  explicacion: z.string().min(10).max(500),
}).strict()

export const EntradaDevolucionCU230 = z.object({
  motivo: z.string().min(10).max(500),
}).strict()

export const ErroresCU230 = {
  CASO_INEXISTENTE:     'AP-CU230-01',
  EL_CASO_YA_CAMBIO:    'AP-CU230-02',
  ES_LA_MISMA_PERSONA:  'AP-CU230-03',
  LA_DIFERENCIA_SIGUE:  'AP-CU230-04',
  CURSOR_INCOMPLETO:    'AP-CU230-05',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CASO_INEXISTENTE` | El caso no existe |
| `EL_CASO_YA_CAMBIO` | El caso no está en el estado que ese paso necesita |
| `ES_LA_MISMA_PERSONA` | Quien explicó intenta cerrar o devolver |
| `LA_DIFERENCIA_SIGUE` | El último control no da igual, o no tuvo con qué comparar |
| `CURSOR_INCOMPLETO` | Al listar, llega una sola parte del cursor |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `ControlContableRepositorio` · `CasosContablesRepositorio` | Comparar, dejar constancia y mover el caso |
| Organismo | `CU230ControlarElLibro` · `ResolverCasoContable` · `ConsultarControlContable` | Cada uno, una transacción |
| Página | `GET /contabilidad/control-diario` · `GET /contabilidad/casos` · `POST /contabilidad/casos/{id}/explicacion`, `/devolucion` y `/cierre` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | Control dos veces por noche | — |
| — | Ver controles y casos, con rastro de lectura | `AUDITORIA_LEER` o rol `CONTABILIDAD` |
| — | Explicar | Rol `CONTABILIDAD` o `TESORERIA` |
| — | Devolver y cerrar | Rol `CONTABILIDAD` |

## Interfaz

- **Backoffice:** en Contabilidad, el resultado del último control, con cuándo corrió, y los
  casos con sus pasos. «Sin dato» se distingue de «igual» con texto, no solo con color.

## Restricciones aplicables

`R-CTB-25` · `R-CTB-26` · `R-CTB-22` · `R-AUD-01`

## Evidencia que deja

[[control_contable]] · [[resultado_control_contable]] · [[caso_contable]] ·
[[paso_caso_contable]]

## Criterios de aceptación

```gherkin
Dado un libro que coincide con las billeteras y con el banco
Cuando corre el control
Entonces deja su constancia y no abre ningún caso

Dado un movimiento de billetera sin su asiento
Cuando el control corre dos veces
Entonces la segunda confirma la diferencia y abre un solo caso

Dado un caso explicado por una persona
Cuando esa misma persona intenta cerrarlo
Entonces se rechaza con ES_LA_MISMA_PERSONA

Dado un caso explicado y una diferencia que sigue
Cuando otra persona intenta cerrarlo
Entonces se rechaza con LA_DIFERENCIA_SIGUE

Dado un día sin conciliación de la custodia
Cuando corre el control
Entonces la comparación con el banco queda SIN_DATO
```

## Ver también

[[CU-24 Registrar el asiento contable de una operación]] · [[CU-50 Conciliar la custodia y verificar el encaje]] · [[CU-51 Ejecutar el cierre diario]] · [[CU-100 Abrir y cerrar el período contable]]
