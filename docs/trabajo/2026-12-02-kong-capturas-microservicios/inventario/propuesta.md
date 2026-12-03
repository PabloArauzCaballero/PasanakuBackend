# Propuesta de división de microservicios — H4.S1.M2 (lote C)

- Fecha: 2026-12-03 · Base: [`matriz.md`](./matriz.md) (H4.S1.M1) · Evidencia: [`evidencia/H4.S1.M2.txt`](../evidencia/H4.S1.M2.txt)
- **Nada de esto se crea sin la aprobación de Pablo (H4.S1.M3, `DECISION_REQUIRED`).** Es una propuesta, no un plan de ejecución.
- Criterio rector: regla 98.7. Un servicio nuevo se justifica con al menos uno de: **(a)** ciclo de vida de datos propio y
  dueño claro, **(b)** escala o cadencia de despliegue distinta, **(c)** perfil de riesgo distinto, **(d)** frontera de equipo
  existente. "Para que no crezca el otro" es un módulo. Dos servicios que siempre cambian juntos son uno.
- AMB-1 del PLAN ("pocos microservicios") se tomó como "proponer por contexto acotado y no por cantidad". **Resultado: se
  propone UN servicio nuevo, cero fusiones, y cinco correcciones de frontera que no crean servicios.**

## 0. Resumen

| # | Candidato | Veredicto | Criterio 98.7 |
|---|---|---|---|
| C1 | KYC / debida diligencia frente a identidad | **Proponer servicio `kyc`** (unifica lo que hoy está partido entre `identidad` y `cumplimiento`) | (a) + (b) + (c) |
| C2 | Listas, AML/LFT y ROS | **Mudar** las tablas AML de `auditoria` a `cumplimiento`; sin servicio nuevo | — (corrige frontera) |
| C3 | Sorteo u orden de cobro | **No conviene** servicio; fijar dueño del mercado de turnos | ninguno se cumple |
| C4 | Cobros, pagos QR y conciliación | **No conviene** | ninguno se cumple hoy |
| C5 | Reputación y debido proceso | **No conviene** servicio; átomo compartido de expediente | (c) parcial, no alcanza |
| C6 | Disputas y reclamos | **No conviene** | ninguno se cumple |
| C7 | Contabilidad (libro y ERP) | **No conviene** separar más; cortar la lectura directa de `erp` | ADR-014 lo prohíbe |
| C8 | Archivos | **No conviene** | ninguno se cumple |
| C9 | Facturación electrónica SIN (en `tarifas`) | **No conviene hoy**; reevaluar al conectar el SIN real | (c) latente |
| F | Fusiones (veredicto inverso) | **Ninguna** cumple "siempre cambian juntos" | — |

Framework para todo lo que se cree o se toque: **Spring Boot 21 + `plataforma/comun-*`** (patrón presente: plugin
`id("aportaya.servicio")` en `servicios/aportes/build.gradle.kts:5`, esqueleto generado por `scripts/nuevo_servicio.py`
según `servicios/aportes/build.gradle.kts:1`). Ningún candidato tiene una razón técnica para otro framework, así que no
hace falta ADR de excepción (AMB-2 del PLAN queda contestada en ese sentido; confirmar con Pablo).

---

## C1 — KYC / debida diligencia → **servicio nuevo `kyc`** (PROPUESTO)

### Hechos
- El contexto está **partido en dos servicios**: `identidad` tiene `documento_identidad`, `verificacion_kyc`,
  `perfil_financiero`, `referencia_personal` (y `borrador_onboarding`, fuera del modelo); `cumplimiento` tiene
  `debida_diligencia`, `declaracion_pep`, `beneficiario_final`, `declaracion_origen_fondos`, `revision_periodica_kyc`,
  `expediente_cliente`, `calificacion_riesgo_cliente` (matriz §3, recolector §2b).
