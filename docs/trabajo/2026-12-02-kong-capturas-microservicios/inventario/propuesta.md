# Propuesta de división de microservicios — H4.S1.M2 (lote C)

- Fecha: 2026-12-03 · Base: [`matriz.md`](./matriz.md) (H4.S1.M1) · Evidencia: [`evidencia/H4.S1.M2.txt`](../evidencia/H4.S1.M2.txt)
- **Nada de esto se crea sin la aprobación de Pablo (H4.S1.M3, `DECISION_REQUIRED`).** Es una propuesta, no un plan de ejecución.
- Criterio rector: regla 98.7. Un servicio nuevo se justifica con al menos uno de: **(a)** ciclo de vida de datos propio y
  dueño claro, **(b)** escala o cadencia de despliegue distinta, **(c)** perfil de riesgo distinto, **(d)** frontera de equipo
  existente. "Para que no crezca el otro" es un módulo. Dos servicios que siempre cambian juntos son uno.
- **Ronda 2 (2026-12-03, EJEC-C2):** corrige los bloqueantes F1–F4 y las observaciones del veredicto
  (`sesiones/veredictos/C.md`). Toda afirmación marcada HECHO tiene su comando en
  [`evidencia/H4.S1.M2-auditoria.txt`](../evidencia/H4.S1.M2-auditoria.txt) (108 citas, 0 fallas); lo que no se pudo
  verificar quedó como HIPÓTESIS.
- **Decisiones de Pablo posteriores a la primera entrega** (PLAN de `pablo/plataforma/kong-capturas-microservicios`,
  H4.S1.M4 y H4.S5): se separa **solo `kyc`**; **`pagos` DESCARTADO**; se ejecutan las correcciones de frontera **1**
  (lecturas de base ajena) y **4** (AML a `cumplimiento`); la **3** (eventos huérfanos) la tomó el MVP:
  `aportes.periodo_recaudado` es un defecto y `entregas.derecho_cedido` es alcance retirado (P-17.1). La lista corta del
  final refleja ese estado.
- AMB-1 del PLAN ("pocos microservicios") se tomó como "proponer por contexto acotado y no por cantidad". **Resultado: se
  propone UN servicio nuevo, cero fusiones, y cinco correcciones de frontera que no crean servicios.**

## 0. Resumen

| # | Candidato | Veredicto | Criterio 98.7 |
|---|---|---|---|
| C1 | KYC / debida diligencia frente a identidad | **Proponer servicio `kyc`** (unifica lo que hoy está partido entre `identidad` y `cumplimiento`) — **aprobado por Pablo** (H4.S3) | (a) + (b) + (c) |
| C2 | Listas, AML/LFT y ROS | **Mudar** las tablas AML de `auditoria` a `cumplimiento`; sin servicio nuevo — **aprobado** (H4.S5.M6) | — (corrige frontera) |
| C3 | Sorteo u orden de cobro | **No conviene** servicio; el mercado de turnos es alcance retirado (P-17.1) | ninguno se cumple |
| C4 | Cobros, pagos QR y conciliación | **No conviene** — `pagos` **DESCARTADO** por Pablo | (c) en parte; no alcanza: la transacción única del cobro |
| C5 | Reputación y debido proceso | **No conviene** servicio; átomo compartido de expediente | (c) parcial, no alcanza |
| C6 | Disputas y reclamos | **No conviene** | ninguno se cumple |
| C7 | Contabilidad (libro y ERP) | **No conviene** separar más; cortar la lectura directa de `erp` | ADR-014 lo prohíbe |
| C8 | Archivos | **No conviene** | ninguno se cumple |
| C9 | Facturación electrónica SIN (en `tarifas`) | **No conviene hoy**; reevaluar al conectar el SIN real | (c) latente |
| F | Fusiones (veredicto inverso) | **Ninguna** cumple "siempre cambian juntos"; `organizador` queda para decidir su retiro (ADR-055 E5), no su fusión | — |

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
  de 372 commits con código `main` (129 de 356 si se excluyen barridos) — `evidencia/H4.S1.M2-cocambio.py`, salida en
  `H4.S1.M2.txt`. **El clon es superficial** (`git rev-parse --is-shallow-repository` → `true`): esos 372 commits van del
  2026-09-23 al 2026-11-30 y el corte es del clon, no el primer commit del repo. El MVP toca 82 archivos
  de `identidad` (matriz §7), varios de KYC (`CU02NivelKycTest`, `BorradorOnboarding*Test`).
