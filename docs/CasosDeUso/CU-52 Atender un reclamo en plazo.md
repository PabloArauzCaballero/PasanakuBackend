---
tags:
  - caso-uso
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
codigo: CU-52
criticidad: alta
actores: [Cliente, Punto de Reclamo, Responsable]
normas: [ASFI RNSF Libro 4 Título I — 5 días hábiles, prórroga a 10, conservación 10 años]
---

# CU-52 — Atender un reclamo en plazo

> **Objetivo.** Que todo reclamo tenga número único, plazo guardado, respuesta
> comprensible y —si el cliente tiene razón— reparación efectiva. Los plazos son
> literales y su incumplimiento es observable por el supervisor.

## Actores y disparador

- **Actor principal:** cliente.
- **Actores secundarios:** [[punto_reclamo]] (app, web, teléfono, presencial,
  correo); responsable asignado.
- **Disparador:** ingreso del reclamo por cualquier canal.

## Precondiciones

1. Existe al menos un punto de reclamo activo.

## Flujo principal

1. Se crea [[reclamo_cliente]] con **`codigo` único y correlativo**, `categoria`,
   `producto`, `monto_reclamado`, `canal_ingreso` y `fecha_ingreso`.
2. **Se calcula y se guarda** `plazo_respuesta` = 5 días hábiles administrativos
   desde el ingreso, junto con `dias_habiles_plazo` (`R-CON-01`).
3. Se comunica al cliente su número de reclamo y el plazo.
4. Se asigna `responsable_id` y se investiga; si hay ticket técnico, se enlaza
   `ticket_soporte_id`.
5. Se responde antes del plazo: `fecha_respuesta`, `respuesta` y `resultado`
   (`FAVORABLE`, `DESFAVORABLE`, `PARCIAL`, `DESISTIDO`).
6. Si el resultado es favorable y hay monto reclamado, **la reparación es
   obligatoria** antes de cerrar: [[CU-33 Devolver comisión y emitir nota de crédito]]
   o transacción de resarcimiento (`R-CON-04`). Tiene que ser la devolución de ese reclamo y esa persona, por el
   mismo monto y moneda, ya autorizada por otra persona (`R-CON-10`): se comprueba con `tarifas` antes de cerrar.
7. Se fija `conservar_hasta` = 10 años y se marca `incluido_en_reporte_mensual`
   para el envío periódico al supervisor.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 5a | Requiere más análisis | Dentro de los 5 días se comunica al cliente la fecha de respuesta: `plazo_prorrogado_hasta` (máximo 10 días) y `prorroga_comunicada_al_cliente_en` (`R-CON-02`) |
| 5b | Se necesita más de 10 días | Además se comunica por escrito al supervisor y al cliente con justificación: `prorroga_comunicada_al_organismo_en` + `justificacion_prorroga` (`R-CON-03`) |
| 5c | Vence sin respuesta | Aparece en el tablero de vencidos y escala a [[hallazgo_auditoria]] |
| 6a | Se rechaza la devolución que se había pedido por el reclamo | Queda una sola tarea para quien los atiende, con fecha límite (`R-CON-09`). No se reabre el reclamo ni se le contesta a la persona: lo decide alguien |
| 6b | La devolución no es de ese reclamo, no coincide el monto o la moneda, o nadie la autorizó | `AP-CU52-10`: el reclamo sigue abierto (`R-CON-10`). Un `PARCIAL` admite devolver menos |
| 6c | `tarifas` no contesta | `AP-CU52-11`: no se cierra a favor sin comprobar; se vuelve a probar |
| — | El cliente no queda conforme | [[CU-53 Elevar un reclamo a segunda instancia]] |
| 4a | El reclamo revela una falla sistémica | Se abre [[evento_riesgo_operativo]] y se evalúa comunicación proactiva a otros afectados |

## Postcondiciones

- Todo reclamo tiene número, plazo guardado, respuesta y —si corresponde—
  reparación trazable.