- **El mismo caso de uso, CU-02 "Elevar nivel de debida diligencia", está implementado en los dos**:
  `servicios/cumplimiento/.../aplicacion/CU02ElevarDiligencia.java` y cinco clases `CU02*` en
  `servicios/identidad/.../aplicacion/` (`CU02IniciarVerificacion`, `CU02GuardarFotoDelExpediente`, `CU02RevisarExpediente`,
  `CU02ActualizarFechaExpiracion`, `CU02ConsultarEstadoDeVerificacion`) — evidencia `H4.S1.M2.txt`.
- `identidad` es N1 (`servicios/identidad/descriptor.yml:9`), el servicio con más operaciones (75) y con más cambios: 139
  de 372 commits con código `main` (129 de 356 si se excluyen barridos) — evidencia `H4.S1.M2.txt`. El MVP toca 82 archivos
  de `identidad` (matriz §7), varios de KYC (`CU02NivelKycTest`, `BorradorOnboarding*Test`).
- Las operaciones de dinero **no** consultan KYC en línea: leen el nivel ya replicado en
  `nucleo_financiero.cuenta_billetera.nivel_debida_diligencia` (`servicios/cumplimiento/.../LimiteRepositorio.java:114-116`).
- `cumplimiento` ya publica `cumplimiento.diligencia_elevada`, `diligencia_observada`, `kyc_revisado`, `pep_declarado`
  (`CU02ElevarDiligencia.java:113,159`, `CU03DeclararPep.java:149`, `CU06RevisarConocimiento.java:164`).

### Justificación 98.7
- **(a) Ciclo de vida de datos propio:** el expediente de conocimiento del cliente se retiene por plazo regulatorio y se
  revisa periódicamente (CU-06); las credenciales y sesiones rotan en minutos. Hoy el expediente tiene **dos dueños**, que es
  justo lo que 98.1.1 prohíbe en espíritu.
- **(b) Cadencia distinta:** autenticar ocurre en cada petición (N1); verificar identidad ocurre al alta y en revisiones. El
  servicio más cambiado del repo (`identidad`) arrastra al camino crítico de login cada cambio de KYC.
- **(c) Perfil de riesgo distinto:** fotos y números de documento (PII de categoría especial, regla 90.2), proveedor externo
  de verificación (ADR-058 `VerificadorDeIdentidad`, `docs/Arquitectura/ADR-058 …` §1), archivos (ADR-034). Aislarlo saca esa
  superficie del servicio que emite los tokens.
- **HIPÓTESIS (d):** frontera de equipo — no se encontró evidencia de un equipo de cumplimiento separado. No se usa como razón.

### Alternativa evaluada y descartada: mudar KYC entero a `cumplimiento` (sin servicio nuevo)
Cumple (a) y (c) sin crear nada, pero `cumplimiento` ya es el esquema más grande (45 tablas) y mezcla al menos tres
contextos (LFT/UIF, protección al consumidor y gobierno/riesgo interno, matriz §3). Además es N3
(`servicios/cumplimiento/descriptor.yml:9`) y el alta de usuarios pasaría a depender de él. **Si Pablo prefiere no crear un
servicio, esta es la opción B** y el resto del plan de abajo vale igual cambiando el destino.

### Diseño esbozado
- **Framework:** Spring Boot 21 + `comun-dominio`, `comun-datos`, `comun-web`, `comun-mensajeria`, `comun-archivos`.
- **Nivel ADR-037: N2.** Se cae y el alta o la elevación de nivel se atrasan; ninguna operación de dinero lo llama (leen el
  nivel replicado). Mínimo 3 réplicas (piso N2, como `servicios/grupos/descriptor.yml:13`).