- Las operaciones de dinero **no** consultan KYC en línea: `cumplimiento` lee el nivel que decide los topes en
  `nucleo_financiero.cuenta_billetera.nivel_debida_diligencia` (`servicios/cumplimiento/.../LimiteRepositorio.java:114-117`,
  lectura de esquema ajeno, hallazgo 1). **Corrección de la ronda 2 (F2): ese nivel no está replicado.** Se escribe una sola
  vez, al abrir la cuenta, fijo en `"SIMPLIFICADA"` (`servicios/nucleo-financiero/.../AperturaDeBilleteras.java:118-126`);
  ningún código de `servicios/` hace `UPDATE` de esa columna, y ningún `@KafkaListener` consume
  `cumplimiento.diligencia_elevada`, `diligencia_observada` ni `kyc_revisado` — ni en HEAD ni en la rama MVP
  (`evidencia/H4.S1.M2-auditoria.txt`, sección "Ausencias"). **Hallazgo de riesgo (6, abajo): hoy, elevar la debida
  diligencia no cambia los topes de la billetera.**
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
- **Nivel ADR-037: N2.** Se cae y el alta o la elevación de nivel se atrasan; ninguna operación de dinero lo llama en
  sincrónico: `nucleo-financiero` mantiene su copia del nivel consumiendo los eventos de `kyc`. **Ese consumidor hoy no
  existe** (hallazgo 6) y es parte obligatoria del diseño, no un detalle de la migración. Mínimo 3 réplicas (piso N2, como `servicios/grupos/descriptor.yml:13`).
- **Contrato OpenAPI (esbozo, prefijo nuevo `/kyc` a reservar en `scripts/modelo.py:199` `PREFIJOS`):**
  - `POST /kyc/verificaciones` (iniciar; idempotente por clave) · `GET /kyc/verificaciones/{id}`
  - `PUT /kyc/verificaciones/{id}/documentos/{lado}` (foto, vía `comun-archivos`)
  - `POST /kyc/verificaciones/{id}/revision` (backoffice) · `GET /kyc/personas/{usuarioId}/nivel` (solo servicio)
  - `POST /kyc/declaraciones/pep` · `POST /kyc/declaraciones/beneficiario-final` · `POST /kyc/revisiones-periodicas`
  - **Compatibilidad (98.1.3):** `GET /usuarios/{usuarioId}/kyc` de `identidad`
    (`servicios/identidad/src/main/resources/openapi/identidad.yaml:1089`) sigue vivo, respondiendo desde una proyección,
    hasta la fecha de retiro que se declare; la consumen `grupos` (`PersonasPorHttp.java:25`) y `transparencia`
    (`IdentidadPorHttp.java:35`; el cliente se configura en `:27`).
- **Eventos (productor `kyc`):** `kyc.verificacion_iniciada`, `kyc.nivel_elevado`, `kyc.nivel_observado`,
  `kyc.revision_vencida`, `kyc.pep_declarado`. Reemplazan con versión nueva a los cuatro `cumplimiento.*` de arriba (convivencia
  y fecha de retiro, 98.1.3). **Consumidores:** `identidad` (proyección del nivel para el perfil), `nucleo-financiero`
  (actualiza `cuenta_billetera.nivel_debida_diligencia` — consumidor **nuevo**: hoy nadie actualiza esa columna),
  `cumplimiento` (alimenta monitoreo LFT). Esquemas en el registry
  del lote G (H5.S1).
- **Dependencias sincrónicas:** `kyc` → ninguna en el camino de usuario (el proveedor externo va por puerto con circuito,
  ADR-058). Entrantes: app → `kyc` (1 salto); `grupos` → `kyc` (`/kyc/personas/{id}/nivel`) = cliente → `grupos` → `kyc`,
  **2 saltos** (98.2.5 cumple).
- **Dinero:** no mueve fondos → **sin saga**. Sí condiciona límites: si el nivel no llegó por evento, se aplica el nivel más
  bajo (denegar por omisión, `docs/Arquitectura/ADR-029 …:14`).