## Contrato · `openapi/cumplimiento.yaml`

```ts
export const EntradaCU52 = z.object({
  usuarioId: z.string().uuid(),
  puntoReclamoCodigo: z.string(),
  categoria: z.enum(['COMISION','OPERACION_NO_RECONOCIDA','SALDO','SERVICIO','DATOS_PERSONALES','GRUPO']),
  montoReclamado: MontoSchema.optional(),
  descripcion: z.string().min(20).max(4000),
  canalIngreso: z.enum(['APP','WEB','TELEFONO','PRESENCIAL','CORREO']),
}).strict()

export const SalidaCU52 = z.object({
  reclamoId: z.string().uuid(),
  codigo: z.string(),
  plazoRespuesta: z.string().datetime(),
  diasHabilesPlazo: z.number().int(),
  estado: z.enum(['INGRESADO','EN_ANALISIS','RESPONDIDO','CERRADO','ELEVADO']),
}).strict()

export const ErroresCU52 = {
  PUNTO_RECLAMO_INACTIVO: 'AP-CU52-01',
  PRORROGA_EXCEDIDA: 'AP-CU52-02',
  FALTA_REPARACION: 'AP-CU52-03',
  PLAZO_VENCIDO: 'AP-CU52-04',
  RECLAMO_INEXISTENTE: 'AP-CU52-05',
  RECLAMO_YA_CERRADO: 'AP-CU52-06',
  FILTRO_DE_BANDEJA_INVALIDO: 'AP-CU52-07',
  CLAVE_DE_OTRO_RECLAMO: 'AP-CU52-08',
  MONTO_SIN_MONEDA: 'AP-CU52-09',
  DEVOLUCION_NO_CORRESPONDE: 'AP-CU52-10',
  DEVOLUCION_SIN_COMPROBAR: 'AP-CU52-11',
  TAREA_INEXISTENTE: 'AP-CU52-12',
  TAREA_DE_OTRA_PERSONA: 'AP-CU52-13',
  QUIEN_RECHAZO_NO_ATIENDE: 'AP-CU52-14',
  NOTA_INSUFICIENTE: 'AP-CU52-15',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PUNTO_RECLAMO_INACTIVO` | El canal elegido no está habilitado |
| `PRORROGA_EXCEDIDA` | La prórroga supera el máximo sin comunicación al organismo (R-CON-03) |
| `FALTA_REPARACION` | Reclamo favorable con monto exige devolución asociada (R-CON-04) |
| `CLAVE_DE_OTRO_RECLAMO` | La misma clave de idempotencia llegó con otro reclamo |
| `MONTO_SIN_MONEDA` | Un importe se reclama con su moneda |
| `DEVOLUCION_NO_CORRESPONDE` | La devolución no es la de ese reclamo, o nadie la autorizó (R-CON-10) |
| `DEVOLUCION_SIN_COMPROBAR` | No se pudo comprobar: el reclamo sigue abierto (R-CON-10) |
| `TAREA_INEXISTENTE` | La tarea no existe, o es del reclamo de quien mira |
| `TAREA_DE_OTRA_PERSONA` | La tiene otra persona, nadie la tomó o ya está resuelta |
| `QUIEN_RECHAZO_NO_ATIENDE` | Quien rechazó la devolución no atiende su tarea (R-CON-09) |
| `NOTA_INSUFICIENTE` | La nota no explica qué se decidió |
| `PLAZO_VENCIDO` | Se responde igual y escala a hallazgo |
| `RECLAMO_INEXISTENTE` | El reclamo que se consulta, prorroga o responde no existe |
| `RECLAMO_YA_CERRADO` | El reclamo ya tiene otra respuesta (un reintento idéntico del mismo responsable devuelve el recibo, no este error) |
| `FILTRO_DE_BANDEJA_INVALIDO` | La bandeja recibió un estado que no existe o un cursor a medias |