- **Contrato OpenAPI (esbozo, prefijo nuevo `/kyc` a reservar en `scripts/modelo.py:199` `PREFIJOS`):**
  - `POST /kyc/verificaciones` (iniciar; idempotente por clave) · `GET /kyc/verificaciones/{id}`
  - `PUT /kyc/verificaciones/{id}/documentos/{lado}` (foto, vía `comun-archivos`)
  - `POST /kyc/verificaciones/{id}/revision` (backoffice) · `GET /kyc/personas/{usuarioId}/nivel` (solo servicio)
  - `POST /kyc/declaraciones/pep` · `POST /kyc/declaraciones/beneficiario-final` · `POST /kyc/revisiones-periodicas`
  - **Compatibilidad (98.1.3):** `GET /usuarios/{usuarioId}/kyc` de `identidad`
    (`servicios/identidad/src/main/resources/openapi/identidad.yaml:1089`) sigue vivo, respondiendo desde una proyección,
    hasta la fecha de retiro que se declare; la consumen `grupos` (`PersonasPorHttp`) y `transparencia`
    (`IdentidadPorHttp.java:27`).
- **Eventos (productor `kyc`):** `kyc.verificacion_iniciada`, `kyc.nivel_elevado`, `kyc.nivel_observado`,
  `kyc.revision_vencida`, `kyc.pep_declarado`. Reemplazan con versión nueva a los cuatro `cumplimiento.*` de arriba (convivencia
  y fecha de retiro, 98.1.3). **Consumidores:** `identidad` (proyección del nivel para el perfil), `nucleo-financiero`
  (actualiza `cuenta_billetera.nivel_debida_diligencia`), `cumplimiento` (alimenta monitoreo LFT). Esquemas en el registry
  del lote G (H5.S1).
- **Dependencias sincrónicas:** `kyc` → ninguna en el camino de usuario (el proveedor externo va por puerto con circuito,
  ADR-058). Entrantes: app → `kyc` (1 salto); `grupos` → `kyc` (`/kyc/personas/{id}/nivel`) = cliente → `grupos` → `kyc`,
  **2 saltos** (98.2.5 cumple).
- **Dinero:** no mueve fondos → **sin saga**. Sí condiciona límites: si el nivel no llegó por evento, se aplica el nivel más
  bajo (denegar por omisión, ADR-029).
- **Kong:** ruta `/kyc` → upstream `kyc` con un target por réplica, healthcheck a `/actuator/health/readiness` (igual que
  `servicios/aportes/descriptor.yml:22`), plugin JWT. Nombres a alinear con `scripts/generar_gateway.py` del lote B (su rama
  `claude/kong-b-*` no estaba publicada al 2026-12-03: `git branch -r` no la lista).

### Plan expand → migrate → contract (97.3.5)
1. **Expand.** Módulo nuevo `16_kyc.puml` en `docs/entidades/` + `MODULOS`/`ESQUEMA`/`PREFIJOS` en `scripts/modelo.py` (única
   fuente de verdad, 97.1) → `generar_ddl.py` crea el esquema `kyc` vacío y el rol `svc_kyc`. Esqueleto con
   `scripts/nuevo_servicio.py`. `identidad` y `cumplimiento` empiezan a publicar por outbox cada cambio de las tablas que se
   mudan (evento de integración, no la entidad, 98.1.5); `kyc` las proyecta. Nadie lee la base del otro.
2. **Migrate.** Carga inicial por el mecanismo de migraciones (rol de migración, nunca a mano, 97.1.5), con verificación de
   conteos y de hash por fila; luego se cambia el **escritor**: los `CU02*` de `identidad` y `CU02ElevarDiligencia`,
   `CU03DeclararPep`, `CU06RevisarConocimiento` de `cumplimiento` pasan a `kyc`. Las rutas viejas responden desde proyección.
3. **Contract.** Tras una ventana de convivencia declarada, se quitan las tablas de los `.puml` de 01 y 12, se retiran los
   eventos `cumplimiento.*` viejos y la ruta `/usuarios/{id}/kyc`. Backup verificado antes (97.3.6). Verificación de deriva en
   verde en cada paso (97.2).

**Riesgo:** alto (toca el servicio N1 más cambiado y trabajo vivo del MVP). **Cuándo:** después del merge de #562/MVP y de los
puntos 1 a 4 de la lista final.