- **Kong:** ruta `/kyc` → upstream `kyc` con un target por réplica, healthcheck a `/actuator/health/readiness` (igual que
  `servicios/aportes/descriptor.yml:22`), plugin JWT. Nombres a alinear con lo que publique el lote B en `claude/kong-b-gateway`
  (`git ls-remote origin 'refs/heads/claude/kong-b*'` la lista al 2026-12-03T04:43Z; la primera entrega decía que no
  estaba publicada, afirmación que el revisor no pudo confirmar ni refutar y que se retira).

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
  en `src/main`**; `cumplimiento` implementa el monitoreo LFT con sus propias tablas (`alerta_monitoreo_lft`, que nombran 4 archivos Java de
  `main` — `evidencia/H4.S1.M2-auditoria.txt`; `caso_investigacion_lft`, `registro_operacion_relevante`; recolector §2b).
  *(La primera entrega decía "9 usos" sin salida que lo respaldara; se reemplazó por el conteo de archivos con su comando.)*
- **Por qué no un servicio:** ningún criterio 98.7 lo pide; es un contexto con **dos dueños**, y se corrige dándole uno.
- **Por qué ahora:** al no tener uso en código, la mudanza es solo de modelo (expand en 12 → contract en 09), sin migrar escritores.
  HIPÓTESIS: TEST puede tener filas sembradas (`sql/60_semillas`); se verifica con conteo antes del contract.
- Nivel: sin cambio (`cumplimiento` N3). Kong: sin cambio. Dinero: no. **Riesgo: bajo.** **Aprobado por Pablo el 2026-12-03**
  (PLAN H4.S5.M6, después del merge de EJEC-7).
- Si C1 se aprueba, `coincidencia_lista` del onboarding podría ir a `kyc`: se decide en el diseño de C1, no acá.

## C3 — Sorteo u orden de cobro → **no conviene un servicio**

- **Hecho:** el sorteo vive en `grupos` (`turno`, `sorteo_turnos`, `snapshot_sorteo`; `CU60Sortear.java`, que publica
  `grupos.sorteo_revelado` en `:220`) y el mercado de turnos en `entregas` (`oferta_turno`, `subasta_cupo`, `puja_subasta` **sin uso en `main`**, recolector §2b;
  `cesion_derecho` solo se **lee**: `CesionRepositorio.java:22`, desde `RegistroDelFondeo` — la primera entrega la daba sin
  uso, corrección de la ronda 2). `grupos` consume `entregas.derecho_cedido`, que nadie publica, y lo
  consume **encendido por omisión** (`servicios/grupos/src/main/resources/application.yml:115-118`,
  `CESION_CONSUMO_HABILITADO:true`). El protocolo del sorteo ya es un átomo compartido
  (`docs/Arquitectura/ADR-040 …:62-64` §4).
- **98.7:** (a) no — el turno no tiene ciclo propio fuera del grupo; (b) no — se sortea una vez por grupo; (c) sí es área de
  máxima sensibilidad (90.5), pero el riesgo ya está acotado por el compromiso verificable; separarlo agrega una saga entre
  grupo y sorteo sin bajar el riesgo. **No conviene.**
- **Mercado de turnos:** la primera entrega pedía fijarle dueño. **Ya no aplica:** según el PLAN (H4.S5.M5), Pablo prohibió
  permutas y subastas de turno (P-17.1, 2026-12-02); es alcance retirado y el MVP retira `ConsumidorDeCesionesKafka` en la
  tanda 2. Queda para el modelo decidir si las cuatro tablas sin uso se contraen (no es de este lote).

## C4 — Cobros, pagos QR y conciliación → **no conviene** (Pablo: `pagos` **DESCARTADO**, 2026-12-03)

- **Hecho:** `aportes` (N1, 4–10 réplicas, `servicios/aportes/descriptor.yml:9-14`) tiene obligación y pago en el mismo
  esquema. El cobro escribe los dos en **una sola transacción**: `CU21CobrarAporte` (`servicios/aportes/.../aplicacion/CU21CobrarAporte.java`)
  inyecta `ObligacionRepositorio` y `PagoRepositorio` (`:44-45`) y, dentro del método `@Transactional` (`:58`), hace
  `pagos.registrar(` (`:103`) y `obligaciones.acreditar(` (`:127`).