**Bandeja, ficha y respuesta del Punto de Reclamo (backoffice carril A).** `GET /reclamos`
(`listarBandejaDeReclamos`, `RECLAMO_VER`) ordena por el límite vigente —la prórroga si la hay— y
pagina por cursor `(limiteVigente, id)`, sin texto ni persona; sin filtro devuelve los abiertos.
`GET /reclamos/{reclamoId}` (`consultarReclamo`, `RECLAMO_ATENDER`) trae el texto para responder.
`POST /reclamos/{reclamoId}/respuesta` (`responderReclamo`, `RECLAMO_ATENDER`) cierra el reclamo;
repetir la misma respuesta del mismo responsable devuelve el mismo recibo sin otro evento. El monto
viaja como cadena decimal con su `moneda` (desde el contrato 1.1.0, EJEC-7b · B-10): la entrada del reclamo
trae `moneda` OPCIONAL y se guarda en `reclamo_cliente.moneda`; un monto sin moneda se acepta y queda `null`
(ambigüedad A-7: no se supone BOB), y una moneda sin monto no se guarda.

**Freno de una restricción (2.3.0).** `GET /reclamos/usuarios/{usuarioId}/frena-deuda`
(`consultarSiUnReclamoFrenaLaDeuda`, `RECLAMO_FRENO_LEER`) la consulta `garantia` antes de restringir
(CU-27): contesta sí o no, sin decir cuáles son los reclamos, y cada consulta queda en `registro_acceso_datos`.

**Los reclamos de la persona (app).** `GET /reclamos/propios` (`listarMisReclamos`, `PARTICIPANTE`)
devuelve solo los de quien tiene la sesión, el más nuevo primero, con el límite vigente guardado, si se
pasó, el resultado y la respuesta. Pagina por cursor `(fechaIngreso, id)` y no dice quién lo atiende.
`producto` es texto que escribe la persona (hasta 30): no hay catálogo con fuente; definirlo es de Cumplimiento.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `calcularPlazoHabil` | Cinco días hábiles administrativos desde el ingreso; puro |
| Átomo | `evaluarProrroga` | Verifica límite y comunicación exigida |
| Molécula | `ReclamoRepositorio` | Alta, prórroga y respuesta |
| Molécula | `DevolucionRepositorio` | Reparación cuando el resultado es favorable |
| Organismo | `CU52AtenderReclamo` | Transacción: respuesta, reparación y cierre |
| Página | `POST /reclamos` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `reclamo.ingresado` | Código al cliente y reloj del plazo | Ninguno: canal público |
| `reclamo.respondido` | Reparación si corresponde y aviso | `RECLAMO_ATENDER` |
| — (mis reclamos) | — | `PARTICIPANTE`, solo los propios |
| — (bandeja del Punto de Reclamo) | — | `RECLAMO_VER` |
| — (ficha con el texto del reclamo) | — | `RECLAMO_ATENDER` |
| — (si un reclamo frena restringir a la persona: solo sí o no, para `garantia`) | — | `RECLAMO_FRENO_LEER` |
| `reclamo.vencido` | Hallazgo de auditoría | — |

## Interfaz

- **App:** *Ayuda → Escribinos → Hacer un reclamo / Mis reclamos*: código, plazo y estado siempre a la vista.
- **Backoffice:** Bandeja con vencimientos primero; sin reparación no se cierra un favorable.

## Restricciones aplicables

`R-CON-01` · `R-CON-02` · `R-CON-03` · `R-CON-04` · `R-CON-05` · `R-CON-09` · `R-CON-10` · `R-AUD-08`

## Evidencia que deja

[[reclamo_cliente]] · [[instancia_reclamo]] (si se eleva) ·
[[devolucion_comision]] o [[transaccion_billetera]] · [[reporte_regulatorio]]

## Criterios de aceptación

