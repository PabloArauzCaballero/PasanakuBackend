---
tags:
  - caso-uso
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
codigo: CU-25
criticidad: alta
actores: [Sistema, Participante, Organizador, Grupo]
normas: [Debido proceso, ASFI Consumidor Financiero, gobernanza del grupo]
---

# CU-25 — Declarar el incumplimiento con descargo y evidencia

> **Objetivo.** Que declarar a alguien incumplido sea un acto con procedimiento
> —aviso, plazo para explicarse, evidencia archivada y decisión motivada— y no la
> consecuencia automática de un contador que llegó a cero.

## Actores y disparador

- **Actor principal:** el sistema, que detecta; **quien decide** es el grupo o el
  organizador según [[politica_sancion]].
- **Disparadores:** vencido el plazo de gracia de una [[obligacion_aporte]];
  devolución de un débito autorizado; reincidencia dentro de la ventana.
- **Detección automática (P-16, REV-19 R19-02):** `aportes` publica `aportes.cuota_en_mora` el día siguiente al fin de
  la gracia (pacto `contratos/pactos/aportes-garantia-cuota-en-mora.json`) y `garantia` abre el expediente por este mismo
  caso de uso, con origen `AUTOMATICO_VENCIMIENTO`, actor sistema (`es_automatico`) y su plazo de descargo. Un expediente
  por obligación. Está habilitado (`aportaya.garantia.expediente-automatico.habilitado`, por omisión `true`
  desde EJEC-19d): el titular del participante lo afirma `grupos` (`GET /grupos/participantes/{id}/titular`, solo
  `SERVICIO_GARANTIA`, pacto `contratos/pactos/garantia-grupos-titular-del-participante.json`); si no responde, no se abre
  nada y el aviso se reintenta.

## Precondiciones

1. La obligación está vencida y su [[politica_mora]] agotada.
2. Existe [[politica_sancion]] vigente para el grupo —o la general si el grupo no
   definió la suya— con `plazo_descargo_dias`, `plazo_apelacion_dias`,
   `prescribe_en_dias` y `requiere_acuerdo_grupo`.
3. Se agotaron los avisos de [[CU-81 Programar recordatorios de aporte]]: **no se
   declara incumplido a quien nunca fue notificado**, y eso se prueba con los acuses.

## Flujo principal

1. Se crea [[registro_incumplimiento]] en estado `PRESUNTO`, con la obligación que
   lo origina, el monto y la fecha de detección. **La fecha límite de descargo se
   calcula en ese momento y se guarda**, en días hábiles según
   [[CU-59 Mantener el calendario de días no hábiles]].
2. Se adjunta la evidencia automática como [[evidencia_incumplimiento]] con
   `es_inmutable = true`: la obligación impaga, los recordatorios enviados con sus
   acuses, los intentos de débito fallidos y el saldo disponible al vencimiento.
   Cada pieza lleva `hash_archivo` cuando es un documento.
3. Se notifica al participante por todos sus canales verificados, con **qué se le
   imputa, cuánto y hasta cuándo puede responder**.
4. El participante presenta [[descargo_participante]] y puede aportar su propia
   [[evidencia_incumplimiento]] (`aportada_por`): comprobante de pago no conciliado,
   falla del canal, hecho de fuerza mayor.
5. Vencido el plazo, se decide:
   - **descargo aceptado** → `REGULARIZADO` o `DESESTIMADO`, y si hubo pago no
     conciliado se abre [[comprobante_manual]] y se corrige la conciliación;
   - **descargo rechazado o ausente** → `CONFIRMADO`, y recién ahí se habilitan
     [[CU-23 Cubrir un incumplimiento con el fondo]], la [[sancion]] y
     [[CU-66 Reemplazar a un participante moroso]].
6. **Cada cambio de estado escribe [[historial_estado_incumplimiento]]** con
   `estado_anterior`, `estado_nuevo`, `motivo`, `monto_asociado`, quién lo ejecutó y
   `es_automatico`. Esa tabla es el expediente: sin ella no hay debido proceso que
   demostrar.