- **Hecho — corrección de la ronda 2 (F1):** la primera entrega decía que el ingreso de webhooks "ya es común, en
  biblioteca" y "ya está aislado en `comun-web`". **Es falso.** ADR-058 RM-04 **pide** un ingreso común en
  `plataforma/comun-web` (`docs/Arquitectura/ADR-058 …:78`), pero no existe: `plataforma/comun-web` tiene **0** archivos
  con "webhook" en HEAD, `origin/dev` y la rama MVP. El webhook de la pasarela vive en `servicios/aportes`:
  `CU100RecibirWebhookPasarela.java`, `VerificadorDeFirmaWebhook.java`, `WebhookRepositorio.java`, la ruta pública
  `/pagos/webhooks/{proveedorCodigo}` (`aportes.yaml:309`); 23 archivos Java de `main` de `aportes` nombran "webhook"
  (`evidencia/H4.S1.M2-auditoria.txt`). `CU100` es `@Transactional` (`:83`): registra el webhook y, en la misma
  transacción, busca el `pago` por referencia del proveedor (`:152-155`). Hoy **no acredita**: lo declara su Javadoc
  (`:45-47`: "`CU21CobrarAporte` acredita de forma síncrona").
- **Hecho:** ADR-055 E1 (aceptada) fija que **solo** el webhook firmado de la pasarela (o el débito de saldo recargado por
  QR) cambia una cuota a cobrada (`docs/Arquitectura/ADR-055 …:60`). Cuando se implemente, el webhook pasa a ser el
  camino que acredita la obligación.
- `qr_cobro`, `orden_cobro`, `intento_pago`, `extracto_bancario` no tienen uso en `main` (recolector §2b).

**98.7, re-evaluado con el dato correcto:**
- **(a) no.** Pago y obligación cambian en la misma transacción (`CU21`), y `CU100` lee el `pago` en la suya.
- **(b) no.** La escala del cobro es la de `aportes`.
- **(c) se cumple en parte, y la primera entrega lo había descartado con una razón falsa.** El webhook es una superficie
  pública no autenticada que acredita dinero (90.5, 91.3.2) y hoy vive dentro de un servicio N1 que también guarda las
  obligaciones: ese perfil de riesgo **sí** es distinto del resto de `aportes`.
- **Por qué igual no conviene — la transacción, no la biblioteca:** con ADR-055 E1, el webhook verificado es lo que acredita.
  Si el webhook y el `pago` se mudan a un servicio `pagos` y la obligación queda en `aportes`, cada cobro deja de ser una
  transacción local (`CU21`, `@Transactional`) y pasa a ser una saga de dinero entre dos servicios (91, 98.3): outbox,
  consumidor idempotente, compensación y una ventana en la que el pago está confirmado y la obligación no. Eso **sube** el
  riesgo de lo que (c) quiere bajar. El riesgo propio de la superficie pública se acota sin servicio nuevo: firma siempre
  verificada (`VerificadorDeFirmaWebhook`), idempotencia por `(proveedor_id, clave)` (`aportes.yaml:321`, `uq_webhook_idem`) y
  controles de borde en la ruta de Kong (rate limit, tamaño de cuerpo) — HIPÓTESIS de diseño, a resolver en el lote B.
- **Veredicto: no conviene.** Coincide con la decisión de Pablo (H4.S2 `DESCARTADO`). Reevaluar si entra un segundo
  proveedor con volumen propio, o si se extrae el ingreso común de RM-04 (biblioteca, no servicio).

## C5 — Reputación y debido proceso → **no conviene un servicio**

