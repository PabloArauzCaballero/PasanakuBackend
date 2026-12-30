---
tags:
  - caso-uso
  - modulo/09-auditoria-reportes-y-cumplimiento
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
codigo: CU-07
criticidad: media
actores: [Titular de los datos, Responsable de datos]
normas: [Protección de datos, ISO/IEC 27701, ASFI ETF]
---

# CU-07 — Ejercer derechos sobre datos personales

> **Objetivo.** Atender acceso, rectificación, oposición y supresión **sin romper
> la obligación de conservar** información financiera por diez años.

## Actores y disparador

- **Actor principal:** titular de los datos.
- **Actor secundario:** Cumplimiento, con el permiso `DERECHOS_DATOS_ATENDER`.
- **Disparador:** la persona lo pide desde la app, o Cumplimiento lo carga si llegó por otro canal.

## Precondiciones

1. Si lo pide desde la app, el titular sale de su sesión, nunca del pedido. Si llegó por otro canal, Cumplimiento verifica
   quién es antes de cargarlo.

## Flujo principal

1. Se crea [[solicitud_datos_personales]] con el tipo, lo que escribió la persona y **`fecha_limite_legal` calculada y
   guardada**. El plazo es un compromiso de AportaYa y así se muestra: no cita una norma hasta que Legal la confirme.
2. Antes de pedir que se borren sus datos, la persona ve qué se conserva, cuántos años y con qué base
   ([[politica_retencion]]).
3. Cumplimiento ve la cola por vencimiento. La cola no muestra el nombre completo ni lo que escribió la persona; abrir una
   solicitud sí, y deja [[registro_acceso_datos]].
4. Acceso, rectificación, portabilidad y oposición: Cumplimiento **elige** la respuesta y la solicitud se cierra. El texto que lee la
   persona es fijo (`RespuestaFija`): nadie lo escribe. Lo que haga falta explicar va en una nota interna, que la persona no ve.
5. Borrar los datos exige **dos personas**: una propone, con la fecha de la última actividad y el motivo; otra confirma o
   descarta.
6. Al confirmar se crea [[proceso_anonimizacion]] con `estrategia` y `datos_retenidos_por_ley`. Si la retención sigue
   corriendo **no se borra**: se seudonimiza lo que no es exigible.
7. La solicitud sigue **en proceso** hasta que conste que se ejecutó. Recién ahí se puede dar por cumplida, y lo exige la base.
8. La persona ve en la app el estado, el plazo y la respuesta.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Ya hay un pedido abierto de ese derecho | `AP-CU07-04`: se atiende ese y su plazo no se reinicia |
| 1b | Se repite el mismo envío | Devuelve el mismo pedido |
| 4a | Quien atiende es quien lo pidió | `AP-CU07-06`: lo atiende otra persona |
| 4b | Alguien más la resolvió antes | `AP-CU07-05`: la solicitud ya cambió |
| 5a | Quien confirma es quien propuso | `AP-CU07-06`; la base tampoco lo admite |
| 5b | Se intenta contestar un borrado como cumplido | `AP-CU07-07`: se cumple con dos firmas y su constancia |
| 5c | Aprobar un borrado está apagado (`BORRADO_DE_DATOS_HABILITADO`, por omisión) | `AP-CU07-08`: no se aprueba nada |
| 5d | La persona ya tiene un borrado registrado | `AP-CU07-09`: no se registra otro |
| 6a | El expediente todavía está bajo retención y el catálogo no lo dice | `AP-CU07-03`: no se borra ni queda nada a medias |

## Postcondiciones

- Toda solicitud tiene fecha límite guardada, respuesta y trazabilidad. Cerrada, no cambia.
- Nunca se destruye información que la ley obliga a conservar.
- La respuesta nunca cuenta quién consultó los datos de la persona ni si hay alertas, reportes o revisiones. A quien pide ver o llevarse sus
  datos se le dice lo mismo sobre lo que no se muestra, haya o no algo reservado.
- Quien trabaja en AportaYa y pide lo suyo ve lo mismo que cualquiera: ni la propuesta de borrado, ni su motivo, ni la nota.
- A nadie se le dice que sus datos se borraron sin constancia de que se hizo.

## Contrato · `openapi/auditoria.yaml`