---

## C2 — Listas, AML/LFT y ROS → **mudar a `cumplimiento`** (sin servicio nuevo)

- **Hecho:** `auditoria` tiene `lista_restrictiva_externa`, `coincidencia_lista`, `reporte_operacion_sospechosa`,
  `regla_cumplimiento`, `alerta_cumplimiento` (módulo 09, `docs/entidades/09_auditoria_reportes.puml`) **sin ninguna referencia
  en `src/main`**; `cumplimiento` implementa el monitoreo LFT con sus propias tablas (`alerta_monitoreo_lft` 9 usos,
  `caso_investigacion_lft`, `registro_operacion_relevante`; recolector §2b).
- **Por qué no un servicio:** ningún criterio 98.7 lo pide; es un contexto con **dos dueños**, y se corrige dándole uno.
- **Por qué ahora:** al no tener uso en código, la mudanza es solo de modelo (expand en 12 → contract en 09), sin migrar escritores.
  HIPÓTESIS: TEST puede tener filas sembradas (`sql/60_semillas`); se verifica con conteo antes del contract.
- Nivel: sin cambio (`cumplimiento` N3). Kong: sin cambio. Dinero: no. **Riesgo: bajo.**
- Si C1 se aprueba, `coincidencia_lista` del onboarding podría ir a `kyc`: se decide en el diseño de C1, no acá.

## C3 — Sorteo u orden de cobro → **no conviene un servicio**

- **Hecho:** el sorteo vive en `grupos` (`turno`, `sorteo_turnos`, `snapshot_sorteo`; `CU60Sortear.java`) y el mercado de turnos
  en `entregas` (`oferta_turno`, `cesion_derecho`, `subasta_cupo`, `puja_subasta`, **todas sin uso en `main`**). `grupos`
  consume `entregas.derecho_cedido`, que nadie publica (matriz §5). El protocolo del sorteo ya es un átomo compartido
  (`docs/Arquitectura/ADR-040 …:62` §4).
- **98.7:** (a) no — el turno no tiene ciclo propio fuera del grupo; (b) no — se sortea una vez por grupo; (c) sí es área de
  máxima sensibilidad (90.5), pero el riesgo ya está acotado por el compromiso verificable; separarlo agrega una saga entre
  grupo y sorteo sin bajar el riesgo. **No conviene.**
- **Lo que sí se propone (decisión de dueño, sin servicio):** fijar el dueño del mercado de turnos **antes** de implementarlo,
  ya que hoy es barato (sin uso). Opción 1: dejarlo en `entregas` y publicar `entregas.derecho_cedido` de verdad. Opción 2:
  mudarlo a `grupos`, dueño del `turno`. `DECISION_REQUIRED` (Pablo). **Riesgo: bajo.**

## C4 — Cobros, pagos QR y conciliación → **no conviene**

- **Hecho:** `aportes` (N1, 4–10 réplicas, `servicios/aportes/descriptor.yml:9-14`) tiene obligación y pago en el mismo esquema;
  el cobro escribe ambos en una sola transacción (`servicios/aportes/.../aplicacion/CU21CobrarAporte.java:44-45,58`: `ObligacionRepositorio` y `PagoRepositorio` bajo `@Transactional`). El ingreso de webhooks ya es común, en biblioteca
  (`docs/Arquitectura/ADR-058 …:78` RM-04). `qr_cobro`, `orden_cobro`, `intento_pago`, `extracto_bancario` no tienen uso en `main`.
- **98.7:** (a) no — pago y obligación cambian en la misma transacción; separarlos convierte una transacción local en una saga
  de dinero (91, 98.3) sin ganancia. (b) no — la escala del cobro es la de `aportes`. (c) el webhook público es superficie
  distinta, pero ya está aislado en `comun-web`. **No conviene.** Reevaluar si se integra un segundo proveedor con volumen propio.