- **Hecho (corregido en la ronda 2):** el expediente con plazo y apelación existe tres veces con sujetos distintos:
  - cuenta (`identidad`: `expediente_medida_cuenta`, `evidencia_medida_cuenta`, `apelacion_medida_cuenta`) — **sin uso en
    `main`** (recolector §2b);
  - deuda/sanción (`garantia`): `sancion` y `apelacion_sancion` sin uso, pero **`descargo_participante` sí se usa**
    (`CU25DeclararIncumplimiento.java:190,245`, `servicios/garantia/.../ExpedienteRepositorio.java:188`) — la primera entrega la daba sin uso;
  - organizador (`organizador`): `sancion_organizador` y `apelacion_sancion_org` **se usan**
    (`CU93SancionarOrganizador.java:107,229`, `DesempenoRepositorio.java:93,138,163`) — la primera entrega las daba sin uso.
    ADR-055 E5 retira la evaluación de desempeño del organizador (`docs/Arquitectura/ADR-055 …:64`), así que ese código
    probablemente se va con él (HIPÓTESIS; ver F).
  La reputación vive en `transparencia` con proyección en `identidad` (ADR-040 §2).
- **98.7:** (c) parcial — afecta patrimonio y reputación (91.4), pero cada expediente es consecuencia de hechos de **su**
  dominio; un servicio `debido-proceso` necesitaría llamar o escuchar a tres dueños para decidir. Que dos de los tres ya
  tengan código (descargo en `garantia`, sanción y apelación en `organizador`) no cambia eso: el código vive con su sujeto.
  **No conviene.**
- **Alternativa propuesta (no es división):** un átomo compartido de máquina de estados del expediente (estado → evidencia →
  plazo de descargo → `FIRME` → apelación) en `plataforma/comun-dominio`, con el precedente de ADR-040 §4. Ya hay dos
  implementaciones reales (`garantia`, `organizador`), que es el umbral para abstraer; pero si `organizador` se retira
  (ADR-055 E5) queda una sola. Se decide junto con el punto 8 de la lista.

## C6 — Disputas y reclamos → **no conviene**

- **Hecho:** `aportes.disputa_pago` (atada a `pago`) **está en uso** — corrección de la ronda 2 (F3; la primera entrega decía
  "sin uso en `main`"): `DisputaPagoRepositorio.java:18` (SELECT) y `:42` (INSERT), y `CU19ReembolsarPago.java:258`
  (`disputas.hayDisputaAbierta`, el reembolso se frena con una disputa abierta). `cumplimiento.reclamo_cliente` (reclamo
  regulado) la nombran 3 archivos Java de `main` (`evidencia/H4.S1.M2-auditoria.txt`; la primera entrega decía "6 usos" sin
  respaldo). `garantia` y `organizador` (N2) consultan el efecto de un reclamo por HTTP a `cumplimiento` (N3):
  `servicios/garantia/.../EfectoDeReclamosPorHttp.java:52`, `servicios/organizador/.../EfectoDeReclamosPorHttp.java:51`
  (`/reclamos/usuarios/{id}/efecto`; el destino se configura en `:33` y `:32`).
- **98.7:** ninguno. La disputa es del pago y se resuelve en su transacción (el reembolso la consulta en `CU19`); el reclamo
  es regulatorio. Que `disputa_pago` esté en uso **refuerza** el veredicto: separarla del `pago` agregaría una llamada
  remota dentro del reembolso. **No conviene.**
- **HIPÓTESIS a decidir:** la llamada N2 → N3 invierte el nivel (ADR-037 §1); reemplazarla por un evento `reclamo.efecto_*`
  con proyección local eliminaría la inversión. Entra en el punto 2 de la lista.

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

## F — Veredicto inverso: fusiones → **ninguna**

- **Criterio 98.7 "siempre cambian juntos":** ningún par lo cumple. Con barridos excluidos (commits que tocan ≥ 4 servicios), el
  par más acoplado es `erp+publicidad` con **2** commits juntos (Jaccard 0,20) y, entre servicios activos,
  `aportes+nucleo-financiero` y `entregas+nucleo-financiero` con 8 (Jaccard 0,12). Sin excluir barridos el máximo es 0,40 y lo
  explican los barridos transversales, no el dominio (`python3 -I evidencia/H4.S1.M2-cocambio.py ba21d557`, salida en
  `H4.S1.M2.txt`). **Límite de esta medición:** el clon es superficial; los 372 commits van del 2026-09-23 al 2026-11-30. Un
  acople anterior al corte no se ve (ver "No cubierto").
- `aportes` + `nucleo-financiero`: el acople es la saga cobro → aplicación (`aportes.aporte_cobrado` → `nucleo_financiero.aporte_aplicado` /
  `aporte_no_aplicado` → compensación en `aportes`, matriz §2). ADR-014 los separa a propósito; fusionarlos metería toda la
  operación de cobro en el servicio del libro. **No fusionar**; vigilar el Jaccard.