```ts
export const EntradaCU07 = z.object({
  tipo:      z.enum(['ACCESO','RECTIFICACION','CANCELACION','OPOSICION','PORTABILIDAD']),
  descripcion: z.string().min(10).max(1000),
}).strict()

export const ErroresCU07 = {
  IDENTIDAD_NO_VERIFICADA: 'AP-CU07-01',
  RELACION_VIGENTE: 'AP-CU07-02',
  RETENCION_LEGAL_VIGENTE: 'AP-CU07-03',
  YA_HAY_UNA_ABIERTA: 'AP-CU07-04',
  SOLICITUD_NO_RESOLUBLE: 'AP-CU07-05',
  MISMA_PERSONA: 'AP-CU07-06',
  RESPUESTA_NO_CORRESPONDE: 'AP-CU07-07',
  BORRADO_APAGADO: 'AP-CU07-08',
  YA_TIENE_BORRADO: 'AP-CU07-09',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `IDENTIDAD_NO_VERIFICADA` | Reservado; hoy no se devuelve |
| `RELACION_VIGENTE` | Reservado; hoy no se devuelve |
| `BORRADO_APAGADO` | Aprobar un borrado está apagado en el ambiente |
| `YA_TIENE_BORRADO` | La persona ya tiene un borrado registrado |
| `RETENCION_LEGAL_VIGENTE` | La conservación obligatoria impide borrar (R-SEG-06) |
| `YA_HAY_UNA_ABIERTA` | Ya hay un pedido abierto de ese derecho, o la clave es de otro pedido |
| `SOLICITUD_NO_RESOLUBLE` | No existe o ya cambió: hay que volver a mirarla |
| `MISMA_PERSONA` | Nadie atiende su propio pedido ni confirma el borrado que propuso (R-SEG-23) |
| `RESPUESTA_NO_CORRESPONDE` | Ese resultado no corresponde a ese pedido, o la fecha todavía no llegó |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `RetencionLegal` | Qué se conserva por ley y qué se puede borrar |
| Átomo | `RespuestaFija` | Lo único que se le puede contestar a la persona, según lo que pidió |
| Átomo | `LoQueSeConserva` | Lo mismo, dicho para la persona |
| Molécula | `SolicitudDatosRepositorio` | Alta, cola y cambios de estado |
| Molécula | `AnonimizacionRepositorio` | El plan de borrado |
| Organismo | `CU07EjercerDerechos` | Pedir y seguir lo propio |
| Organismo | `AtenderDerechosDeDatos` | Cola, respuesta y las dos firmas |
| Página | `/auditoria/mis-derechos` · `/auditoria/derechos` | Traducen y delegan, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `auditoria.derecho_solicitado` | Nada todavía | `PARTICIPANTE`, o `DERECHOS_DATOS_ATENDER` si llegó por otro canal |
| `auditoria.anonimizacion_planificada` | La ejecución en cada servicio (condición 248, otra entrega) | `DERECHOS_DATOS_ATENDER`, dos personas |

## Interfaz

- **App:** Perfil → *Mis datos*: pedir un derecho y ver el estado, el plazo y la respuesta.
- **Backoffice:** Cumplimiento → *Derechos sobre datos*: cola por vencimiento, detalle, respuesta y las dos firmas.

## Restricciones aplicables

`R-SEG-02` · `R-SEG-06` · `R-SEG-23` · `R-AUD-08` · `R-CON-05`

## Evidencia que deja

[[solicitud_datos_personales]] · [[proceso_anonimizacion]] ·
[[registro_acceso_datos]] · [[consentimiento]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un titular sin relación vigente y con retención vencida
Cuando pide borrar sus datos y dos personas lo aprueban
Entonces queda el plan de borrado total y el pedido sigue en proceso hasta que conste que se hizo

Dado un titular cuya retencion_hasta es futura
Cuando se aprueba su pedido de borrar
Entonces sus datos se seudonimizan
Y datos_retenidos_por_ley enumera lo conservado

Dado una solicitud de acceso
Cuando alguien la abre para atenderla
Entonces existe un registro_acceso_datos con justificación

Dada una solicitud abierta
Cuando otra persona la contesta
Entonces quien pidió ve la respuesta, y nadie más
```

## Ver también

[[CU-09 Cambiar credenciales y solicitar la baja]] · [[CU-16 Cerrar billetera y devolver saldo]] · [[CU-55 Gestionar un incidente de seguridad]] · [[CU-75 Emitir un certificado de reputación verificable]] · [[Cumplimiento]] · [[Restricciones]] · [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]]