## C5 — Reputación y debido proceso → **no conviene un servicio**

- **Hecho:** el expediente con plazo y apelación existe tres veces con sujetos distintos: cuenta (`identidad`,
  `expediente_medida_cuenta`…), deuda/sanción (`garantia`, `sancion`, `apelacion_sancion`, `descargo_participante`, **sin uso en
  `main`**), organizador (`organizador`, `sancion_organizador`, `apelacion_sancion_org`, sin uso). La reputación vive en
  `transparencia` con proyección en `identidad` (ADR-040 §2).
- **98.7:** (c) parcial — afecta patrimonio y reputación (91.4), pero cada expediente es consecuencia de hechos de **su**
  dominio; un servicio `debido-proceso` necesitaría llamar o escuchar a tres dueños para decidir, y ninguno de los tres tiene
  hoy código que lo justifique. **No conviene.**
- **Alternativa propuesta (no es división):** un átomo compartido de máquina de estados del expediente (estado → evidencia →
  plazo de descargo → `FIRME` → apelación) en `plataforma/comun-dominio`, con el precedente de ADR-040 §4. Se decide cuando
  se implemente la primera sanción de `garantia`.

## C6 — Disputas y reclamos → **no conviene**

- **Hecho:** `aportes.disputa_pago` (atada a `pago`, sin uso en `main`) y `cumplimiento.reclamo_cliente` (reclamo regulado,
  6 usos). `garantia` y `organizador` (N2) consultan el efecto de un reclamo por HTTP a `cumplimiento` (N3)
  (`servicios/garantia/.../EfectoDeReclamosPorHttp.java:33`, `servicios/organizador/.../EfectoDeReclamosPorHttp.java:32`).
- **98.7:** ninguno. La disputa es del pago; el reclamo es regulatorio. **No conviene.**
- **HIPÓTESIS a decidir:** la llamada N2 → N3 invierte el nivel (ADR-037 §1); reemplazarla por un evento `reclamo.efecto_*`
  con proyección local eliminaría la inversión. Entra en el punto 3 de la lista.

## C7 — Contabilidad → **no conviene separar más**

- **Hecho:** el libro vive en `nucleo-financiero` a propósito (ADR-014 `…:61-71`): débito y asiento en la misma transacción.
  `erp` es contabilidad de gestión (N3). **Pero `erp` lee el libro directo**
  (`servicios/erp/.../PeriodoRepositorio.java:162-163`, `PresupuestoRepositorio.java:134-136`) sin `GRANT` que lo permita
  (`sql/00_base/03_permisos.sql:27-31`) — viola 98.1.1.
- **98.7:** separar el libro de la billetera cumpliría (c) en apariencia, pero ADR-014 muestra que convierte el cuadre de
  la partida doble en una saga (`…:61-71`): el riesgo **sube**. Separar `erp` ya está hecho y se sostiene por (a) y (b): trabaja
  sobre períodos cerrados (`servicios/erp/descriptor.yml:9`, N3). No hay un tercer contexto contable que justifique otro servicio.
- **Veredicto:** no se separa el libro (rompería la partida doble). Se propone **cortar la lectura directa**: proyección en
  `erp` alimentada por los eventos del libro (lo que el propio comentario de `PeriodoRepositorio.java:158-161` pide). Punto 1
  de la lista.

## C8 — Archivos → **no conviene**

- **Hecho:** es un puerto de biblioteca (`AlmacenDeArchivos`, `docs/Arquitectura/ADR-034 …:50-61`) con adaptador local o S3, y
  ADR-034 declara que no hay tabla de objetos (`:181`). No hay datos propios que custodiar.
- **98.7:** ninguno. Un servicio de archivos agregaría un salto a cada subida de comprobante o foto de KYC. **No conviene.**

## C9 — Facturación electrónica SIN (en `tarifas`) → **no conviene hoy**