7. Confirmado, se registra [[evento_reputacion]] negativo y se emite
   `evento_dominio` `incumplimiento.confirmado`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | El participante no tiene canal verificado activo | El plazo **no corre** hasta que se acredite el aviso por otra vía; un plazo que corre sin notificación no es un plazo |
| 4a | Paga durante el plazo de descargo | El registro pasa a `REGULARIZADO`; queda el antecedente pero sin sanción |
| 4b | Presenta comprobante de un pago que sí existía | Se corrige la conciliación, se desestima el incumplimiento y **se revierte el evento de reputación con un compensatorio** |
| 5a | El reglamento exige acuerdo del grupo y no se alcanza | El registro queda `PRESUNTO` hasta que se resuelva; no se confirma por silencio |
| 6a | Se intenta editar una evidencia ya cargada | Imposible: `es_inmutable` y la tabla es *append-only* (`R-AUD-01`) |
| — | El incumplimiento prescribe | Cumplido `prescribe_en_dias` sin confirmar, se cierra como `PRESCRITO` y no se puede reabrir por el mismo hecho |
| — | Reincidencia dentro de la ventana | La política puede acortar el plazo de descargo, nunca eliminarlo |
| — | Fuerza mayor documentada | El grupo puede condonar por [[acuerdo]] ([[CU-63 Proponer y votar un acuerdo]]); queda el motivo y la votación |

## Postcondiciones

- Todo incumplimiento confirmado tiene aviso probado, plazo cumplido, evidencia
  archivada y decisión motivada.
- El expediente completo se puede exhibir sin reconstruir nada.

> **La cuota tiene que ser exigible** (2026-12-25, garantia 5.8.0): por un atraso (`APORTE_ATRASADO`, `APORTE_IMPAGO`,
> `APORTE_PARCIAL`) o por vencimiento automático, `garantia` comprueba por sí misma que terminó la gracia, contando el día en
> hora de Bolivia, y que queda saldo; si no, `AP-CU25-16` y nada se escribe. El último día de gracia todavía se puede pagar.
> Si hay un pago de esa cuota confirmándose, no se señala a nadie: `AP-CU25-17` por la ruta, y el aviso automático se
> guarda y se retoma. En el camino automático la persona recibe el aviso, y ve el expediente, recién cuando `aportes` confirmó otra
> vez que debe ([[aviso_de_mora]], `R-GAR-31`): si no contesta, hay un pago en curso o la gracia corre de nuevo, se vuelve a
> preguntar solo. Pedir el aviso a mano antes de eso es 409 `AP-CU25-19`.
> Un solo expediente vivo por cuota (`R-GAR-30`): se abre otro únicamente si el anterior se anuló por error nuestro, con
> motivo de lista cerrada; lleva número, plazo y aviso nuevos, dice a cuál reemplaza y las pruebas del anterior se siguen
> leyendo. El que se cerró por descargo aceptado o por resolución no se reemplaza (*provisorio, a confirmar con Pablo*).
> La fecha la da `aportes` (`finDeGracia`). Los demás tipos no dependen de esa fecha (*a confirmar con Pablo*).

> **Condición 66 · leer lo propio y no correr el plazo a ciegas** (2026-12-25): la persona lee sus expedientes con
> `GET /incumplimientos/mios` y `GET /incumplimientos/mios/{id}`; uno ajeno o inexistente es 404 `AP-CU25-02`. El plazo de
> descargo y el de apelación corren desde que `notificaciones` confirma que guardó el aviso
> ([[constancia_aviso_expediente]], `R-GAR-21`): sin esa constancia el plazo no corre y el expediente nunca queda firme. Si
> mientras corre la persona no puede entrar a su cuenta, el plazo se frena y al volver empieza entero ([[acceso_de_persona]], `R-GAR-22`). Lo mismo, provisoriamente,
> con la cuenta suspendida, que hoy no puede pagar: entero si la cuota venció estando suspendida; si venció antes, sigue con
> los días hábiles que le quedaban. Leer,
> presentar el descargo y apelar admiten la sesión restringida de una cuenta suspendida (CU-134).

