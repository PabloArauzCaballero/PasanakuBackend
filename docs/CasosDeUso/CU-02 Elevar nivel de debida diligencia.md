---
tags:
  - caso-uso
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-02
criticidad: alta
actores: [Usuario, Analista de cumplimiento]
normas: [UIF EBR, límites BCB]
---

# CU-02 — Elevar nivel de debida diligencia

> **Objetivo.** Que el usuario pueda operar montos mayores entregando más
> información, y que ese aumento de capacidad sea **consecuencia automática** del
> nivel de conocimiento alcanzado, no de una decisión manual.

## Actores y disparador

- **Actor principal:** usuario que choca contra un límite.
- **Disparadores:** rechazo por límite en [[CU-40 Evaluar límites antes de una operación]];
  vencimiento de [[debida_diligencia]]; recalificación de riesgo por
  [[desvio_perfil]].

## Precondiciones

1. El usuario tiene [[cuenta_billetera]] activa y calificación de riesgo vigente.
2. Existen filas de [[limite_operativo_billetera]] para el nivel destino.

## Flujo principal

1. El sistema muestra qué falta: `debida_diligencia.documentos_requeridos` menos
   `documentos_recibidos` para el `tipo` destino (`ESTANDAR` o `AMPLIADA`).
2. El usuario carga los documentos; se registran en [[expediente_cliente]] y, si
   corresponde, en [[direccion_usuario]] y [[declaracion_origen_fondos]] con
   `documento_respaldo_url` y `hash_documento`.
3. Un analista revisa y aprueba (`aprobada_por`). En nivel `REFORZADA` se exige
   `segunda_revision_por` distinto de `aprobada_por` (**cuatro ojos**).
4. **En la misma transacción**: se cierra la vigencia de la
   [[calificacion_riesgo_cliente]] anterior y se inserta la nueva con
   `nivel_dd_requerido` actualizado y `motivo_cambio`.
5. Se actualiza `cuenta_billetera.nivel_debida_diligencia`. **Los límites no se
   copian**: se resuelven al evaluar, leyendo [[limite_operativo_billetera]] por
   nivel.
6. Se emite `evento_dominio` `NIVEL_DDD_ELEVADO` y se notifica al usuario los
   nuevos topes.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | Documentación insuficiente | `debida_diligencia.estado='OBSERVADA'` con `observaciones`; el nivel no cambia |
| 3b | El usuario es PEP | Se fuerza `tipo='REFORZADA'` y aprobación de nivel superior (`R-UIF-10`) |
| 4a | Cumplimiento está revisando a la persona | El pedido queda `PENDIENTE_2DA` y no se completa hasta que termine. Quien opera ve lo mismo que en cualquier diligencia que espera, sin el motivo |
| — | La debida diligencia vence (`vence_en < now()`) | La cuenta pasa a `LIMITADA`: puede recibir y retirar su saldo, no puede aumentar posición |

## Postcondiciones

- Una sola calificación vigente por usuario (`R-UIF-11`).
- El histórico de calificaciones y diligencias queda intacto y consultable.

## Contrato · `openapi/cumplimiento.yaml`