- **Hecho:** vive en `tarifas`, que es N1 (`servicios/tarifas/descriptor.yml:9`). El SIN va por un puerto con simulador por
  omisión, diseñado para que "su caída no pueda detener la operación"
  (`servicios/tarifas/.../dominio/puertos/ServicioDeImpuestos.java:8-12`). `lote_envio_sin` no tiene uso en `main`.
- **98.7:** (c) latente — integración con la autoridad tributaria, con credenciales y ventanas propias —, pero hoy no hay
  adaptador real. **Reevaluar cuando se conecte el SIN real**; hasta entonces, el puerto asíncrono alcanza.

## F — Veredicto inverso: fusiones

- **Criterio 98.7 "siempre cambian juntos":** ningún par lo cumple. Con barridos excluidos (commits que tocan ≥ 4 servicios), el
  par más acoplado es `erp+publicidad` con **2** commits juntos (Jaccard 0,20) y, entre servicios activos,
  `aportes+nucleo-financiero` y `entregas+nucleo-financiero` con 8 (Jaccard 0,12). Sin excluir barridos el máximo es 0,40 y lo
  explican los barridos transversales, no el dominio (evidencia `H4.S1.M2.txt`).
- `aportes` + `nucleo-financiero`: el acople es la saga cobro → aplicación (`aportes.aporte_cobrado` → `nucleo_financiero.aporte_aplicado` /
  `aporte_no_aplicado` → compensación en `aportes`, matriz §2). ADR-014 los separa a propósito; fusionarlos metería toda la
  operación de cobro en el servicio del libro. **No fusionar**; vigilar el Jaccard.
- `publicidad` (3 commits focalizados, 8/14 tablas usadas) e `inversiones` (2 commits, 3/14): poco movimiento, pero son N3,
  de perfiles de riesgo distintos entre sí y del resto (anunciantes frente a inversión con aliado regulado), y ADR-057 ya decidió
  ampliar `publicidad` con el módulo `alianzas` (`docs/Arquitectura/ADR-057 …:65-80`). **No fusionar.**
- `organizador` + `grupos`: ADR-054 volvió opcional al organizador humano (`docs/Arquitectura/ADR-054 …` D1, D6), lo que baja
  la centralidad de `organizador`. Co-cambio casi nulo. **No fusionar hoy**; reevaluar si, tras ADR-054, `organizador` queda sin
  tráfico.

## Hallazgos que la división no resuelve, pero que la condicionan

1. **Lecturas de esquema ajeno (98.1.1):** `erp` → libro; `cumplimiento` → `nucleo_financiero.consumo_limite` y
   `cuenta_billetera` (`LimiteRepositorio.java:84,116`); `publicidad` → `organizador.organizador`
   (`CU110AltaDeAnunciante.java:177`, `CreativaRepositorio.java:94`). Ningún `GRANT` las habilita (matriz §6). Mientras existan,
   ningún esquema puede salir a su propia base.
2. **Eventos con consumidor y sin productor:** `aportes.periodo_recaudado` (entrega automática) y `entregas.derecho_cedido`
   (matriz §5). HIPÓTESIS: la entrega automática por evento nunca se dispara.
3. **ADR-040 incumplido:** `sorteo.revelado`, `reputacion.recalculada`, `restriccion.aplicada` no se consumen o no existen;
   `transparencia` pide el paquete del sorteo por HTTP a `grupos`, lo que ADR-040 §3 prohíbe (matriz §5).
4. **Niveles invertidos (ADR-037 §1):** `aportes`, `nucleo-financiero` e `identidad` (N1) llaman en sincrónico a `grupos` y
   `organizador` (N2); `grupos`, `garantia` y `organizador` (N2) llaman a `cumplimiento`/`transparencia` (N3). Ciclos
   `aportes⇄grupos`, `identidad⇄grupos`, `grupos⇄transparencia` (matriz §4). El MVP agrega otra arista `grupos → aportes`
   (`CuotasDelPeriodoPorHttp`).
