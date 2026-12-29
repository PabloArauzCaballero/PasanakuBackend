---
tags:
  - caso-uso
  - modulo/02-grupos-cupos-turnos-y-gobernanza
  - modulo/11-tarifas-comisiones-impuestos-y-facturacion
codigo: CU-20
criticidad: alta
actores: [Participante creador, Participantes]
normas: [ASFI transparencia y consumidor financiero]
---

# CU-20 — Crear grupo y congelar tarifario

> **Objetivo.** Que el grupo nazca con su cuenta propia y con **el precio pactado
> congelado**: un aumento posterior de comisiones no puede reescribir el costo de
> un juego ya aceptado.

## Actores y disparador

- **Actor principal:** el participante que crea el grupo, con KYC aprobado (mínimo `BASICO`). Queda como
  administrador del grupo, **sin custodia** (regla 91.5, RN-18). D25 (2026-12-09) retiró al organizador profesional.
- **Disparador:** creación de un grupo de pasanaku.

## Precondiciones

1. Quien crea es un participante con KYC aprobado (mínimo `BASICO`); sin ese nivel rechaza con `AP-CU20-05`. Si `identidad` no responde, no se crea nada: 503 `AP-CU20-10`, reintentable.
   Ya no se exige organizador habilitado: la postulación, la habilitación y el contrato de organizador se retiraron
   (D25). El creador queda como administrador (`participante.es_organizador`) y `grupo.organizador_id` queda nulo.
2. Existe [[tarifario]] `VIGENTE` publicado.
3. La licencia habilita el servicio ([[CU-46 Verificar el alcance de la licencia]]).

## Flujo principal

1. Se crea [[grupo]] y su [[configuracion_grupo]] (monto de aporte, periodicidad,
   número de cupos, política de mora). El grupo puede fijar ahí el tope de su recargo por mora: en su moneda, mayor que
   cero y hasta 100. Queda en el reglamento que se firma y no cambia con el grupo en marcha (`R-GRP-24`). Si no lo fija,
   rige el de la política general, leído en la moneda del grupo.
2. Se resuelve el tarifario aplicable con [[asignacion_tarifario]] (usuario >
   grupo > segmento > global).
3. **En la misma transacción**:
   - se crea [[tarifa_congelada_grupo]] con `snapshot_conceptos` (JSON con los
     conceptos completos) y `hash_snapshot`;
   - se crea la [[cuenta_billetera]] de `tipo='GRUPO'`, cuyo titular es el grupo y
     **nunca quien lo administra** (`R-GRP-04`);
   - se crea la [[cuenta_contable]] espejo del grupo.
4. Se redacta el [[reglamento_grupo]] y cada participante lo firma
   ([[aceptacion_reglamento]]), viendo el costo que le corresponde.
5. Se crean [[participante]] y [[cupo]]; se generan [[periodo]] y [[turno]].
6. Se emite `evento_dominio` `GRUPO_CREADO`.
7. **Coreografía de apertura.** `tarifas` consume `grupos.grupo_creado`, congela el precio (paso 3, primera
   viñeta) y responde `tarifas.tarifa_congelada`; `grupos` consume la respuesta y pasa el grupo de `BORRADOR` a
   `ABIERTO_A_INSCRIPCION`, dejando [[historial_estado_grupo]]. Hasta ese momento no se puede aceptar a nadie: un grupo
   sin precio congelado no puede recibir a nadie.

