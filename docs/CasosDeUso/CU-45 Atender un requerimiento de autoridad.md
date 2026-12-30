---
tags:
  - caso-uso
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
codigo: CU-45
criticidad: alta
actores: [Legal, Oficial de cumplimiento]
normas: [UIF, requerimientos judiciales y fiscales, secreto financiero]
---

# CU-45 — Atender un requerimiento de autoridad

> **Objetivo.** Responder oficios en plazo, entregando exactamente lo pedido —ni
> más ni menos— y dejando registro de qué se entregó, a quién y con qué respaldo.

## Actores y disparador

- **Actor principal:** área legal.
- **Actor secundario:** oficial de cumplimiento; áreas que aportan información.
- **Disparador:** recepción de un oficio de juzgado, fiscalía, unidad de
  inteligencia financiera, supervisor o administración tributaria.

## Precondiciones

1. El oficio está digitalizado y su autenticidad verificada.

## Flujo principal

1. Se crea [[requerimiento_autoridad]] con `numero_oficio` único,
   `fecha_recepcion`, **`plazo_respuesta` calculado y guardado**, `alcance`,
   `documento_url` y `hash_documento`.
2. Se identifica al `usuario_afectado_id` y se delimita el alcance exacto de lo
   solicitado (períodos, tipos de operación).
3. Se extrae la información. **Cada consulta a datos del afectado queda en
   [[registro_acceso_datos]]** con la justificación = número de oficio (`R-SEG-02`).
4. Si el oficio ordena inmovilizar fondos → [[CU-17 Bloquear saldo por orden de autoridad]].
5. Una persona prepara la respuesta: quedan `respuesta_url`, `preparada_por` y `preparada_en`. Todavía no sale.
6. **Otra persona la revisa y la aprueba** (`R-UIF-15`): quedan `respondido_por` y `respondido_en`, y recién ahí se entrega por el canal
   indicado. Un oficio anterior a esta regla, sin `registrado_por`, también necesita las dos firmas.
7. Se conserva todo el expediente por el plazo legal.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El alcance es ambiguo o excesivo | Se pide aclaración por escrito y se registra; el plazo se gestiona con la autoridad |
| 6a | Cambiaron la respuesta después de que la vio quien aprueba | `AP-CU45-08`: se vuelve a abrir antes de aprobar |
| — | El plazo está por vencer y falta una firma | Avisa la alarma ALR-20 al oficial de cumplimiento |
| 5a | El plazo vence sin responder | Queda vencido y visible; escala a [[hallazgo_auditoria]] y potencialmente a [[observacion_regulatoria]] |
| 3a | Se solicita información de un no cliente | Se responde formalmente que no existe relación, sin exponer datos de terceros |
| — | El oficio impone reserva | No se notifica al titular; el sistema no dispara comunicación en este flujo |

## Postcondiciones

- Existe trazabilidad completa: qué pidieron, qué se entregó, quién lo consultó y
  cuándo se respondió.

## Contrato · `openapi/cumplimiento.yaml`

