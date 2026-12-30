---
tags:
  - caso-uso
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
codigo: CU-43
criticidad: alta
actores: [Funcionario responsable, Sistema]
normas: [UIF — remisión hasta el día 15 del mes siguiente, informe en cero]
---

# CU-43 — Remitir los reportes mensuales a la UIF

> **Objetivo.** Que el envío salga a tiempo, con el formato correcto, y que
> **cuando no hubo operaciones también se informe** — omitir el informe en cero es
> incumplimiento igual que omitir el reporte.

## Actores y disparador

- **Actor principal:** funcionario responsable / oficial de cumplimiento.
- **Actor secundario:** proceso programado que arma los archivos.
- **Disparador:** cierre de mes; el calendario del [[catalogo_reporte_regulatorio]].

## Precondiciones

1. El mes anterior está cerrado contablemente ([[CU-51 Ejecutar el cierre diario]]
   de todos sus días).
2. Existen filas activas en [[catalogo_reporte_regulatorio]] con `organismo='UIF'`,
   periodicidad mensual y `plazo_dias`.

## Flujo principal

1. El proceso crea un [[reporte_regulatorio]] por cada catálogo del período, con
   `fecha_limite` calculada y guardada.
2. Se extraen los [[registro_operacion_relevante]] del `periodo_remision`,
   agrupados por `formulario` (PCC-01, ROG-01..04), excluyendo los `exento`.
3. Si un formulario no tiene registros, **igual se genera** el reporte con
   `reporte_en_cero=true` y `cantidad_registros=0` (`R-UIF-06`).
4. Se genera el archivo en el `formato` del catálogo; se guardan `url_archivo` y
   `hash_archivo`.
5. Revisión y aprobación: `revisado_por` y `aprobado_por` distintos de
   `generado_por` (`R-SEG-04`).
6. Se envía y se crea [[envio_regulatorio]] con `numero_constancia` devuelto por el
   organismo.
7. El reporte pasa a `ENVIADO`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 6a | El envío falla | `estado='PENDIENTE'` con `reintentos`; el vencimiento sigue corriendo y es visible |
| — | El organismo observa el envío | Se registra [[observacion_regulatoria]] con `plazo_respuesta` y se responde |
| 1a | Se acerca `fecha_limite` sin reporte generado | Alerta escalada; si vence, se crea [[hallazgo_auditoria]] de severidad alta |
| 2a | Aparecen registros tardíos del período ya enviado | Se genera un envío complementario; **no se edita el archivo original** |

## Postcondiciones

- Queda anotado qué registros entraron ([[registro_en_reporte]]). El que nazca después para ese mes se ve en el control de CU-41;
  el reporte generado no cambia.
- Cada obligación mensual tiene reporte, archivo con hash y constancia de envío o
  motivo documentado de por qué no salió.

## Contrato · `openapi/cumplimiento.yaml`

```ts
export const EntradaCU43 = z.object({
  periodo: z.string().regex(/^\d{4}-\d{2}$/),
  catalogoCodigo: z.string(),
  aprobadoPor: z.string().uuid(),
}).strict()

export const SalidaCU43 = z.object({
  reporteId: z.string().uuid(),
  cantidadRegistros: z.number().int(),
  reporteEnCero: z.boolean(),
  urlArchivo: z.string().url(),
  hashArchivo: z.string().length(64),
  numeroConstancia: z.string().nullable(),
}).strict()

export const ErroresCU43 = {
  PERIODO_SIN_CERRAR: 'AP-CU43-01',
  SEGREGACION_INCUMPLIDA: 'AP-CU43-02',
  ENVIO_FALLIDO: 'AP-CU43-03',
  FUERA_DE_PLAZO: 'AP-CU43-04',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU43-05',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PERIODO_SIN_CERRAR` | Faltan cierres contables del período |
| `SEGREGACION_INCUMPLIDA` | Quien aprueba no puede ser quien generó (R-SEG-04) |
| `ENVIO_FALLIDO` | El organismo no confirmó recepción; se reintenta |
| `FUERA_DE_PLAZO` | Se pasó la fecha límite: se envía igual y se abre hallazgo |
| `FILTRO_DE_LISTADO_INVALIDO` | La cola recibió un estado desconocido, o `antesDe` sin `antesDeId` (o al revés) |

