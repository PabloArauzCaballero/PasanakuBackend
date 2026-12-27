---
tags:
  - caso-uso
  - modulo/03-aportes-pagos-qr-y-conciliacion
codigo: CU-193
criticidad: alta
actores: [Contabilidad, Auditoría]
normas: [Ley 393 (libros y conservación), Regla 90.2.7]
---

# CU-193 — Exportar el libro de asientos

> **Objetivo.** Que contabilidad se lleve lo que filtró en un archivo que se pueda comprobar
> completo, y que quede escrito quién lo sacó y de quién era la plata.

## Actores y disparador

- **Actor principal:** quien tiene `CONTABILIDAD_ERP_REPORTES`. Leer el libro no alcanza para exportarlo.
- **Disparador:** el botón «Exportar» del libro de asientos.

## Precondiciones

1. La persona tiene sesión y el permiso.

## Flujo principal

1. Se piden los asientos con los **mismos filtros** del libro.
2. En una sola transacción se leen y se deja una fila `EXPORTACION` en [[registro_acceso_datos]]
   por cada persona alcanzada.
3. El archivo trae una fila por línea del asiento y, al final, la cantidad de asientos y el total
   del debe y del haber **por moneda**. La cabecera `X-Hash-Contenido` lleva su SHA-256.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El filtro trae más de 5000 asientos | `EXPORTACION_DEMASIADO_GRANDE`, sin archivo: no se recorta en silencio |
| 1b | El filtro no trae nada | Archivo con encabezado y cero asientos: «no hubo» es una respuesta |
| 2a | El rastro no se puede escribir | No se entrega el archivo: sin rastro no hay exportación |
| 3a | Un texto empieza como una fórmula (`=`, `+`, `-`, `@`) | Se antepone una comilla simple para que la planilla no lo ejecute |

## Mayor y sumas y saldos

El diario es la exportación de arriba. Sobre el mismo libro salen dos reportes, con los días de Bolivia:

- **Sumas y saldos** (`GET /contabilidad/reportes/sumas-y-saldos`): por cuenta, saldo al empezar, debe, haber y saldo
  final, y el total del debe y del haber por moneda, que tienen que coincidir.
- **Mayor** (`GET /contabilidad/reportes/mayor`): una cuenta, con saldo inicial, cada línea con su saldo corrido y saldo
  final. Hasta 5000 asientos.

El saldo lleva el signo de la naturaleza de la cuenta. Los dos se suman desde las líneas del mayor y dejan su rastro.

## Postcondiciones

- El archivo no se guarda en el servidor ni tiene un enlace que pueda reenviarse.

## Contrato · `openapi/nucleo-financiero.yaml`

`GET /contabilidad/asientos/exportacion`, con los filtros de `listarAsientos`.

```ts
export const ErroresCU193 = {
  EXPORTACION_DEMASIADO_GRANDE: 'AP-CU193-01',
  CUENTA_CONTABLE_INEXISTENTE: 'AP-CU193-02',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `EXPORTACION_DEMASIADO_GRANDE` | El filtro trae más asientos que el tope |
| `CUENTA_CONTABLE_INEXISTENTE` | El código pedido en el mayor no está en el plan |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `CsvDelLibro` | Arma el archivo, neutraliza fórmulas y suma por moneda |
| Molécula | `LibroDeAsientosRepositorio` | Asientos, líneas y rastro |
| Organismo | `CU193ExportarElLibro` | Tope, lectura y rastro en una transacción |
| Página | `RutasDelLibroDeAsientos` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (el rastro es la evidencia) | — | `CONTABILIDAD_ERP_REPORTES` |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Contabilidad › Libro de asientos, botón «Exportar». Sin el permiso no se muestra.

## Restricciones aplicables

`R-SEG-02`

## Evidencia que deja

[[registro_acceso_datos]]

## Criterios de aceptación

```gherkin
Dado un filtro del libro
Cuando se exporta
Entonces el archivo trae las mismas líneas y los totales por moneda coinciden con el mayor
Y queda una exportación registrada por cada persona alcanzada

Dado un filtro que no trae nada
Cuando se exporta
Entonces el archivo sale con cero asientos

Dado un detalle que empieza como una fórmula
Cuando se exporta
Entonces la planilla lo lee como texto

Dado un periodo
Cuando se baja sumas y saldos
Entonces debe y haber coinciden y el saldo es el del mayor

Dada una cuenta
Cuando se baja su mayor
Entonces corre el saldo desde el inicial y queda quien lo saco
```

## Ver también

[[CU-192 Controlar que toda operación con plata tenga su asiento]] · [[CU-24 Registrar el asiento contable de una operación]] · [[CU-58 Definir, programar y exportar un reporte]] · [[ADR-091 Libro de asientos del backoffice]]