> **Decisión A1 ([[ADR-052 Decisiones adoptadas por delegación del dueño|ADR-052]] DD-5; pendiente de ratificación de Producto).** El diseño original dice que el
> grupo abre «cuando los dos respondieron» (precio congelado y cuenta del grupo abierta). `nucleo-financiero` abre la
> cuenta del grupo al consumir `grupos.grupo_creado` (ADR-052 DD-8, carril Q), pero la única razón que el diseño da para el
> borrador es el precio: el grupo abre solo, con el precio congelado, y la cuenta del grupo **no** es condición de apertura.
> Un grupo puede recibir invitados un instante antes de que su cuenta exista; cobrarles sigue exigiéndola.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | No hay tarifario vigente | No se puede crear el grupo: el precio no puede quedar indefinido |
| 3a | Ya existe tarifa congelada para el grupo | Rechazo por unicidad (`R-TAR-07`) |
| 7a | La respuesta de `tarifas` llega repetida, o el grupo ya salió de `BORRADOR` | No cambia nada: el estado no retrocede y no se escribe otro historial |
| 7b | `tarifas` consume un `grupo_creado` cuyo tarifario no existe | No se congela un precio inventado: el evento se rechaza sin marcarse consumido y se reintenta |
| 1a | El tope del recargo está en otra moneda, es cero o pasa de 100 | No se crea nada (`AP-CU20-11`) |
| 4a | Un participante no acepta el reglamento | No se le asigna cupo |
| — | Se publica un tarifario nuevo mientras el grupo corre | El grupo sigue con su snapshot hasta `vigente_hasta_ciclo_nro`; el nuevo aplica a grupos nuevos |

## Postcondiciones

- El grupo tiene cuenta propia y precio congelado con hash verificable.
- Cada participante aceptó el reglamento y conoce el costo.

## Contrato · `openapi/grupos.yaml`

```ts
export const EntradaCU20 = z.object({
  claveIdempotencia: z.string().uuid(),
  nombre: z.string().min(3).max(80),
  montoAporte: MontoSchema,
  periodicidad: z.enum(['SEMANAL','QUINCENAL','MENSUAL','BIMENSUAL']),
  cupos: z.number().int().min(2).max(40),
  diaCobro: z.number().int().min(1).max(28),
  modalidadTurnos: z.enum(['SORTEO_ALEATORIO','ORDEN_DE_INGRESO','ACUERDO_MANUAL']),
}).strict()

export const SalidaCU20 = z.object({
  grupoId: z.string().uuid(),
  codigoPublico: z.string(),
  cuentaBilleteraGrupoId: z.string().uuid(),
  tarifaCongelada: z.object({ tarifarioVersion: z.number().int(), hash: z.string().length(64) }),
}).strict()

export const ErroresCU20 = {
  SIN_TARIFARIO_VIGENTE: 'AP-CU20-01',
  CLAVE_DE_OTRA_CREACION: 'AP-CU20-02',
  TARIFA_YA_CONGELADA: 'AP-CU20-03',
  SERVICIO_NO_AUTORIZADO: 'AP-CU20-04',
  KYC_INSUFICIENTE_DEL_CREADOR: 'AP-CU20-05',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SIN_TARIFARIO_VIGENTE` | No hay tarifario publicado que congelar (R-CON-07) |
| `CLAVE_DE_OTRA_CREACION` | La clave de idempotencia ya creó otro grupo, o el mismo con otra etapa pedida |
| `TARIFA_YA_CONGELADA` | El grupo ya tiene su snapshot (R-TAR-07) |
| `SERVICIO_NO_AUTORIZADO` | La licencia no habilita grupos (R-LIC-01) |
| `KYC_INSUFICIENTE_DEL_CREADOR` | Quien crea no tiene el nivel de verificación mínimo que el grupo le va a exigir a los demás (BASICO) |
| `TOPE_DEL_RECARGO_INVALIDO` (`AP-CU20-11`) | El tope del recargo por mora no está en la moneda del grupo, es cero o pasa de 100 (R-GRP-24) |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `congelarConceptos` | Serializa el tarifario y calcula su hash; puro |
| Átomo | `proyectarCalendario` | Genera períodos y fechas desde la periodicidad |
| Molécula | `GrupoRepositorio` | Alta del grupo y su configuración |
| Molécula | `TarifaCongeladaRepositorio` | Snapshot con hash |
| Molécula | `CuentaBilleteraRepositorio` | Cuenta cuyo titular es el grupo |
| Organismo | `CU20CrearGrupo` | Transacción: grupo, configuración, cuenta, snapshot y calendario |
| Página | `POST /grupos` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `grupo.creado` | Invitaciones y apertura del primer período | `GRUPO_CREAR` |
| `tarifa.congelada` | Publicación del costo en la ficha del grupo | — |

## Interfaz