```ts
export const EntradaCU45 = z.object({
  autoridad: z.enum(['FISCALIA','UIF','ASFI','JUZGADO','SIN','POLICIA']),
  numeroOficio: z.string().max(60),
  plazoRespuesta: z.string().datetime(),
  usuarioAfectadoId: z.string().uuid().optional(),
  alcance: z.string().min(10).max(300),
  documentoUrl: z.string().url(),
  hashDocumento: z.string().length(64),
}).strict()

export const SalidaCU45 = z.object({
  requerimientoId: z.string().uuid(),
  bloqueoSaldoId: z.string().uuid().nullable(),
  accesosRegistrados: z.number().int(),
  respuestaUrl: z.string().url().nullable(),
}).strict()

export const ErroresCU45 = {
  OFICIO_DUPLICADO: 'AP-CU45-01',
  SIN_DOCUMENTO: 'AP-CU45-02',
  ALCANCE_AMBIGUO: 'AP-CU45-03',
  PLAZO_VENCIDO: 'AP-CU45-04',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU45-05',
  APROBADOR_ES_QUIEN_PREPARO: 'AP-CU45-06',
  SIN_RESPUESTA_PREPARADA: 'AP-CU45-07',
  RESPUESTA_CAMBIO: 'AP-CU45-08',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `OFICIO_DUPLICADO` | Ese número ya fue registrado |
| `SIN_DOCUMENTO` | No se actúa sin el oficio y su hash |
| `ALCANCE_AMBIGUO` | Se pide aclaración antes de entregar información |
| `PLAZO_VENCIDO` | Se responde igual y se abre hallazgo |
| `APROBADOR_ES_QUIEN_PREPARO` | Quien preparó la respuesta intentó aprobarla |
| `SIN_RESPUESTA_PREPARADA` | Se quiso ver o aprobar una respuesta que nadie preparó |
| `RESPUESTA_CAMBIO` | La respuesta ya no es la que vio quien aprueba |
| `FILTRO_DE_LISTADO_INVALIDO` | La cola recibió un estado desconocido, o `antesDe` sin `antesDeId` (o al revés) |

**Cola del backoffice (carril A · H9).** `GET /uif/requerimientos` (`listarRequerimientosDeAutoridad`, `REQUERIMIENTO_AUTORIDAD_VER`, con `AUDITORIA_LEER` como
alternativa) pagina por cursor de la más reciente a la más antigua y devuelve autoridad, oficio, plazo, estado y si hay bloqueo de saldo; sin alcance ni enlace al documento.

**Acciones desde el backoffice (carril A · H9).** `POST /uif/requerimientos`
(`registrarRequerimientoDeAutoridad`) y `POST /uif/requerimientos/{requerimientoId}/respuesta`
(`prepararRespuestaDeRequerimiento`) piden `REQUERIMIENTO_AUTORIDAD_GESTIONAR`. `GET .../respuesta`
(`consultarRespuestaDeRequerimiento`, cada lectura queda en la bitácora) y `POST .../respuesta/aprobacion`
(`aprobarRespuestaDeRequerimiento`) piden `REQUERIMIENTO_AUTORIDAD_APROBAR`. Las escrituras llevan `Idempotency-Key`. La respuesta
usa el **plazo y el número de oficio guardados**: el cliente solo manda la URL de la respuesta (un plazo en
el cuerpo es 400), así un plazo falso no puede evitar el hallazgo por respuesta tardía. El mismo oficio
con el mismo hash es un reintento (200); con otro documento, `AP-CU45-01`.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `delimitarAlcance` | Traduce el pedido a un conjunto acotado de datos; puro |
| Molécula | `RequerimientoRepositorio` | Expediente del oficio |
| Molécula | `AccesoDatosRepositorio` | Registra cada consulta con su justificación |
| Organismo | `CU45AtenderRequerimiento` | Transacción: registro, extracción y bloqueo si lo ordena |
| Página | `POST /cumplimiento/requerimientos` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `requerimiento.recibido` | Plazo en el tablero y asignación a legal | `OFICIAL_CUMPLIMIENTO` |
| `requerimiento.respondido` | Archivo de la respuesta con su hash | — |

Al preparar se guarda la huella SHA-256 del archivo de la respuesta (`hash_respuesta`) y quien aprueba manda la del archivo que
revisó: el mismo enlace con otro contenido no se aprueba. El archivo no se guarda en la plataforma; la huella permite comprobar
después que el entregado es el aprobado.

## Interfaz

- **App:** Sin pantalla; si hay bloqueo, el titular ve el número de oficio.
- **Backoffice:** Bandeja de oficios con plazo, alcance y respuesta archivada.

## Restricciones aplicables

`R-SEG-02` · `R-BIL-14` · `R-AUD-08` · `R-UIF-08` · `R-UIF-15`

## Evidencia que deja

[[requerimiento_autoridad]] · [[registro_acceso_datos]] · [[bloqueo_saldo]] (si
aplica) · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un oficio con plazo de 5 días
Cuando se registra
Entonces plazo_respuesta queda guardado y no se recalcula después

Dada la extracción de información para el oficio
Cuando un operador consulta los datos del afectado
Entonces existe un registro_acceso_datos con el número de oficio como justificación

Dado un oficio con plazo vencido sin respuesta
Cuando corre el control diario
Entonces existe un hallazgo_auditoria abierto

Dado oficios con el plazo pasado y otros ya respondidos
Cuando Cumplimiento mira su tablero
Entonces cuenta solo los que pasaron su plazo y siguen sin respuesta

# Cola del backoffice (carril A)
Dados oficios RECIBIDO y RESPONDIDO
Cuando el oficial lista la cola sin filtro
Entonces ve los dos, del recibido más reciente al más antiguo, sin el alcance ni el documento

# Acciones desde el backoffice (carril A)
Dado un oficio registrado con plazo vencido
Cuando una persona prepara la respuesta y otra la aprueba desde el backoffice
Entonces se usa el plazo guardado y se abre el hallazgo aunque el cliente no mande plazo

# Dos personas (R-UIF-15)
Dada una respuesta preparada
Cuando la aprueba otra persona
Entonces sale, y queda quien registro, quien preparo y quien aprobo

Dada una respuesta
Cuando la aprueba quien la preparo
Entonces AP-CU45-06 y no sale

Dado un oficio sin respuesta
Cuando se aprueba o se consulta
Entonces AP-CU45-07

Dada una respuesta vista
Cuando la reemplazan antes de aprobarla
Entonces AP-CU45-08, y quien la reemplazo no aprueba la suya

Dado el mismo enlace con otro archivo
Cuando se aprueba con la huella de lo revisado
Entonces AP-CU45-08 y no sale

Dada una respuesta aprobada
Cuando se quiere preparar o aprobar otra
Entonces AP-CU45-01

Dado un oficio de antes de la regla, sin quien lo registro
Cuando se responde
Entonces tambien necesita dos personas

Dada una respuesta preparada
Cuando se la consulta
Entonces queda en la bitacora quien la abrio

Dado el rol del servicio
Cuando escribe directo en la base salteando el caso de uso
Entonces R-UIF-15 lo rechaza

Dado un oficio que vence manana y otro en cinco dias
Cuando corre la alarma
Entonces cuenta solo el primero, hasta que sale
```

## Ver también

[[CU-17 Bloquear saldo por orden de autoridad]] · [[CU-43 Remitir los reportes mensuales a la UIF]] · [[CU-44 De alerta de monitoreo a reporte de operación sospechosa]] · [[CU-53 Elevar un reclamo a segunda instancia]] · [[CU-58 Definir, programar y exportar un reporte]]