**Cola del backoffice (carril A · H9).** `GET /uif/reportes` (`listarReportesRegulatorios`, CUMPLIMIENTO_REPORTAR, con `AUDITORIA_LEER` como
alternativa) pagina por cursor de la más reciente a la más antigua y devuelve estado, plazo, conteo y monto total con su `moneda` (desde el contrato 1.1.0, EJEC-7b · B-10): `reporte_regulatorio.moneda`, que CU-43 guarda al generar con la de lo que suma —`monto_equivalente_usd`, o sea USD—; `null` en los reportes de antes.

**Acciones desde el backoffice (carril A · H9).** `POST /uif/reportes` (`generarReporteRegulatorio`) y
`POST /uif/reportes/envios` (`aprobarYEnviarReporte`), ambos con `CUMPLIMIENTO_REPORTAR` e `Idempotency-Key`.
El aprobador es la sesión, nunca un id del cuerpo (un campo de más es 400); el formulario se elige del
conjunto cerrado de esta ficha (PCC-01, ROG-01..04). Generar dos veces devuelve el mismo reporte (200); el
mismo aprobador enviando otra vez recibe el envío que ya hay (200) sin registrar un segundo.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `armarArchivo` | Genera el formato del catálogo y su hash; puro |
| Átomo | `calcularFechaLimite` | Plazo desde el catálogo; se guarda, no se recalcula |
| Molécula | `ReporteRegulatorioRepositorio` | Generación y estados |
| Molécula | `EnvioRegulatorioRepositorio` | Constancia y reintentos |
| Molécula | `OrganismoAdaptador` | Canal de envío por organismo |
| Organismo | `CU43RemitirReportes` | Trabajo mensual con doble control antes de enviar |
| Página | `POST /cumplimiento/reportes/:periodo/envio` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `reporte.generado` | Revisión y aprobación | `CUMPLIMIENTO_REPORTAR` |
| `reporte.enviado` | Registro de la constancia | — |
| `reporte.vencido` | Hallazgo de auditoría de severidad alta | — |

## Interfaz

- **App:** Sin pantalla: es proceso interno de cumplimiento.
- **Backoffice:** Calendario regulatorio con vencimientos, estado y constancias.

## Restricciones aplicables

`R-UIF-05` · `R-UIF-06` · `R-SEG-04` · `R-AUD-08`

## Evidencia que deja

[[reporte_regulatorio]] · [[envio_regulatorio]] · [[observacion_regulatoria]] ·
[[registro_operacion_relevante]]

## Criterios de aceptación

```gherkin
Dado un mes con 12 formularios PCC-01 generados
Cuando se arma el reporte
Entonces cantidad_registros es 12 y reporte_en_cero es false

Dado un mes sin ninguna operación sobre umbral
Cuando se arma el reporte
Entonces existe un reporte_regulatorio con reporte_en_cero = true

Dado un reporte cuya fecha_limite venció sin envío
Cuando corre el control diario
Entonces existe un hallazgo_auditoria abierto

# Cola del backoffice (carril A)
Dados reportes GENERADO y ENVIADO
Cuando el oficial lista la cola filtrando por GENERADO
Entonces ve solo los generados, del corte más reciente al más antiguo, con el monto y su moneda

# Acciones desde el backoffice (carril A)
Dado un periodo sin reporte
Cuando el oficial lo genera desde el backoffice dos veces
Entonces el segundo pedido devuelve el mismo reporte marcado como ya existente

Dado un reporte generado por otra persona
Cuando el oficial lo aprueba y envía desde el backoffice
Entonces el aprobador registrado es quien lo pidió, nunca un id enviado por el cliente

# Moneda del monto total (EJEC-7b, B-10, regla 91.1.2; contrato 1.1.0)
Dado un mes con 2 formularios PCC-01
Cuando se arma el reporte
Entonces el reporte_regulatorio guarda el monto total con la moneda de lo que suma, el equivalente en USD

Dado un reporte generado antes de que el reporte guardara su moneda
Cuando el oficial lista la cola
Entonces la fila trae el monto con la moneda vacía, sin suponer BOB
```

## Ver también

[[CU-41 Detectar umbral y registrar formulario PCC-01]] · [[CU-42 Detectar umbral y registrar ROG]] · [[CU-45 Atender un requerimiento de autoridad]] · [[CU-49 Designar al oficial de cumplimiento y capacitar]] · [[CU-58 Definir, programar y exportar un reporte]] · [[CU-59 Mantener el calendario de días no hábiles]]