> **H3.S6.M2 · apelación del descargo rechazado** (supuesto A2, *a confirmar con Pablo*): el imputado apela dentro del plazo de apelación (`POST /incumplimientos/{id}/descargo/apelacion`); la resuelve otra persona con `INCUMPLIMIENTO_RESOLVER` (`.../apelacion/resolucion`): ni el imputado ni quien resolvió el descargo (`AP-CU25-05`, `AP-CU25-09`; y el trigger `R-GAR-17` en la base). Aceptada, el expediente queda `SUBSANADO`; rechazada, queda firme. Un expediente ajeno o inexistente es 404 `AP-CU25-02` (D4).

> **Anular con dos personas** (2026-12-27, garantia 5.9.0, `R-GAR-32`): si el expediente está mal, una persona con
> `INCUMPLIMIENTO_RESOLVER` propone anularlo con su motivo ([[propuesta_de_anulacion]]) y **otra** confirma o rechaza
> ([[decision_de_anulacion]]); ninguna es la persona del expediente, y rechazar lo hace una sola. Proponer no publica nada
> ni cambia el estado. Confirmar manda el `propuestaId` que se vio y, en una sola transacción, deja `ANULADO_POR_ERROR`,
> revoca su sanción, levanta la restricción y publica `garantia.atraso_desestimado` (`origen: ANULACION`), como un
> descargo aceptado. No se anula lo que ya terminó ni (*supuesto conservador, a confirmar con Pablo*) aquello por lo que
> ya hubo cobertura o deuda. Anulado así **no se reemplaza** (*a confirmar con Pablo*): no lleva motivo de lista cerrada.
> **Confirmar pide segundo factor** (garantia 6.0.0): quien confirma manda en `evidenciaMfa` la evidencia step-up v2 que
> firma `identidad` para el acto `CONFIRMAR_ANULACION_DE_EXPEDIENTE`, audiencia `aportaya-garantia`, atada a este
> expediente y a su monto y moneda. Sin ella, o si es de otra persona, acto, expediente o importe, o venció:
> `AP-CU25-28` y no cambia nada. Proponer y rechazar no la piden.
> Rutas: `GET /incumplimientos/anulaciones`, `GET /incumplimientos/{id}/anulacion` y
> `POST .../anulacion/{propuesta,confirmacion,rechazo}`.

> **Aviso de la anulación** (2026-12-27): con `garantia.atraso_desestimado` de origen `ANULACION`, `notificaciones` avisa
> «Anulamos el caso por mora *código*» (`EXPEDIENTE_ANULADO`) una sola vez, y solo si el aviso de apertura
> (`DESCARGO_HABILITADO`) quedó en la bandeja de esa persona y podía leerlo (o le salió por correo o push). No dice el
> motivo. Dice «Anular el caso no cancela la cuota: si la tenés pendiente, sigue pendiente.»: anular no la paga, y el evento no trae si está pendiente. No deja constancia ni abre plazo.

## Contrato · `openapi/garantia.yaml`