```ts
export const EntradaCU02 = z.object({
  claveIdempotencia: z.string().uuid(),
  usuarioId:         z.string().uuid(),
  nivelDestino:      z.enum(['ESTANDAR','AMPLIADA','REFORZADA']),
  documentos:        z.array(z.object({ tipo: z.string(), url: z.string().url(), hash: z.string().length(64) })),
}).strict()

export const SalidaCU02 = z.object({
  diligenciaId:      z.string().uuid(),
  estado:            z.enum(['EN_PROCESO','COMPLETA','OBSERVADA']),
  faltantes:         z.array(z.string()),
  limitesNuevos:     z.array(z.object({ concepto: z.string(), monto: MontoSchema })),
}).strict()

export const ErroresCU02 = {
  DOCUMENTACION_INSUFICIENTE: 'AP-CU02-01',
  REQUIERE_SEGUNDA_REVISION: 'AP-CU02-02',
  COINCIDENCIA_PENDIENTE: 'AP-CU02-03',
  NIVEL_NO_ASCENDENTE: 'AP-CU02-04',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `DOCUMENTACION_INSUFICIENTE` | Faltan documentos del nivel destino |
| `REQUIERE_SEGUNDA_REVISION` | Ya no se emite: el PEP queda `PENDIENTE_2DA` (dec6) |
| `MISMA_PERSONA` (`AP-CU02-05`) | Quien aprobó primero intenta dar la segunda revisión |
| `NO_ESPERA_SEGUNDA_REVISION` (`AP-CU02-06`) | La diligencia no está en `PENDIENTE_2DA` |
| `COINCIDENCIA_PENDIENTE` | Ya no se emite: el pedido queda `PENDIENTE_2DA`, sin decir por qué |
| `EN_REVISION` (`AP-CU02-07`) | Se quiere dar la segunda revisión y todavía hay otra sin terminar. Responde «lo está revisando el equipo correspondiente»: ni quién ni por qué |
| `NIVEL_NO_ASCENDENTE` | El destino no es superior al actual |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `faltantesDeNivel` | Compara requeridos contra recibidos; puro |
| Átomo | `calcularProximaRevision` | Periodicidad según el nivel de riesgo |
| Molécula | `DebidaDiligenciaRepositorio` | Expediente y estado |
| Molécula | `CalificacionRiesgoRepositorio` | Cierra la vigencia anterior e inserta la nueva |
| Organismo | `CU02ElevarDiligencia` | Transacción: diligencia, calificación y nivel de la cuenta |
| Página | `POST /usuarios/:id/diligencia` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `diligencia.elevada` | Recalcula límites y notifica los topes nuevos | `PARTICIPANTE` o `ANALISTA_CUMPLIMIENTO` |
| `diligencia.observada` | Aviso con lo que falta | — |

## Interfaz

- **App:** *Aumentá tu límite*: muestra qué desbloquea cada nivel antes de pedir papeles.
- **Backoffice:** Bandeja de diligencias por aprobar, con doble revisión obligatoria para PEP.

## Restricciones aplicables

`R-UIF-09` · `R-UIF-10` · `R-UIF-11` · `R-LIM-01` · `R-LIM-03` · `R-SEG-04` · `R-AUD-08`

## Evidencia que deja

[[debida_diligencia]] · [[calificacion_riesgo_cliente]] (histórico) ·
[[factor_riesgo_evaluado]] · [[declaracion_origen_fondos]] · [[expediente_cliente]]

## Criterios de aceptación

```gherkin
Dado un usuario en nivel SIMPLIFICADA
Cuando completa la documentación de nivel ESTANDAR y un analista la aprueba
Entonces existe una única calificacion_riesgo_cliente vigente con nivel_dd_requerido ESTANDAR
Y la calificación anterior conserva su vigente_hasta

# Revisión de Cumplimiento en curso (contrato 2.4.0): el pedido espera y nada dice por qué
Dado una persona con un caso abierto o con las salidas detenidas
Cuando un analista pide subirla de nivel
Entonces la respuesta y lo guardado son los de cualquier diligencia que espera

Dado una diligencia que esperaba por una revisión de Cumplimiento
Cuando la revisión terminó y otra persona da la segunda
Entonces se completa con el riesgo que le toca

# Cuatro ojos reales (dec6, contrato 2.0.0): la primera firma y la segunda salen del token
Dado un usuario marcado como PEP
Cuando UN analista da la primera firma
Entonces la diligencia queda PENDIENTE_2DA con su firma del token, sin calificacion nueva ni topes nuevos (R-UIF-10)

Dado una diligencia PEP PENDIENTE_2DA
Cuando quien aprobo primero intenta la segunda revision
Entonces AP-CU02-05 y la diligencia sigue pendiente (cuatro ojos reales)

Dado una diligencia PEP PENDIENTE_2DA
Cuando OTRA persona da la segunda revision
Entonces queda COMPLETA con las dos firmas distintas, calificacion ALTO y topes publicados
Y repetirla no duplica nada

Dado una diligencia que no espera segunda revision (ya COMPLETA por otra persona, o inexistente)
Cuando alguien la confirma
Entonces AP-CU02-06 o 404, y nada cambia

Dado dos firmas iguales o una espera sin primera firma
Cuando se escribe directo en la base
Entonces La base no se fia de la aplicacion: dos firmas iguales se rechazan con ck_ddd_cuatro_ojos y una espera sin primera firma con ck_ddd_pendiente_2da

Dado un usuario cuya debida_diligencia venció
Cuando intenta una recarga
Entonces la operación es rechazada y la cuenta figura LIMITADA

# Moneda de los limites nuevos (EJEC-7b, B-10, regla 91.1.2; contrato 1.1.0)
Dado un nivel ESTANDAR con un tope en USD y otro en BOB en el catálogo
Cuando se eleva la diligencia a ESTANDAR
Entonces cada límite nuevo viaja con la moneda de su tope en el catálogo
```

## Ver también

[[CU-01 Registro y apertura de billetera]] · [[CU-06 Revisión periódica de conocimiento del cliente]] · [[CU-40 Evaluar límites antes de una operación]] · [[Restricciones]]
