---
tags:
  - arquitectura
  - adr
titulo: "ADR-046 — Alcance del helper de idempotencia"
estado: aceptada
fecha: 2026-09-22
---

# ADR-046 — Alcance de la idempotencia

> Carril PR3-plataforma (Leo), H1. Extiende [[ADR-024 Autenticación y sesión distribuida]]
> (de ahí sale `ContextoSesion.usuarioId()`) y precede al ADR de H2 (Relevo/outbox, todavía
> sin escribir a la fecha de este documento), que es el otro lado del mismo problema:
> publicar sin publicar dos veces.

## Contexto

`Idempotencia.java` existía con dos defectos que solo se notaban con dos usuarios o dos
operaciones compartiendo clave, algo que una prueba con un solo usuario nunca ejercita:

1. **`exigirNueva` buscaba la reserva por `(clave_idempotencia, operacion)`**, sin
   `usuario_id`. Con la misma clave, un segundo usuario recibía la respuesta del
   primero — `409`/replay cruzado entre cuentas.
2. **`guardarRespuesta` actualizaba por `clave_idempotencia` sola.** Si la misma clave
   servía a dos operaciones del mismo hecho (`grupos/CU59`..`CU68` la reutilizan así,
   comentado en espera de este ADR), guardar la respuesta de una tocaba también la
   fila de la otra.
3. **No se comparaba el hash de la solicitud.** Cualquier reserva previa —sin importar
   el cuerpo— se trataba como replay. Un cliente que reintentaba con la clave de otra
   operación por error recibía la respuesta ajena en vez de un `409`.
4. **No había vencimiento ni distinción entre "en curso" y "final".** Una reserva sin
   respuesta bloqueaba para siempre (nunca expiraba en la práctica, porque nada volvía
   a mirar `expira_en`), y una respuesta `5xx` guardada se repetía igual que un éxito,
   impidiendo un reintento real tras una falla transitoria.

Kill-test que expone (1) y (2), corrido antes del cambio: dos usuarios con la misma
`Idempotency-Key` sobre `/aportes` — el segundo recibía el `201` del primero.

## Decisión

**La identidad de una reserva es `(usuario_id, operacion, clave_idempotencia)` — las
tres columnas, siempre juntas, nunca un subconjunto.** Es el índice único de
`sql/30_indices/10_billetera_custodia.sql`, y el código ahora lo refleja exactamente:
`exigirNueva` filtra por las tres, `guardarRespuesta` también.

**`exigirNueva` compara el hash de la solicitud y devuelve una de cuatro cosas:**

| Situación | Resultado |
| --- | --- |
| No hay reserva previa para esa identidad | Se reserva (`INSERT … ON CONFLICT DO NOTHING`, la carrera la resuelve el índice único) |
| Hay reserva, mismo hash, **ya finalizada** | `OperacionRepetida` → `200` con la respuesta original íntegra |
| Hay reserva, mismo hash, **sin finalizar** (o la carrera del `INSERT` la ganó otro) | `IdempotenciaEnProceso` → `409` |
| Hay reserva, **otro hash** | `IdempotenciaConflicto` (`AP-CU00-01`) → `409` |
| Hay reserva pero **venció** (`expira_en < ahora`, reloj inyectado) o **guardaba una respuesta transitoria** (`codigo_http ≥ 500`) | Se reutiliza la fila para una reserva nueva, como si no existiera |

Una respuesta `≥ 500` no cuenta como "final" para replay: es la diferencia entre un
`422` (la regla dijo que no, y repetir el reintento sin cambiar nada seguiría diciendo
que no — se replay) y un `503` (el problema fue nuestro, y el cliente tiene que poder
volver a intentar sin quedar atrapado en el eco de una falla pasada).