```ts
export const EntradaCU25 = z.object({
  claveIdempotencia: z.string().uuid(),
  obligacionId: z.string().uuid(),
}).strict()

export const EntradaDescargoCU25 = z.object({
  registroId: z.string().uuid(),
  argumento:  z.string().min(20).max(2000),
  evidencias: z.array(z.object({
    tipo: z.enum(['COMPROBANTE','CAPTURA','DOCUMENTO','DECLARACION']),
    descripcion: z.string().max(300),
    urlArchivo: z.string().url().nullable(),
    hashArchivo: z.string().length(64).nullable(),
  })).max(10),
}).strict()

export const SalidaCU25 = z.object({
  registroId: z.string().uuid(),
  estado: z.enum(['PRESUNTO','CONFIRMADO','REGULARIZADO','DESESTIMADO','PRESCRITO']),
  fechaLimiteDescargo: z.string().datetime(),
  evidenciasAutomaticas: z.number().int(),
  habilitaCobertura: z.boolean(),
}).strict()

export const ErroresCU25 = {
  OBLIGACION_NO_VENCIDA:   'AP-CU25-01',
  SIN_AVISO_PROBADO:       'AP-CU25-02',
  PLAZO_DESCARGO_VENCIDO:  'AP-CU25-03',
  DESCARGO_DUPLICADO:      'AP-CU25-04',
  SIN_POLITICA_SANCION:    'AP-CU25-05',
  REGISTRO_YA_CERRADO:     'AP-CU25-06',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `OBLIGACION_NO_VENCIDA` | Todavía corre el plazo de gracia de [[politica_mora]] |
| `SIN_AVISO_PROBADO` | No hay acuses de los recordatorios: **primero se avisa, después se imputa** |
| `PLAZO_DESCARGO_VENCIDO` | El descargo llegó fuera de plazo; se registra igual como antecedente, sin efecto suspensivo |
| `DESCARGO_DUPLICADO` | Ya presentó descargo para ese registro |
| `SIN_POLITICA_SANCION` | No hay política vigente y sin ella no hay plazos que aplicar |
| `REGISTRO_YA_CERRADO` | Está regularizado, desestimado o prescrito |

Anular (`R-GAR-32`):

| Código | Cuándo se devuelve |
| --- | --- |
| `AP-CU25-22` | El expediente ya terminó (409) |
| `AP-CU25-23` | Ya hubo cobertura o deuda por ese expediente |
| `AP-CU25-24` | Quien opera es la persona del expediente |
| `AP-CU25-25` | Confirma quien propuso |
| `AP-CU25-26` | La propuesta no existe o ya se decidió (409) |
| `AP-CU25-27` | Ya hay otra propuesta sin decidir (409) |
| `AP-CU25-28` | Confirmar sin segundo factor, o con uno que no es de ese acto, expediente e importe (422) |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `calcularPlazoHabil(desde, dias, calendario)` | Suma días hábiles salteando [[dia_no_habil]]; puro |
| Átomo | `armarEvidenciaAutomatica(obligacion, avisos, intentos)` | Estructura lo que ya sabemos; puro |
| Molécula | `RegistroIncumplimientoRepositorio` | Persistencia con bloqueo por obligación |
| Molécula | `HistorialEstadoRepositorio` | Escribe la transición junto con el cambio, nunca después |
| Organismo | `CU25DeclararIncumplimiento` · `CU25ResolverDescargo` | Transacción: estado, historial, evidencia, reputación y evento |
| Página | `POST /incumplimientos` · `POST /incumplimientos/:id/descargo` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `incumplimiento.presunto` | Notificación con plazo y trabajo de vencimiento del descargo | — |
| `incumplimiento.confirmado` | Cobertura del fondo, sanción, reputación y cobranza | `INCUMPLIMIENTO_RESOLVER` |
| `incumplimiento.regularizado` | Cancela sanción y compensa la reputación | — |
| `garantia.atraso_desestimado` | Al aceptarse el descargo o la apelación de un atraso: `aportes` anula el recargo impago o lo deja en la lista de Tesorería para devolverlo ([[CU-19 Reembolsar un pago y atender una disputa]]) | `INCUMPLIMIENTO_RESOLVER` |
| `garantia.atraso_desestimado` · `garantia.restriccion_levantada` | Al confirmarse la anulación de un expediente. Si a la persona se le había avisado la apertura, `notificaciones` le avisa la anulación | `INCUMPLIMIENTO_RESOLVER`, dos personas y segundo factor de quien confirma |
| — | Trabajo diario que cierra descargos vencidos y prescribe registros | — |

## Interfaz

- **App:** *Mis obligaciones → aviso de incumplimiento*: qué se le imputa, hasta
  cuándo puede responder, un formulario para explicarse y adjuntar, y el estado del
  expediente en cada momento.
- **Backoffice:** expediente por registro, con la línea de tiempo del historial de
  estados y toda la evidencia de ambas partes.

## Restricciones aplicables

`R-AUD-01` · `R-AUD-04` · `R-GAR-01` · `R-GAR-02` · `R-GAR-16` · `R-GAR-21` · `R-GAR-22` · `R-GAR-30` · `R-GAR-31` · `R-GAR-32` · `R-CON-01`

## Evidencia que deja

[[registro_incumplimiento]] · [[evidencia_incumplimiento]] ·
[[historial_estado_incumplimiento]] · [[descargo_participante]] ·
[[propuesta_de_anulacion]] · [[decision_de_anulacion]] ·
[[politica_sancion]] · [[evento_reputacion]] · `evento_dominio`

## Criterios de aceptación

```gherkin
Dada una obligación vencida con recordatorios acusados
Cuando se declara el incumplimiento
Entonces el registro queda PRESUNTO con fecha_limite_descargo guardada
Y existen evidencias automáticas con es_inmutable en true