- **App:** Asistente de creación que muestra el costo total del ciclo antes de confirmar.
- **Backoffice:** Sin alta de grupos: lo crea el participante desde la app. (`AP-CU20-06`, el límite de grupos simultáneos, se retiró con la habilitación: no hay fuente para un tope nuevo; pendiente de decisión de Pablo.)

## Restricciones aplicables

`R-TAR-07` · `R-GRP-04` · `R-GRP-24` · `R-BIL-04` · `R-BIL-05` · `R-CON-07` · `R-LIC-01`

## Evidencia que deja

[[grupo]] · [[tarifa_congelada_grupo]] · [[cuenta_billetera]] ·
[[aceptacion_reglamento]] · [[acuerdo]] (si el precio se somete a votación)

## Criterios de aceptación

```gherkin
Dado quien crea un grupo y fija el tope de su recargo por mora
Cuando pide hasta 100,00, en bolivianos o en dolares
Entonces el grupo lo guarda en su moneda y el reglamento que se firma lo dice

Dado quien crea un grupo sin fijar el tope de su recargo
Cuando el grupo se guarda
Entonces no queda ningun tope propio y el reglamento es el de siempre

Dado un organizador que crea un grupo
Cuando el grupo se guarda
Entonces su orden de cobro queda por calificacion (modalidad POR_REPUTACION) y no por sorteo

Dado un tarifario vigente versión 3
Cuando se crea un grupo
Entonces existe tarifa_congelada_grupo con tarifario_id de la versión 3 y hash_snapshot

Dado un grupo con tarifa congelada de la versión 3
Cuando se publica la versión 4 con comisión mayor
Entonces las entregas de ese grupo siguen calculándose con la versión 3

Dada la cuenta de un grupo
Cuando se consulta su titular
Entonces grupo_id no es nulo y usuario_id es nulo

Dado un grupo recién creado en BORRADOR
Cuando tarifas congela su precio y responde tarifa.congelada
Entonces el grupo pasa a ABIERTO_A_INSCRIPCION y queda el historial de su estado

Dado un grupo que ya salió de BORRADOR
Cuando la respuesta de tarifas llega otra vez o fuera de orden
Entonces el estado no cambia y no se escribe otro historial

Dado un participante sin ninguna fila de organizador
Cuando crea un grupo con un tarifario vigente y KYC aprobado
Entonces el grupo se crea sin organizador habilitado y el creador queda como su administrador

Dado un tarifario vigente y un organizador que pide una etapa minima cuyo desde es 550,00
Cuando crea el grupo y alguien que todavia no es integrante lee sus condiciones de ingreso
Entonces reputacion_minima guarda 550,00 y esa persona la lee junto con los cupos, el aporte, la moneda y el estado BORRADOR

Dado un organizador que crea un grupo sin etapa minima resuelta (la forma de antes)
Cuando se crea el grupo
Entonces reputacion_minima queda en 0 y el grupo no pide ninguna etapa

Dado un grupo que no existe
Cuando se piden sus condiciones de ingreso
Entonces no hay condiciones y el caso de uso responde que no existe

Dado un grupo creado con una clave pidiendo la etapa MEDIA
Cuando se repite la misma clave pidiendo la etapa ALTA
Entonces no es un reintento y recibe AP-CU20-02

Dado un grupo creado con una clave cuando la minima derivada de la etapa del organizador era 500
Cuando el organizador cambio de etapa y repite la misma clave con la minima en 0 o en 550
Entonces yaCreado lo reconoce antes de preguntar la etapa, vuelve el MISMO grupo y reputacion_minima sigue en 500
Y la misma clave pidiendo otra etapa recibe AP-CU20-02
```

## Ver también

[[CU-22 Liquidar y entregar el fondo]] · [[CU-34 Publicar un tarifario nuevo con preaviso]] · [[CU-36 Segmentar comercialmente y aplicar precio diferenciado]] · [[CU-60 Sortear los turnos]] · [[CU-90 Postular a organizador y habilitarse]] (retirado por D25, pendiente de borrar) · [[CU-68 Postular a un grupo y ser emparejado]] · [[CU-132 Registrar, aprobar y congelar parámetros financieros]]