`OperacionRepetida` sigue siendo `200`, no `409`: el cliente hizo lo correcto al
reintentar con el mismo cuerpo. `IdempotenciaConflicto` es la única idempotencia que da
`409` por un cuerpo distinto — separada de `IdempotenciaEnProceso` porque son
situaciones distintas para quien opera: una es "estás usando mal la clave", la otra es
"la operación sigue corriendo, esperá".

`CU00` en `AP-CU00-01`/`AP-CU00-02`: no hay un caso de uso dueño de la idempotencia —es
infraestructura transversal—, así que se usa `00` en vez de inventarle un caso de uso
que no existe, siguiendo el mismo patrón que `AP-SES-01`/`AP-SEG-01`/`AP-VAL-0n` ya
usan para lo que tampoco es de un CU.

## Qué operaciones adoptan el helper

**Solo las de efecto financiero o irreversible.** No toda operación necesita esta
tabla: una consulta no tiene nada que idempotizar, y una operación reversible con su
propia clave de negocio (p. ej. un estado que solo avanza) ya es naturalmente segura de
reintentar sin esta capa.

Los siete comentarios de esqueleto que ya citaban `idempotencia.exigirNueva(...)`
(`grupos/CU59` calendario, `CU60` sorteo de turnos, `CU62` permuta, `CU63` resolver
acuerdo, `CU65` retiro de participante, `CU68` aceptar ingreso; `identidad/CU09`
restablecer operador) **adoptan el helper**: los seis de `grupos` mueven turnos y
acuerdos de un grupo real (irreversible una vez que otro participante actuó sobre el
resultado), y `CU09` emite una credencial nueva (irreversible: la vieja queda inválida).
Los resuelve Marcelo en su barrido de código muerto, con esta decisión como base — este
carril no toca `servicios/**`.

## Motivo

**Porque una reserva sin identidad completa no es una reserva de nadie en particular.**
El índice único del que este ADR parte —`(usuario_id, clave_idempotencia, operacion)`—
ya existía en `sql/`; el código simplemente no lo reflejaba, y el hueco entre "lo que
la base exige" y "lo que el código pregunta" es exactamente donde vivía el defecto (1)
y (2) del contexto.

**Porque replayar una falla transitoria es peor que no tener idempotencia.** Un `503`
guardado y repetido para siempre convierte un problema de un instante en uno
permanente para ese cliente — la clave que debía proteger contra la red termina
protegiendo el error contra la corrección.

## Qué NO se decidió acá

- **Qué esquemas además de `nucleo_financiero` tienen `respuesta_idempotente`.** Es
  H1.S2.M3, vía `scripts/generar_ddl.py` y micro-PR al troncal. **Bloqueado por un
  hallazgo real** (no solo pendiente): `sql/40_reglas/restricciones.sql` aplica los
  `CHECK` de esta tabla con `ALTER TABLE respuesta_idempotente` sin calificar esquema,
  bajo un `search_path` compartido por los 14 esquemas — con la tabla en más de uno,
  el `CHECK` solo alcanzaría al primero del `search_path`. Ver
  `docs/auditoria-produccion/carriles/PR3-plataforma.md` §Hallazgo H1.S2.M3.

## Alternativas descartadas

| Alternativa | Por qué no |
| --- | --- |
| Guardar el hash pero no compararlo, solo para auditoría | Es exactamente el defecto (3): el cliente que se equivoca de clave recibe la respuesta de otro, y nadie lo nota hasta que alguien lee la bitácora. |
| Un único código de error para conflicto y "en proceso" | Son acciones distintas para el cliente: uno es un defecto propio (no reintentar con ese cuerpo), el otro es "esperá y reintentá". Fusionarlos le quita al cliente la información que necesita para decidir. |
| Repetir también las respuestas `5xx` | Convierte una falla transitoria del servidor en una falla permanente para el cliente: reintentar jamás progresa hasta que la fila expira. |
| DELETE + INSERT para reutilizar una reserva vencida/transitoria, en vez de UPDATE in situ | Mismo resultado, pero dos sentencias contra el índice único en vez de una, sin ninguna ventaja: se prefiere el UPDATE porque es una sola operación atómica. |