Dada una cuota cuya gracia no terminó o que ya no tiene saldo
Cuando se la declara por atraso
Entonces se rechaza con AP-CU25-16 y no se abre ningún expediente

Dado un expediente que se anuló por error nuestro
Cuando la misma cuota se vuelve a declarar
Entonces se abre otro con número, plazo y aviso nuevos que lo reemplaza, y no cuenta como reincidencia

Dado un registro presunto sin ningún recordatorio acusado
Cuando se intenta declararlo
Entonces se rechaza con SIN_AVISO_PROBADO

Dado un participante que paga dentro del plazo de descargo
Cuando corre el cierre del plazo
Entonces el registro queda REGULARIZADO
Y no se habilita la cobertura del fondo

Dado un registro confirmado
Cuando se intenta modificar una evidencia ya cargada
Entonces la base lo rechaza por append-only

Dada una cuota en mora publicada por aportes
Cuando garantia la procesa
Entonces abre un expediente NOTIFICADO con origen AUTOMATICO_VENCIMIENTO, plazo de descargo y evidencia, marcado automatico y sin ninguna sancion

Dado el mismo hecho republicado con otro id de evento
Cuando garantia lo procesa
Entonces no abre otro expediente ni avisa de nuevo

Dado un expediente ya declarado a mano por esa obligacion
Cuando llega la cuota en mora
Entonces no se abre otro y queda el declarado a mano

Dada una cuota en mora de un participante que grupos conoce
Cuando garantia pregunta su titular a grupos y procesa la cuota
Entonces grupos responde el usuario y el expediente se abre contra ese usuario

Dado el mismo aviso de mora republicado y con grupos real
Cuando garantia lo procesa de nuevo
Entonces queda un solo expediente por la obligacion

Dado un participante que grupos no conoce
Cuando garantia pregunta su titular
Entonces grupos responde 404 sin cuerpo y garantia no sabe de quien es

Dada una pregunta de titular sin la identidad de servicio de garantia
Cuando llega a grupos
Entonces grupos responde 403 o 401 y no revela el usuario

Dado grupos caido
Cuando garantia procesa la cuota en mora
Entonces no abre ningun expediente y el aviso se reintenta, y al volver grupos abre uno solo

Dado un descargo rechazado y apelado por el imputado
Cuando otra persona resuelve la apelación
Entonces queda registrada quién la resolvió, la sanción queda firme si se rechaza y se emite apelacion_resuelta

Dado un expediente sin constancia de que el aviso a la persona se guardo
Cuando pasa un año
Entonces no queda firme, no se puede restringir a la persona y todavia puede responder

Dado un aviso guardado cuya constancia llega tres dias tarde
Cuando garantia la registra
Entonces los cinco dias habiles corren enteros desde el registro

Dado un aviso guardado que le mostro una fecha a la persona
Cuando esa fecha es distinta de la calculada
Entonces vale la mas tardia y nunca se le quitan dias

Dado un plazo de descargo vencido desde que el aviso se guardo
Cuando la persona presenta el descargo
Entonces se rechaza con AP-CU25-02

Dado un descargo rechazado
Cuando todavia no consta que el aviso del rechazo se guardo
Entonces el plazo para apelar no corre y empieza recien con su constancia

Dada una constancia ya registrada
Cuando llega el mismo mensaje otra vez u otro mas tarde
Entonces la fecha limite no se mueve

Dados dos avisos distintos del mismo expediente
Cuando garantia los procesa a la vez
Entonces queda una sola constancia

Dado un aviso guardado para otra persona o de un expediente que no existe
Cuando garantia lo procesa
Entonces no anota ninguna constancia

Dado un expediente sin descargo rechazado
Cuando llega el aviso de descargo resuelto
Entonces no se abre ningun plazo de apelacion

Dada una persona con un expediente abierto
Cuando consulta los suyos
Entonces ve el motivo, el monto, la fecha limite, la evidencia y la cuota para pagarla