- `publicidad` (3 commits focalizados, 8/14 tablas usadas) e `inversiones` (2 commits, 3/14): poco movimiento, pero son N3,
  de perfiles de riesgo distintos entre sí y del resto (anunciantes frente a inversión con aliado regulado), y ADR-057 ya decidió
  ampliar `publicidad` con el módulo `alianzas` (`docs/Arquitectura/ADR-057 …:65-80`). **No fusionar.**
- `organizador` + `grupos`: co-cambio casi nulo → **no fusionar**. Pero la primera entrega se quedó corta: ADR-054 D1 hizo
  opcional al organizador humano (`docs/Arquitectura/ADR-054 …:85`), y **ADR-055 E5 (aceptada) va más lejos: "El organizador
  profesional no existe … Se quitan postulaciones, habilitación (básica y profesional), contrato, evaluación de desempeño y el
  rol `ORGANIZADOR`"** (`docs/Arquitectura/ADR-055 …:64`; ADR-054 `:15-17` lo registra: D6 deja de regir). La primera entrega
  citaba D6 como vigente: era un error. Con E5, la pregunta 98.7 sobre `organizador` (N2, 25 operaciones, 13 tablas) no es
  fusionarlo sino **retirarlo** o reducirlo a lo que sobreviva. HIPÓTESIS: el MVP no lo está retirando todavía (su diff sobre
  `servicios/organizador` es 1 test nuevo, `CU90CicloRolRealTest.java`). `DECISION_REQUIRED` (Pablo), punto 8 de la lista;
  condiciona dos correcciones: la lectura `publicidad → organizador.organizador` (H4.S5.M3) y la llamada
  `identidad → organizador` (hallazgo 4).

## Hallazgos que la división no resuelve, pero que la condicionan

1. **Lecturas de esquema ajeno (98.1.1):** `erp` → libro; `cumplimiento` → `nucleo_financiero.consumo_limite` y
   `cuenta_billetera` (`servicios/cumplimiento/.../LimiteRepositorio.java:84,116`); `publicidad` → `organizador.organizador`
   (`CU110AltaDeAnunciante.java:177`, `CreativaRepositorio.java:94`). Ningún `GRANT` las habilita (matriz §6). Mientras existan,
   ningún esquema puede salir a su propia base. **Aprobado por Pablo (H4.S5.M1–M3).** HIPÓTESIS sin ejecutar: bajo su propio
   rol fallan con `42501`.
2. **Eventos con consumidor y sin productor:** `aportes.periodo_recaudado` y `entregas.derecho_cedido` (matriz §5). La
   primera entrega omitió que el repo ya lo declara: el consumo de `entregas` está **APAGADO por omisión** "porque los
   productores no existen todavía y el método de desembolso es DECISION_REQUIRED"
   (`servicios/entregas/src/main/resources/application.yml:57-59`); en cambio `grupos` consume `derecho_cedido`
   **encendido** por omisión (`servicios/grupos/src/main/resources/application.yml:115-118`). **Resuelto por Pablo y el MVP**
   (PLAN H4.S5.M4–M5): `periodo_recaudado` es un **defecto** del ciclo central que corrige el MVP en su carril de
   `aportes` + `entregas`; `derecho_cedido` es **alcance retirado** (P-17.1) y el MVP retira el consumidor.