## Consecuencias

**A favor**

- Dos usuarios (o dos operaciones) nunca vuelven a compartir la respuesta del otro por
  reusar una `Idempotency-Key` — el defecto (1)/(2) del contexto es estructuralmente
  imposible ahora, no solo "corregido en el caso que se probó".
- Una falla transitoria del backend ya no le cierra la puerta al cliente: un `503`
  guardado no bloquea el reintento.
- `aportaya.idempotencia.vigencia` es config (H1.S2.M1): un plazo que hoy es correcto
  puede cambiar sin desplegar código nuevo.

**En contra, y hay que asumirlo**

- **Cuatro excepciones en vez de una.** `OperacionRepetida`, `IdempotenciaEnProceso`,
  `IdempotenciaConflicto` y el `ErrorDeNegocio` genérico son cuatro caminos donde antes
  había uno solo (siempre `OperacionRepetida`). Quien integra el helper tiene que saber
  cuál corresponde a cada caso — documentado en la tabla de "Decisión", no es intuible
  del nombre del método.
- **`respuesta_idempotente` en más de un esquema expone el hallazgo de
  `restricciones.sql`** (ver "Qué NO se decidió acá"): hasta que se corrija el
  generador, cada esquema nuevo que adopte el helper es, en los hechos, un esquema sin
  los `CHECK` de integridad de la tabla — un riesgo real, no solo teórico, que este ADR
  no resuelve por sí mismo.
- **`CU00` no es un caso de uso real.** Es una convención (ya usada por `AP-SES-01` /
  `AP-SEG-01` / `AP-VAL-0n`) para infraestructura transversal; alguien que busque "CU 0"
  en `docs/CasosDeUso/` no lo va a encontrar, y eso hay que saberlo de antemano.

## Enmienda 2026-12-25 · operaciones retomables

**Problema.** Si el proceso muere entre reservar la clave y guardar la respuesta, el reintento recibe `409 AP-CU00-02` hasta que
venza la reserva: 24 horas. T2 lo reprodujo con una compra cuyo saldo ya estaba apartado.

**Decisión.** Se declara por operación, nunca para todas (`aportaya.idempotencia.operaciones-retomables`, sin comodines; una ruta que
no existe impide arrancar). Mientras no haya respuesta, su reserva dura `aportaya.idempotencia.en-proceso`, medido con el reloj de la
base. Hoy la usa solo `POST /publicidad/compras`, con un minuto: veinte veces el tiempo máximo de una llamada a otro servicio (3 s).

- Cada reserva tiene un **testigo**, el `id` de la fila, que cambia al retomarla. Guardar y soltar lo llevan en la condición: quien
  perdió la reserva no escribe nada.
- Retomar es un solo `UPDATE` condicionado a lo leído. De varios reintentos a la vez, gana uno.
- Quien la perdió contesta lo que quedó guardado o, si todavía no hay nada, `409 AP-CU00-02`. Nunca lo suyo: podría diferir.
- Otro cuerpo con la misma clave sigue siendo `409 AP-CU00-01` aunque la reserva haya vencido.

**Requisito para declararla.** El filtro protege la respuesta, no el efecto: el pedido anterior puede seguir vivo. La operación tiene
que aguantar dos ejecuciones **simultáneas** con un solo efecto, y tener la prueba que lo demuestre
(`CompraPorHttpRealRepositorioTest`). Las no declaradas siguen en 24 horas.

## Enmienda 2026-12-25 · un pedido con clave tiene plazo

**Problema.** Nada detenía un pedido demorado: con la base trabada, un retiro se confirmaba minutos después de que quien lo pidió ya
había dejado de esperar. «No figura» no quería decir que no se hizo.