Dado un descargo rechazado y apelado
Cuando la persona vuelve a leer su expediente
Entonces ve lo que escribio y lo que le contestaron

Dados varios expedientes de una persona, alguno sin constancia del aviso
Cuando los lista por paginas
Entonces vienen del mas nuevo al mas viejo y el que no tiene constancia va sin fecha limite

Dado un expediente ajeno
Cuando otra persona, o un operador que ve todos, lo pide por la via de los propios
Entonces recibe 404 como si no existiera

Dado un aviso con fecha anterior a la apertura, anterior al rechazo del descargo o futura
Cuando llega su constancia
Entonces se rechaza, no abre ningun plazo y la constancia verdadera sigue pudiendo entrar

Dado un aviso que muestra una fecha limite absurda
Cuando llega su constancia
Entonces se rechaza y el plazo no corre

Dado un descargo presentado en plazo y todavia sin confirmar
Cuando a la vez se intenta restringir a la persona
Entonces la restriccion espera, ve el descargo y no se aplica

Dada una persona restringida antes de que constara su aviso
Cuando se acepta su descargo
Entonces la restriccion se levanta en la misma operacion, con motivo y evento

Dada una persona restringida con el descargo rechazado
Cuando otra persona acepta su apelacion
Entonces la restriccion se levanta en la misma operacion, con motivo y evento

Dado un expediente ya cerrado
Cuando la persona presenta un descargo o se le rechaza uno anterior
Entonces el expediente sigue cerrado y no vuelve a cobranza

Dado un expediente abierto sin constancia de su aviso
Cuando corre dos veces la tarea que vuelve a avisar
Entonces el hecho se publica una sola vez mas y el plazo corre entero desde la constancia nueva

Dado un descargo rechazado sin constancia de su aviso
Cuando corre la tarea que vuelve a avisar
Entonces se publica de nuevo el rechazo y no la apertura

Dado un expediente sin constancia que con la cuenta anterior ya habria vencido
Cuando corre la tarea que vuelve a avisar
Entonces no se avisa ni se restringe y aparece en la lista para que lo revise una persona

Dado un expediente vencido sin constancia de su aviso
Cuando una persona de Riesgos pide avisar de nuevo dos veces el mismo dia
Entonces se publica una sola vez, queda quien lo pidio y el plazo corre entero desde la constancia nueva

Dado un expediente sin constancia de su aviso
Cuando la persona abre su detalle en la app, dos veces a la vez y otra vez mas tarde
Entonces queda una sola constancia y el plazo corre entero desde la primera

Dado un descargo rechazado sin constancia de su aviso
Cuando la persona abre su expediente en la app
Entonces el plazo para apelar corre entero desde ahi

Dado un expediente abierto sin constancia de su aviso
Cuando termina el primer dia habil
Entonces ya aparece en la lista para que lo revise una persona, y el que tiene constancia no

Dada una persona que abrio su caso en la app y recibio el aviso tres dias despues, con una fecha posterior
Cuando presenta su descargo dentro de la fecha que le dijo el aviso
Entonces el descargo entra, antes no se la puede restringir y un aviso repetido no estira el plazo

Dada una persona con el plazo corriendo
Cuando su cuenta se bloquea por seguridad y pasa la fecha limite
Entonces el expediente no queda firme ni se la puede restringir, tampoco escribiendo directo en la base

Dado un plazo que ya habia vencido
Cuando despues se bloquea la cuenta
Entonces el expediente sigue firme y no se vuelve a avisar

Dada una cuenta bloqueada con el plazo frenado
Cuando la persona recupera el acceso
Entonces se le avisa de nuevo una sola vez y el plazo corre entero desde ese aviso

Dado un descargo rechazado con el plazo de apelacion corriendo
Cuando la cuenta se bloquea y se recupera
Entonces se avisa de nuevo el rechazo y el plazo para apelar empieza entero

Dados los cambios de acceso de una cuenta
Cuando llegan repetidos o desordenados
Entonces cada uno se anota una vez y vale el mas nuevo por su fecha