3. **ADR-040 incumplido:** declara `reputacion.recalculada` → `identidad` (`ADR-040 …:53`) y `restriccion.aplicada/levantada`
   → `identidad` (`:89-90`). En el código: `reputacion.recalculada` no existe; `garantia` sí publica
   **`garantia.restriccion_levantada`** (`CU27RestringirDeudor.java:146`) — la primera entrega decía que no existía — pero
   sin consumidor; `grupos` publica `grupos.sorteo_revelado` (`CU60Sortear.java:220`) sin consumidor, y `transparencia` pide el
   paquete del sorteo por HTTP a `grupos` (`PaquetePorHttp.java:25`), lo que ADR-040 §3 prohíbe (`:59-60`, "La ruta pública
   de verificación no llama a `grupos`"). Sigue pendiente de decisión: cumplir ADR-040 o enmendarlo.
4. **Niveles invertidos (ADR-037 §1, `:39` "el peor dependiente"):** `aportes`, `nucleo-financiero` e `identidad` (N1) llaman
   en sincrónico a `grupos` y `organizador` (N2); `grupos`, `garantia` y `organizador` (N2) llaman a
   `cumplimiento`/`transparencia` (N3). Ciclos `aportes⇄grupos`, `identidad⇄grupos`, `grupos⇄transparencia` (matriz §4). El
   MVP agrega otra arista `grupos → aportes` (`CuotasDelPeriodoPorHttp`). HIPÓTESIS: cadenas de 3+ saltos en un mismo pedido;
   lo confirma una traza.
5. **`identidad.borrador_onboarding`:** **no es deriva** (corrección F4): la emite `scripts/generar_ddl.py:1295`
   (`escribir_infra_borradores`) como infraestructura del servicio. Sigue en pie la observación para el dueño de `identidad`:
   guarda PII del alta a medio llenar y `monto_mensual_estimado` es `TEXT` (`scripts/generar_ddl.py:1284`). Si C1 se ejecuta,
   su destino es AMB-C3.
6. **Nuevo (ronda 2, F2) — el nivel de debida diligencia de la billetera no se actualiza nunca.** `nucleo-financiero` abre
   toda cuenta en `SIMPLIFICADA` (`AperturaDeBilleteras.java:118-126`); ningún código actualiza
   `cuenta_billetera.nivel_debida_diligencia` y nadie fuera de `cumplimiento` consume `cumplimiento.diligencia_elevada`,
   `diligencia_observada` ni `kyc_revisado` (HEAD y MVP). `cumplimiento` decide los topes leyendo esa columna
   (`servicios/cumplimiento/.../LimiteRepositorio.java:114-117`). **Consecuencia (HECHO estático; HIPÓTESIS en runtime): elevar la diligencia hoy no
   cambia los topes de la billetera** — una persona con diligencia ampliada sigue con los topes de `SIMPLIFICADA`, y una
   observada no baja. Riesgo de cumplimiento (topes regulatorios que no se aplican como se decidió) y de producto. Lo
   confirmaría un test de integración: elevar la diligencia y consultar el tope. No lo resuelve la división por sí sola: C1
   lo incluye como consumidor obligatorio, pero el defecto existe hoy, con o sin `kyc`. Punto 7 de la lista.

## Lista corta para aprobar (H4.S1.M3) — ordenada por valor / riesgo, con el estado al 2026-12-03

Ninguno de estos puntos se ejecuta sin la aprobación escrita de Pablo. La columna "Estado" sale del PLAN de
`pablo/plataforma/kong-capturas-microservicios` (H4.S1.M4, H4.S2–H4.S5); este lote no la decide.

| Orden | Qué | Tipo | Valor | Riesgo | Cuándo | Estado (Pablo) |
|---|---|---|---|---|---|---|
| 1 | Cortar las 3 lecturas de esquema ajeno (`erp`, `cumplimiento`, `publicidad`) por API o proyección por evento | Corrección de frontera | Alto (prerrequisito de 98.1 y del lote F) | Bajo | Ya (ninguno de los tres archivos está en el diff del MVP) | **Aprobado** — H4.S5.M1–M3 |
| 2 | Decidir niveles: subir `grupos` (y `organizador`) a N1, **o** sacar sus llamadas del camino N1 (admisibilidad del cobro por proyección; efecto de reclamos por evento, C6) | Decisión ADR-037 | Alto (disponibilidad del cobro) | Bajo (decidir) / Medio (ejecutar) | Decidir ya; ejecutar después del MVP | Pendiente |
| 3 | Consumidores huérfanos (`aportes.periodo_recaudado`, `entregas.derecho_cedido`) | Corrección de contrato | Alto (entrega automática) | Medio | — | **Transferido al MVP**: defecto (`periodo_recaudado`) y alcance retirado P-17.1 (`derecho_cedido`) — H4.S5.M4–M5 |
| 3b | Alinear código ↔ ADR-040 (paquete del sorteo por evento; `reputacion.recalculada`; `restriccion_*` con consumidor) | Corrección de contrato | Medio | Medio | Después del MVP | Pendiente: cumplir o enmendar ADR-040 |
| 4 | Mudar las tablas AML/listas/ROS de `auditoria` a `cumplimiento` (C2) | Mudanza sin servicio | Medio | Bajo (sin uso en código) | Después del merge de EJEC-7 | **Aprobado** — H4.S5.M6 |
| 5 | ~~Fijar el dueño del mercado de turnos (C3)~~ | — | — | — | — | **Sin objeto**: alcance retirado (P-17.1) |
| 6 | **Servicio nuevo `kyc`** (C1) | Servicio nuevo | Alto | **Alto** | Después del MVP y de 1 y 4 | **Aprobado** — H4.S3 |
| 7 | **Nuevo:** propagar el nivel de debida diligencia a la billetera (hallazgo 6): consumidor en `nucleo-financiero` de los eventos de diligencia, con test de integración "elevar → cambia el tope" | Defecto de contrato | **Alto** (topes regulatorios) | Medio (toca `nucleo-financiero`, dinero) | No esperar a `kyc`: el defecto existe hoy | **Pendiente** (`DECISION_REQUIRED`: arreglo propio o dentro de H4.S3) |
| 8 | **Nuevo:** qué queda de `organizador` tras ADR-055 E5 (retiro o reducción), antes de corregir sus lecturas y llamadas | Decisión de servicio | Medio | Medio | Antes de H4.S5.M3 | **Pendiente** (`DECISION_REQUIRED`) |
| — | C4 (`pagos`) | No conviene | — | — | — | **DESCARTADO** — H4.S2 |
| — | C5, C6, C7 (separar libro), C8, C9 y toda fusión | No conviene | — | — | — | Confirmar el "no" (H4.S4 descarta `reclamos`, contabilidad, sorteo y frameworks distintos) |

## Ambigüedades registradas (a confirmar con Pablo)

- **AMB-C1:** ¿existe o va a existir un equipo de cumplimiento separado? Si sí, C1 suma el criterio (d). Supuesto tomado: no.
- **AMB-C2:** el nombre `kyc` y el prefijo `/kyc` son propuesta; no se reservó nada (no es de este lote tocar `scripts/modelo.py`).
- **AMB-C3:** `borrador_onboarding` (datos de KYC del alta) ¿va a `kyc` o queda en `identidad`? Supuesto: se decide en el diseño de C1.
- **AMB-C4: resuelta** (PLAN H4.S5.M4–M5): `periodo_recaudado` es defecto (lo corrige el MVP); `derecho_cedido` es alcance retirado (P-17.1).
- **AMB-C5 (nueva):** el arreglo del hallazgo 6 (nivel de diligencia que no llega a la billetera) ¿va como corrección propia o dentro de H4.S3 (`kyc`)? Supuesto: corrección propia, porque el defecto existe sin `kyc`. A confirmar con Pablo.
- **AMB-C6 (nueva):** con ADR-055 E5, ¿se retira el servicio `organizador`? Supuesto: no se asume; se pregunta antes de H4.S5.M3. A confirmar con Pablo.

## No cubierto

- Nada se ejecutó en runtime (peldaño `DISCOVERED`): ni la carga de los servicios, ni las cadenas de llamadas, ni la falla
  `42501` supuesta en las lecturas ajenas.
- El co-cambio mide commits, no despliegues: "siempre se despliegan juntos" no se pudo medir (no hay historial de despliegues en el repo).
  Además el clon es **superficial** (corte del 2026-09-23 para código de servicios): el veredicto F ("ninguna fusión") se apoya
  en 372 commits truncados.
- Hallazgo 6 (nivel de diligencia): verificado solo estáticamente (búsquedas de `UPDATE` y de consumidores en HEAD y MVP). No se
  ejecutó un CU-02 para ver el tope antes y después.
- El diseño de C1 es un esbozo: no hay OpenAPI escrito, ni prueba de contrato, ni esquema de eventos registrado. Eso es H4.S2 (lote F),
  después de la aprobación.
- No se leyó el código de cada endpoint: los veredictos se apoyan en tablas, contratos, eventos, clientes HTTP, ADRs y co-cambio.