**Decisión.** `aportaya.plazo-del-pedido` (20 segundos en `nucleo-financiero` y `aportes`; sin declarar, no hay plazo). Vencido, no se
confirma ninguna transacción más: lo mira la aplicación justo antes del `COMMIT` y la base corta cada espera.

- Contesta `503 AP-CU00-04`: «todavía no sabemos cómo terminó». No dice que no se hizo, porque pudo confirmarse una parte.
- Se repite con la **misma** clave: un `503` no queda como respuesta final. Código propio y no `AP-CU00-02`, que es otro intento en curso.
- No es `AP-CU00-03` (otro servicio no contestó; `RespuestaAjena`, condición 183): ese no promete que se pueda repetir con la misma
  clave. Ninguno de los tres dice que no se hizo, y la app no los cuenta como rechazo definitivo.
- Si la base rechaza la operación recién al confirmar (una regla diferida, un choque entre transacciones), sí se sabe que no se hizo:
  sale su propio error. En duda queda solo lo que nadie contestó.
- El plazo rodea la operación, no el guardado de su respuesta. Alcanza a los pedidos con `Idempotency-Key`; no a trabajos ni avisos.

## Enmienda 2026-12-25 · una clave se puede cerrar (condición 194)

**Problema.** Quien no recibe respuesta solo puede repetir. Buscar y no encontrar no alcanza para decir «no se hizo»: el pedido
demorado puede llegar después.

**Decisión.** Preguntar con la misma clave la cierra. Se toma el mismo candado que toma la operación: si existe, se dice cómo está; si no,
se anota la clave (`clave_cerrada`, R-BIL-60) y desde ahí no se usa. Las marcas no se purgan.

| Código | Qué quiere decir | ¿Se suelta la clave? |
| --- | --- | --- |
| `409 AP-CU00-02` | El mismo pedido se está procesando ahora | No: se espera y se repite |
| `503 AP-CU00-03` | Otro servicio no contestó | No |
| `503 AP-CU00-04` | Se venció el plazo y no se sabe cómo terminó | No: se repite con la misma |
| `503 AP-CU00-05` | Hay demasiados archivos a la vez (`CupoDeMemoria`); no se empezó | No: se repite con la misma |
| `409 AP-CU00-06` | La clave se cerró: no se hizo y ya no se va a hacer | **Sí.** Es el único definitivo |

No pasa por el filtro de idempotencia persistida, que en `nucleo-financiero` y `aportes` está apagado: si se prendiera, esta operación usa la
clave de otra a propósito y habría que dejarla afuera.

## Cómo se verifica

- [x] `GestorConPlazoRepositorioTest`, `FiltroDePlazoTest`, `CU11TopeDeDuracionTest` y `CU12TopeDeDuracionTest` — la enmienda del plazo.
- [x] `IdempotenciaRetomableRepositorioTest` y `OperacionesRetomablesExistenTest` — la enmienda de operaciones retomables.

- [x] `IdempotenciaRepositorioTest` — 10 casos (Testcontainers PostgreSQL, esquema
      `nucleo_financiero`): nueva, replay, conflicto, otro usuario, otra operación, 50
      hilos, expirada, rollback, fallo tras reservar, reintento tras error transitorio.
- [x] `ManejadorGlobalDeErroresWebTest` — `IdempotenciaConflicto` → `409 AP-CU00-01`,
      `IdempotenciaEnProceso` → `409 AP-CU00-02`.
- [x] `aportaya.idempotencia.vigencia` (default `PT24H`) reemplaza el literal fijo
      (H1.S2.M1).
- [x] `./gradlew testBarrido` con la regla `clave-idempotencia-suelta` (H1.S3.M2):
      `.where(clave_idempotencia)` sin `.and(...)` en la misma sentencia, opt-in por
      módulo (conectada en `comun-web`, donde vive `Idempotencia`).

## Ver también

[[ADR-024 Autenticación y sesión distribuida]] · `docs/auditoria-produccion/carriles/PR3-plataforma.md`