Dada una restriccion que se escribe a la vez que llega el bloqueo de la cuenta
Cuando el plazo corria durante el bloqueo
Entonces la restriccion se levanta con su motivo

Dada una cuenta bloqueada con el plazo frenado
Cuando Cumplimiento mira los expedientes sin aviso
Entonces lo ve con desde cuando y cuantas veces, no se avisa solo y pedirlo a mano explica que hay que esperar

Dada una cuota que vencio con la cuenta suspendida
Cuando pasa la fecha limite o se rechaza su apelacion
Entonces queda retenida y a la vista de Cumplimiento, y corre entera cuando la cuenta vuelve

Dada una cuenta que se suspende el ultimo minuto del ultimo dia para pagar
Cuando se mira por que esta frenado su plazo
Entonces cuenta como que vencio suspendida, y un minuto despues ya no

Dada una cuota que vencio antes de que se suspendiera la cuenta
Cuando la suspenden dos veces, la segunda el ultimo dia
Entonces no queda firme mientras tanto y cada vez sigue con los dias que le quedaban

Dado un plazo pausado por una suspension
Cuando la cuenta vuelve, se suspende otra vez antes del aviso o se bloquea por seguridad
Entonces no pierde los dias que le quedaban, y tras el bloqueo empieza entero

Dada una persona restringida cuando vencio el plazo que vio en la app
Cuando despues se guarda el aviso con una fecha posterior
Entonces puede responder y la restriccion se levanta en la misma operacion

Dada una persona restringida antes de la regla y sin aviso
Cuando abre su caso en la app
Entonces empieza su plazo y la restriccion se levanta

Dada una persona con el plazo frenado por una suspension
Cuando abre su caso en la app varias veces
Entonces no se anota ninguna constancia hasta que recupera la cuenta

Dado un plazo que ya se habia recordado
Cuando la cuenta se bloquea, vuelve y el plazo empieza de nuevo
Entonces se recuerda otra vez con la fecha nueva, y durante el freno no se avisa nada

Dada una cuenta que vuelve con un plazo pendiente
Cuando se publica el aviso nuevo
Entonces lleva los campos del pacto con notificaciones y los dos que solo van en ese caso

Dado un expediente vivo con su persona restringida
Cuando una persona propone anularlo y otra lo confirma
Entonces queda anulado por error, se levanta la restriccion y sale el aviso de atraso desestimado

Dado un expediente con una anulacion propuesta
Cuando la confirma quien la propuso, o la persona del expediente intenta proponer o decidir
Entonces se rechaza y el expediente no cambia, tampoco escribiendo directo en la base

Dado un expediente terminado o por el que ya se movio dinero
Cuando se pide anularlo
Entonces se rechaza y no queda ninguna propuesta

Dadas dos confirmaciones de la misma anulacion a la vez
Cuando corren en paralelo
Entonces queda una sola anulacion con un solo aviso

Dado un expediente que no existe
Cuando se propone anularlo
Entonces responde como inexistente

Dada una apelacion abierta
Cuando dos personas anulan el expediente
Entonces la sancion queda revocada y la apelacion no se puede resolver

Dado un descargo presentado sobre un expediente con anulacion propuesta
Cuando otra persona confirma la anulacion
Entonces sale de las colas y el descargo ya no se puede resolver

Dada una anulacion propuesta
Cuando se confirma sin firma o con la firma de otra cosa
Entonces AP-CU25-28 y no cambia nada

Dada una firma ya usada
Cuando se repite
Entonces no anula dos veces ni sirve para otro expediente

Dada una anulacion por proponer
Cuando se propone y se rechaza
Entonces no se pide segundo factor

Dado un expediente anulado a mano entre dos personas
Cuando lo retoma una persona
Entonces abre otro que apunta al anterior, con su propio plazo, y el sistema solo no lo reabre
```

## Ver también

[[CU-23 Cubrir un incumplimiento con el fondo]] · [[CU-26 Ejecutar el aval y subrogar la deuda]] · [[CU-27 Restringir al deudor e incluirlo en la lista interna]] · [[CU-59 Mantener el calendario de días no hábiles]] · [[CU-66 Reemplazar a un participante moroso]] · [[CU-97 Anticipar el riesgo con alertas tempranas]]