```gherkin
Dado un reclamo ingresado un lunes
Cuando se registra
Entonces plazo_respuesta queda guardado a 5 días hábiles y no se recalcula luego

Dado un reclamo que requiere prórroga
Cuando se comunica al cliente dentro de los 5 días
Entonces plazo_prorrogado_hasta no excede 10 días hábiles

Dado un reclamo con resultado FAVORABLE y monto reclamado de Bs 18
Cuando se intenta cerrar sin devolución asociada
Entonces el cierre se rechaza

Dado un reclamo con monto y su devolución ya autorizada por el mismo monto
Cuando se responde a favor con esa devolución
Entonces el reclamo queda cerrado

Dada una tarea de un reclamo ya contestado y otra que vence antes
Cuando se listan
Entonces la urgente va primero

Dado un reclamo que espera su devolución
Cuando quien la autoriza pregunta la fecha límite
Entonces recibe solo la fecha

# Bandeja y ficha del Punto de Reclamo (backoffice carril A)
Dados tres reclamos abiertos, uno con prorroga
Cuando el operador recorre la bandeja de a dos
Entonces los ve una sola vez, el que vence antes primero, y el prorrogado al final

Dado un reclamo ya respondido
Cuando se consulta la bandeja sin filtro
Entonces no aparece; con el filtro CERRADO si

Dado un reclamo abierto cuyo limite guardado ya paso
Cuando se consulta la bandeja
Entonces aparece vencido, sin que su plazo cambie

Dada una bandeja sin reclamos abiertos
Cuando el operador la consulta
Entonces recibe una pagina vacia y sin cursor, nunca un error

Dado un reclamo ingresado
Cuando quien lo atiende abre su ficha
Entonces ve el texto del reclamo y todavia ninguna respuesta

# Respuesta segura de reintentar
Dado un reclamo respondido
Cuando el mismo responsable repite la misma respuesta
Entonces recibe el mismo recibo y el evento se emitio una sola vez

# Moneda del monto reclamado (EJEC-7b, B-10, ambigüedad A-7, regla 91.1.2; contrato 1.1.0)
Dado un reclamo que declara un monto en USD
Cuando se ingresa y se consulta en la bandeja
Entonces el reclamo guarda y devuelve el monto con su moneda USD

Dado un reclamo que declara un monto sin moneda
Cuando se ingresa
Entonces se acepta y el monto queda con moneda nula, sin suponer BOB

Dado un reclamo que trae moneda pero ningún monto
Cuando se ingresa
Entonces se acepta sin monto y la moneda no se guarda

Dado un reclamo sin contestar al que le queda menos de un día
Cuando se consulta su límite
Entonces figura por vencer y la alarma lo cuenta

Dado un reembolso de cuota pedido desde un reclamo
Cuando llega dos veces el aviso de que se rechazó
Entonces queda una sola tarea de reembolso

Dado un reclamo propio
Cuando quien atiende lo responde
Entonces recibe AP-CU52-16, sigue abierto y otra persona si puede

Dado un reclamo propio
Cuando se intenta cerrarlo en la base
Entonces no se toca ninguna fila

Dado una instancia de un reclamo propio
Cuando quien atiende la resuelve
Entonces recibe AP-CU53-04 y otra persona si puede

Dado un reclamo con una instancia superior
Cuando notificaciones pregunta a quien avisar
Entonces recibe la persona y el codigo y cada lectura deja rastro

Dado un identificador que no es de un reclamo ni de su instancia
Cuando notificaciones pregunta a quien avisar
Entonces no recibe a nadie y no queda rastro
```

## Ver también

[[CU-15 Emitir extracto y certificado de saldo]] · [[CU-19 Reembolsar un pago y atender una disputa]] · [[CU-27 Restringir al deudor e incluirlo en la lista interna]] · [[CU-33 Devolver comisión y emitir nota de crédito]] · [[CU-53 Elevar un reclamo a segunda instancia]] · [[CU-59 Mantener el calendario de días no hábiles]] · [[CU-76 Reseñar a un participante y moderar la reseña]] · [[CU-82 Procesar una respuesta entrante]] · [[Cumplimiento]] · [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]] · [[CU-160 Pedir ayuda y conversar con soporte]]