5. `identidad.borrador_onboarding` fuera del modelo, con PII y `monto_mensual_estimado TEXT` (matriz §1).

## Lista corta para aprobar (H4.S1.M3) — ordenada por valor / riesgo

Ninguno de estos puntos se ejecuta sin la aprobación escrita de Pablo. Los puntos 1 a 5 **no crean servicios**.

| Orden | Qué | Tipo | Valor | Riesgo | Cuándo | Qué se aprueba |
|---|---|---|---|---|---|---|
| 1 | Cortar las 3 lecturas de esquema ajeno (`erp`, `cumplimiento`, `publicidad`) por API o proyección por evento | Corrección de frontera | Alto (prerrequisito de 98.1 y del lote F) | Bajo | Ya (no choca con el MVP: ninguno de los tres archivos está en su diff) | Sí / No |
| 2 | Decidir niveles: subir `grupos` (y `organizador`) a N1, **o** sacar sus llamadas del camino N1 (p. ej. admisibilidad del cobro por proyección) | Decisión ADR-037 | Alto (disponibilidad del cobro) | Bajo (decidir) / Medio (ejecutar) | Decidir ya; ejecutar después del MVP | Opción A (subir nivel) / B (cortar llamada) |
| 3 | Conectar o retirar los consumidores huérfanos (`aportes.periodo_recaudado`, `entregas.derecho_cedido`) y alinear código ↔ ADR-040 (evento en vez de HTTP para el paquete del sorteo) | Corrección de contrato | Alto (entrega automática) | Medio (toca `aportes`/`entregas`, activos en el MVP) | Después del merge del MVP | Sí / No, y si ADR-040 se cumple o se enmienda |
| 4 | Mudar las tablas AML/listas/ROS de `auditoria` a `cumplimiento` (C2) | Mudanza sin servicio | Medio | Bajo (sin uso en código) | Ya | Sí / No |
| 5 | Fijar el dueño del mercado de turnos (C3) antes de implementarlo | Decisión de dueño | Medio | Bajo (sin uso en código) | Ya | `entregas` / `grupos` |
| 6 | **Servicio nuevo `kyc`** (C1), o su opción B (todo a `cumplimiento`) | Servicio nuevo | Alto | **Alto** | Después del MVP y de 1, 2 y 4 | Crear `kyc` / Opción B / No |
| — | C4, C5, C6, C7 (separar libro), C8, C9 y toda fusión | No conviene | — | — | — | Confirmar el "no" |

## Ambigüedades registradas (a confirmar con Pablo)

- **AMB-C1:** ¿existe o va a existir un equipo de cumplimiento separado? Si sí, C1 suma el criterio (d). Supuesto tomado: no.
- **AMB-C2:** el nombre `kyc` y el prefijo `/kyc` son propuesta; no se reservó nada (no es de este lote tocar `scripts/modelo.py`).
- **AMB-C3:** `borrador_onboarding` (datos de KYC del alta) ¿va a `kyc` o queda en `identidad`? Supuesto: se decide en el diseño de C1.
- **AMB-C4:** que los eventos huérfanos sean un defecto y no alcance futuro es HIPÓTESIS; lo confirma el dueño de `aportes`/`entregas`.

## No cubierto

- Nada se ejecutó en runtime (peldaño `DISCOVERED`): ni la carga de los servicios, ni las cadenas de llamadas, ni la falla
  `42501` supuesta en las lecturas ajenas.
- El co-cambio mide commits, no despliegues: "siempre se despliegan juntos" no se pudo medir (no hay historial de despliegues en el repo).
- El diseño de C1 es un esbozo: no hay OpenAPI escrito, ni prueba de contrato, ni esquema de eventos registrado. Eso es H4.S2 (lote F),
  después de la aprobación.
- No se leyó el código de cada endpoint: los veredictos se apoyan en tablas, contratos, eventos, clientes HTTP, ADRs y co-cambio.
