# Matriz contextos × servicios — H4.S1.M1 (lote C)

- Fecha: 2026-12-03 · Rama: `claude/kong-c-inventario` (desde `origin/pablo/plataforma/kong-capturas-microservicios`)
- Solo lectura: no se tocó código. Todo lo de abajo sale de un **recolector reproducible**:
  `python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-recolector.py`
  (salida literal completa, con **cada endpoint** y cada evento con su `ruta:línea`, en
  [`evidencia/H4.S1.M1.txt`](../evidencia/H4.S1.M1.txt)).
- Convención: **HECHO** = verificado leyendo el repo, con ruta:línea. **HIPÓTESIS** = inferencia sin ejecutar; se
  dice qué la confirmaría. Nada de esta matriz se observó en tiempo de ejecución (peldaño `DISCOVERED`, regla 30).

## 0. Fuentes y cómo se cruzaron

| Dato | Fuente | Cómo |
|---|---|---|
| Tablas del modelo | `docs/entidades/*.puml` (15 módulos) | `scripts/modelo.py:602` `cargar()` + `esquema_de()` `scripts/modelo.py:185` (las mismas funciones que usa `generar_ddl.py`) |
| Infra inyectada por esquema | `scripts/modelo.py:157` `INFRA_MENSAJERIA` y `:167` `INFRA_ORQUESTADOR`; además la que emite `scripts/generar_ddl.py` en sus funciones `escribir_infra_*` (hoy solo `escribir_infra_borradores`, `:1295`) | `tablas_infra_de()` `scripts/modelo.py:177` + lectura del texto del generador (corrección ronda 2, F4) |
| Tablas aplicadas | `sql/**/*.sql` | `CREATE TABLE <esquema>.<tabla>`, excluyendo `PARTITION OF` |
| Dueño de una tabla | `aportaya { esquema.set(...) }` de cada `build.gradle.kts` + ADR-017 | el servicio cuyo jOOQ genera ese esquema (`servicios/aportes/build.gradle.kts:55`, igual en los 15) |
| Endpoints | `servicios/*/src/main/resources/openapi/*.yaml` | cada `paths.<ruta>.<verbo>` |
| Eventos producidos | literales `"<esquema>.<hecho>"` en `src/main/java` (misma regla que `scripts/listar_topicos.py:30`) | tema = `aportaya.<tipo>` |
| Eventos consumidos | `@KafkaListener(topics|topicPattern)` | — |
| Llamadas sincrónicas | clases `*PorHttp*` y su `${aportaya.servicios.<destino>}` | — |
| Nivel | `servicios/<s>/descriptor.yml` línea 9 (`nivel:`) contra el cuadro de `docs/Arquitectura/ADR-037 Alta disponibilidad y balanceo.md:43-45` | — |
| Casos de uso | tag `modulo/NN-…` del frontmatter de `docs/CasosDeUso/CU-*.md` (116 archivos) | — |

## 1. Conteo de tablas — DoD de H4.S1.M1

| esquema (dueño) | modelo `.puml` | infra inyectada | esperado | `sql/` |
|---|--:|--:|--:|--:|
| aportes | 20 | 4 | 24 | 24 |
| auditoria | 19 | 3 | 22 | 22 |
| catalogo *(sin servicio; ADR-029)* | 8 | 0 | 8 | 8 |
| comun *(bitácoras; `scripts/modelo.py:127`)* | 2 | 0 | 2 | 2 |
| cumplimiento | 45 | 3 | 48 | 48 |
| entregas | 16 | 4 | 20 | 20 |
| erp | 18 | 3 | 21 | 21 |
| garantia | 39 | 4 | 43 | 43 |
| grupos | 26 | 3 | 29 | 29 |
| identidad | 36 | 4 | 40 | 40 |
| inversiones | 14 | 3 | 17 | 17 |
| notificaciones | 16 | 3 | 19 | 19 |
| nucleo_financiero | 31 | 3 | 34 | 34 |
| organizador | 13 | 3 | 16 | 16 |
| publicidad | 14 | 3 | 17 | 17 |
| tarifas | 28 | 4 | 32 | 32 |
| transparencia | 18 | 3 | 21 | 21 |
| **TOTAL** | **363** | **50** | **413** | **413** |

**Resultado del DoD:** las 413 tablas esperadas (363 de dominio + 50 de infraestructura) tienen exactamente un dueño en
esta matriz y existen en `sql/`; las 413 de `sql/` tienen dueño. **Diferencias: ninguna** (recolector `exit=0`,
`evidencia/H4.S1.M1.txt`).

**Corrección de la ronda 2 (F4 del veredicto):** en la primera entrega `identidad.borrador_onboarding` figuraba como
"deriva modelo → sql". **No es deriva:** `scripts/generar_ddl.py:1295` (`escribir_infra_borradores`) la emite a propósito
— "Infraestructura del servicio, como la mensajeria: no es una entidad del modelo" (`:1297-1298`) — con sus columnas en
`BORRADOR_COLUMNAS` (`:1270`), y la invoca el flujo principal (`:715`). La diferencia 412 vs 413 era una omisión del
recolector, que contaba `modelo.INFRA_*` pero no la infraestructura del generador; ya la cuenta.

Lo que sigue siendo cierto de esa tabla (observación para el dueño de `identidad`, no deriva): guarda datos personales del
alta a medio llenar (`numero_documento`, `fecha_nacimiento`, origen de fondos; `scripts/generar_ddl.py:1271-1285`) y
`monto_mensual_estimado` es `TEXT` (`:1284`; el generador explica que el contrato `BorradorOnboarding` no fija longitud).
HIPÓTESIS: si ese valor se usa alguna vez como importe, `TEXT` sin moneda choca con 91.1.1/91.1.2; hoy es un dato
declarado del alta, no un importe del mayor.

Particiones excluidas del conteo (son almacenamiento de la tabla padre, `scripts/modelo.py:358` `PARTICIONADAS`):
`comun.bitacora_evento_desborde` (`sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql:34`), `comun.bitacora_evento_YYYYMM`
(`:42`), `comun.registro_acceso_datos_desborde` (`sql/10_tablas/09_auditoria_reportes/registro_acceso_datos.sql:23`) y
`comun.registro_acceso_datos_YYYYMM` (`:31`).

Única tabla que vive fuera de su módulo, y está declarada: el libro contable (`cuenta_contable`, `asiento_contable`,
`movimiento_contable`, `cierre_diario`) del módulo 03 vive en `nucleo_financiero` (`scripts/modelo.py:78` `LIBRO_CONTABLE`;
`docs/Arquitectura/ADR-014 Arquitectura de servicios.md:61-71`).

## 2. Matriz por servicio

Endpoints: **396 operaciones** OpenAPI en total; **ningún prefijo de ruta tiene dos dueños** y todos los prefijos usados
están dentro de los reservados en `scripts/modelo.py:199` `PREFIJOS` (evidencia §2a). La lista de cada operación con su
`ruta:línea` está en `evidencia/H4.S1.M1.txt`.

| Servicio | Nivel (descriptor) | Módulo · CU | Tablas dominio (usadas en `main` / total) | OpenAPI (versión · ops) | Eventos producidos | Consume (`@KafkaListener`) | HTTP saliente (`*PorHttp*`) |
|---|---|---|---|---|---|---|---|
| `identidad` | N1 | 01 · 7 | 16 / 36 | `identidad.yaml` 1.0.0 · **75** | 43 | — | `grupos`, `organizador` |
| `grupos` | N2 | 02 · 10 | 19 / 26 | `grupos.yaml` 1.0.0 · 44 | 24 | `entregas.derecho_cedido`, `tarifas.tarifa_congelada`, `organizador.habilitacion_revocada` | `organizador`, `tarifas`, `cumplimiento`, `aportes`, `transparencia`, `garantia`, `notificaciones`, `identidad` |
| `aportes` | N1 | 03 · 5 | 12 / 20 | `aportes.yaml` 1.1.0 · 17 | 10 | `nucleo_financiero.aporte_no_aplicado`, `grupos.grupo_iniciado` | `grupos` (×2) |
| `entregas` | N2 | 04 · 3 | 10 / 16 | `entregas.yaml` 2.2.0 · 21 | 9 | `aportes.periodo_recaudado`, `grupos.turnos_asignados` | `identidad` (×2), `aportes` |
| `notificaciones` | N2 | 05 · 4 | 14 / 16 | `notificaciones.yaml` 1.0.0 · 11 | 9 | — | — |
| `transparencia` | N3 | 06 · 7 | 18 / 18 | `transparencia.yaml` 1.0.0 · 21 | 17 | — | `grupos` (×2), `identidad` |
| `organizador` | N2 | 07 · 6 | 13 / 13 | `organizador.yaml` 1.0.0 · 25 | 20 | — | `cumplimiento` |
| `garantia` | N2 | 08 · 8 | 13 / 39 | `garantia.yaml` 1.3.0 · 20 | 11 | `nucleo_financiero.aporte_aplicado`, `nucleo_financiero.transaccion_reversada` | `cumplimiento`, `aportes` |
| `auditoria` | N3 | 09 · 6 | 12 / 19 | `auditoria.yaml` 1.0.0 · 22 | 6 | patrón `identidad.(usuario_interno\|rol\|asignacion_rol\|cuenta_servicio)_*`, patrón `*.indicador_calculado` | — |
| `nucleo-financiero` | N1 | 10 (+ libro de 03) · 11 | 27 / 31 | `nucleo-financiero.yaml` 1.5.0 · 32 | 37 | `aportes.aporte_cobrado`, `entregas.desembolso_acreditado`, `grupos.grupo_creado`, `identidad.usuario_registrado` | `tarifas`, `grupos`, `aportes` (×2) |
| `tarifas` | N1 | 11 · 8 | 20 / 28 | `tarifas.yaml` 1.0.0 · 18 | 14 | `grupos.grupo_creado` | — |
| `cumplimiento` | N3 | 12 · 18 | 35 / 45 | `cumplimiento.yaml` 1.0.0 · 29 | 35 | — | — |
| `erp` | N3 | 13 · 7 | 17 / 18 | `erp.yaml` 1.0.0 · 24 | 14 | — | — |
| `publicidad` | N3 | 14 · 5 | 8 / 14 | `publicidad.yaml` 1.0.0 · 17 | 13 | — | — |
| `inversiones` | N3 | 15 · 10 | 3 / 14 | `inversiones.yaml` 1.0.0 · 20 | 14 | — | `nucleo-financiero` |

Referencias: nivel en `servicios/<s>/descriptor.yml`, línea 9 (los 15). Consumidores: `servicios/aportes/.../consumo/ConsumidorDeAportesNoAplicadosKafka.java:44`,
`ConsumidorDeGrupoIniciadoKafka.java:50`; `servicios/entregas/.../consumo/ConsumidorDePeriodoRecaudadoKafka.java:39`,
`ConsumidorDeTurnosAsignadosKafka.java:36`; `servicios/garantia/.../consumo/ConsumidorDeAportesAplicadosKafka.java:45`,
`ConsumidorDeReversosKafka.java:38`; `servicios/grupos/.../consumo/ConsumidorDeCesionesKafka.java:46`,
`ConsumidorDePreciosCongeladosKafka.java:47`, `ConsumidorDeRevocacionesKafka.java:41`;
`servicios/nucleo-financiero/.../consumo/ConsumidorDeAportesKafka.java:52`, `ConsumidorDeAsientosKafka.java:45`,
`ConsumidorDeGruposKafka.java:34`, `ConsumidorDeUsuariosKafka.java:33`; `servicios/tarifas/.../consumo/ConsumidorDeGruposCreadosKafka.java:44`;
`servicios/auditoria/.../consumo/ConsumidorDeCambiosDeAccesoKafka.java:76`, `ConsumidorDeIndicadoresKafka.java:40`.
Clientes HTTP: ver §4.

Tablas de dominio **sin ninguna referencia en `src/main`** (HECHO estático; puede ser alcance futuro, no código muerto):
`garantia` 26 (incluye `sancion`, `apelacion_sancion`, `aval_participante`, `subrogacion`, `promesa_pago`), `identidad` 20
(incluye `apelacion_medida_cuenta`, `credencial_acceso`, `dispositivo`,
`consentimiento`, `reputacion_usuario`, `restriccion_usuario`), `inversiones` 11, `cumplimiento` 10, `aportes` 8 (incluye
`qr_cobro`, `orden_cobro`, `intento_pago`, `extracto_bancario`), `auditoria` 7 (incluye **todas** las de listas y ROS:
`lista_restrictiva_externa`, `coincidencia_lista`, `reporte_operacion_sospechosa`, `regla_cumplimiento`, `alerta_cumplimiento`),
`tarifas` 8 (incluye `lote_envio_sin`), `grupos` 7, `entregas` 6 (incluye `subasta_cupo`, `puja_subasta`, `oferta_turno`),
`publicidad` 6, `nucleo_financiero` 4, `notificaciones` 2, `erp` 1. Lista exacta en evidencia §2b.

## 3. Contextos acotados × servicios (dónde vive hoy cada contexto)

| Contexto | Dónde vive (tablas) | Observación | Tipo |
|---|---|---|---|
| Autenticación, sesión, roles, permisos | `identidad`: `usuario`, `sesion`, `factor_mfa`, `dispositivo`, `rol`, `permiso`, `asignacion_rol`, `cuenta_servicio`, `token_verificacion`… | Es el servicio con más cambios (139 de 372 commits con código `main`, `evidencia/H4.S1.M2-cocambio.py`; clon **superficial**: el 2026-09-23 es el corte del clon, no el primer commit) y más operaciones (75) | HECHO |
| **KYC / debida diligencia** | **partido**: `identidad` (`documento_identidad`, `verificacion_kyc`, `perfil_financiero`, `referencia_personal`; más `borrador_onboarding`, infraestructura de `generar_ddl.py`) y `cumplimiento` (`debida_diligencia`, `declaracion_pep`, `beneficiario_final`, `declaracion_origen_fondos`, `revision_periodica_kyc`, `expediente_cliente`, `calificacion_riesgo_cliente`) | El mismo cliente tiene su expediente de conocimiento en dos esquemas. El nivel que decide los topes (`nucleo_financiero.cuenta_billetera.nivel_debida_diligencia`) **no se actualiza nunca** después de la apertura (propuesta, hallazgo 6) | HECHO |
| **Listas, AML/LFT y ROS** | **partido**: `auditoria` (`lista_restrictiva_externa`, `coincidencia_lista`, `reporte_operacion_sospechosa`, `regla_cumplimiento`, `alerta_cumplimiento`, `solicitud_datos_personales`) y `cumplimiento` (`regla_monitoreo_lft`, `alerta_monitoreo_lft`, `caso_investigacion_lft`, `registro_operacion_relevante`, `reporte_regulatorio`) | Las tablas AML de `auditoria` no tienen uso en `main`; las de `cumplimiento` sí | HECHO |
| **Debido proceso / sanción** | **en tres servicios**: `identidad` (`politica_medida_cuenta`, `expediente_medida_cuenta`, `evidencia_…`, `historial_estado_…`, `apelacion_medida_cuenta`), `garantia` (`politica_sancion`, `matriz_sancion`, `sancion`, `apelacion_sancion`, `descargo_participante`, `lista_restriccion_interna`), `organizador` (`sancion_organizador`, `apelacion_sancion_org`) | Cada expediente tiene un sujeto distinto. En uso: `garantia.descargo_participante` (`servicios/garantia/.../ExpedienteRepositorio.java:188`) y `organizador.sancion_organizador`/`apelacion_sancion_org` (`DesempenoRepositorio.java:93,138,163`); el de `identidad` sin uso | HECHO |
| Reputación | `transparencia` (`puntaje_reputacion`, `evento_reputacion`, `modelo_scoring`…) + proyección `identidad.reputacion_usuario` | ADR-040 §2 (`docs/Arquitectura/ADR-040 …:50-54`) dice que la proyección se alimenta del evento `reputacion.recalculada`; ver §5 | HECHO |
| **Sorteo / orden de cobro** | **partido**: `grupos` (`turno`, `sorteo_turnos`, `snapshot_sorteo`, `solicitud_permuta`) y `entregas` (`turno_del_grupo`, `oferta_turno`, `cesion_derecho`, `subasta_cupo`, `puja_subasta`) | El mercado de turnos está en `entregas`: `oferta_turno`, `subasta_cupo`, `puja_subasta` sin uso en `main`; `cesion_derecho` solo se lee (`CesionRepositorio.java:22`). Es alcance retirado (P-17.1, según el PLAN H4.S5.M5) | HECHO |
| Cobro: pasarela, QR, webhooks | `aportes` (`proveedor_pago`, `orden_cobro`, `qr_cobro`, `intento_pago`, `pago`, `webhook_pasarela`) + `nucleo_financiero` (`orden_recarga`, `qr_transferencia`, `discrepancia_proveedor`) | ADR-058 RM-04 **pide** un ingreso común de webhooks en `plataforma/comun-web` (`docs/Arquitectura/ADR-058 …:78`), pero **no existe**: 0 archivos con "webhook" en `plataforma/comun-web` (HEAD, `origin/dev`, MVP). El webhook de la pasarela vive en `aportes` (`CU100RecibirWebhookPasarela.java`, `VerificadorDeFirmaWebhook.java`, `WebhookRepositorio.java`) — corrección F1 | HECHO |
| Conciliación bancaria | `aportes` (`extracto_bancario`, `movimiento_bancario`, `conciliacion`, `excepcion_conciliacion`) + `nucleo_financiero` (`conciliacion_custodia`, `descuadre_custodia`) | — | HECHO |
| **Disputas y reclamos** | **partido**: `aportes` (`disputa_pago`, `reembolso`) y `cumplimiento` (`punto_reclamo`, `reclamo_cliente`, `instancia_reclamo`) | `disputa_pago` **en uso** (`DisputaPagoRepositorio.java:18,42`, `CU19ReembolsarPago.java:258`). `garantia` y `organizador` consultan el efecto de un reclamo por HTTP a `cumplimiento` (§4) | HECHO |
| Libro contable (partida doble) | `nucleo_financiero` (excepción ADR-014) | `erp` lo lee directo (§6) | HECHO |
| Contabilidad de gestión (ERP) | `erp` | — | HECHO |
| Facturación electrónica SIN | `tarifas` (`datos_facturacion`, `lote_envio_sin`, `evento_significativo_sin`, `factura_electronica`, `nota_credito_debito`) | Vive en un servicio N1 | HECHO |
| Archivos | no es contexto de datos: biblioteca `plataforma/comun-archivos` (puerto `AlmacenDeArchivos`, `docs/Arquitectura/ADR-034 Almacenamiento de archivos.md:50-61`); ADR-034 declara "no hay tabla de objetos" (`:181`) | — | HECHO |
| Catálogo de parámetros | esquema `catalogo`, escrito por `cumplimiento`/`tarifas` (`scripts/modelo.py:101`), leído por todos (ADR-029) | — | HECHO |
| Comercio aliado («poder de compra») | decidido en ADR-057: módulo en `publicidad` + destino de entrega en `entregas`, **sin servicio nuevo** (`docs/Arquitectura/ADR-057 …:65-80`) | — | HECHO |

## 4. Dependencias sincrónicas y niveles (ADR-037 §1: "el nivel lo impone el peor dependiente")

| Origen (nivel) | → Destino (nivel) | Cliente | Rutas | ¿Inversión de nivel? |
|---|---|---|---|---|
| `aportes` (N1) | `grupos` (N2) | `servicios/aportes/.../clientes/HechosDeGruposPorHttp.java:23`, `CalendarioDelPeriodoPorHttp.java:33` | `/grupos/obligaciones/admisibilidad`, `/grupos/periodos/…/calendario-de-aportes` | **Sí** |
| `nucleo-financiero` (N1) | `grupos` (N2), `aportes` (N1) | `servicios/nucleo-financiero/.../clientes/HechosPorHttp.java:42`, `RecaudoDelDiaPorHttp.java:26` | `/grupos/participantes/…`, `/aportes/participantes/…/estado`, `/aportes/recaudo-diario` | **Sí** (→ grupos) |
| `nucleo-financiero` (N1) | `tarifas` (N1) | `servicios/nucleo-financiero/.../infraestructura/CotizadorPorHttp.java:60` | `/comisiones/cotizaciones` | no |
| `identidad` (N1) | `grupos` (N2), `organizador` (N2) | `servicios/identidad/.../clientes/GruposPorHttp.java:23`, `OrganizadorPorHttp.java:23` | `/grupos/…/comparte`, `/organizadores/yo/habilitacion-basica` | **Sí** |
| `grupos` (N2) | 8 servicios: `organizador`, `tarifas`, `cumplimiento` (N3), `aportes`, `transparencia` (N3), `garantia`, `notificaciones`, `identidad` | `servicios/grupos/.../clientes/HechosPorHttp.java:46-53` (+ `EtapasPorHttp`, `PersonasPorHttp`, `TokensDeInvitacionPorHttp`, `PrimerAportePorHttp.java:32`) | ver evidencia | **Sí** (→ N3) |
| `entregas` (N2) | `identidad` (N1), `aportes` (N1) | `servicios/entregas/.../infraestructura/TitularPorHttp.java:45`, `MedidaDeCuentaPorHttp.java:33`, `servicios/entregas/.../infraestructura/RecaudoPorHttp.java:38` | `/usuarios/{id}/titularidad/verificacion`, `/identidad/participantes/{id}/medida-vigente`, `/aportes/periodos/{id}/recaudo` | no |
| `garantia` (N2) | `cumplimiento` (N3), `aportes` (N1) | `servicios/garantia/.../infraestructura/EfectoDeReclamosPorHttp.java:33`, `servicios/garantia/.../infraestructura/RecaudoPorHttp.java:36` | `/reclamos/usuarios/…/efecto`, `/aportes/periodos/{id}/recaudo` | **Sí** (→ N3) |
| `organizador` (N2) | `cumplimiento` (N3) | `servicios/organizador/.../infraestructura/EfectoDeReclamosPorHttp.java:32` | `/reclamos/usuarios/…/efecto` | **Sí** (→ N3) |
| `transparencia` (N3) | `grupos`, `identidad` | `servicios/transparencia/.../clientes/PaquetePorHttp.java:25`, `servicios/transparencia/.../clientes/GruposPorHttp.java:22`, `IdentidadPorHttp.java:27` | `/grupos/sorteos/…/paquete`, `/usuarios/…/kyc` | no |
| `inversiones` (N3) | `nucleo-financiero` (N1) | `servicios/inversiones/.../clientes/LibroPorHttp.java:79` | `/billetera/inversiones/…`, `/billetera/retenciones` | no |

**Ciclos sincrónicos (HECHO: existen clientes en ambos sentidos):** `aportes ⇄ grupos`, `identidad ⇄ grupos`,
`grupos ⇄ transparencia`. **HIPÓTESIS:** si alguno de esos pares se llama dentro de la misma petición de usuario, hay una
cadena de 3+ saltos (98.2.5). Se confirmaría con una traza con `correlationId` (lote D, H5).

**HIPÓTESIS sobre los niveles:** `grupos` y `organizador` están declarados N2, pero tienen dependientes N1 sincrónicos;
por ADR-037 §1 deberían ser N1, **salvo** que esas llamadas estén fuera del camino de cobro. `aportes` llama a
`/grupos/obligaciones/admisibilidad` dentro del cobro (`HechosDeGruposPorHttp.java` Javadoc: "Si grupos no contesta, vacío:
para dinero eso se rechaza"), así que en ese caso **es** camino de dinero. Quien lo confirma: el dueño de ADR-037.

## 5. Eventos: contrato declarado vs implementado

- **276 tipos de evento producidos; 46 tienen al menos un consumidor** en `servicios/` (evidencia §2a). El resto alimenta a
  nadie todavía (HECHO estático; puede ser alcance futuro).
- **Consumidores sin productor (HECHO estático, se buscó con `grep`, evidencia al final):**
  - `entregas` escucha `aportaya.aportes.periodo_recaudado` (`servicios/entregas/.../consumo/ConsumidorDePeriodoRecaudadoKafka.java:40`)
    para la **entrega automática** (`EntregaAutomatica.java:19`), pero **`aportes` no publica ese evento** (ni en esta rama ni en
    `nice-mayer`). El repo ya lo declara: el consumo está **APAGADO por omisión** porque "los productores no existen todavia"
    (`servicios/entregas/src/main/resources/application.yml:57-59`). Según el PLAN (H4.S5.M4) es un **defecto** que corrige el MVP.
  - `grupos` escucha `aportaya.entregas.derecho_cedido` (`servicios/grupos/.../consumo/ConsumidorDeCesionesKafka.java:46`), pero
    `entregas` no lo publica (`cesion_derecho` solo se lee, `CesionRepositorio.java:22`; nadie la escribe en `main`). Este consumidor está **encendido** por omisión
    (`servicios/grupos/src/main/resources/application.yml:115-118`). Según el PLAN (H4.S5.M5) es alcance retirado (P-17.1) y el
    MVP lo retira.
- **ADR-040 declara eventos que el código no cumple:** `reputacion.recalculada` → `identidad` (`ADR-040 …:50-54`) no existe;
  `restriccion.aplicada/levantada` → `identidad` (`:86-95`): `garantia` publica **`garantia.restriccion_levantada`**
  (`servicios/garantia/.../aplicacion/CU27RestringirDeudor.java:146`) sin consumidor — la primera entrega decía que no existía
  (corrección de la ronda 2) —; y `sorteo.revelado` → `transparencia` (`:56-60`). Hoy `grupos`
  publica `grupos.sorteo_revelado` (`servicios/grupos/.../aplicacion/CU60Sortear.java:220`) **sin consumidor**, y
  `transparencia` pide el paquete **por HTTP** a `grupos` (`servicios/transparencia/.../clientes/PaquetePorHttp.java:14-25`), lo
  que ADR-040 §3 prohíbe explícitamente ("La ruta pública de verificación no llama a `grupos`").

## 6. Accesos a esquema ajeno (regla 98.1.1)

Permitidos y declarados: lectura de `catalogo` (ADR-029) y `INSERT` en `comun` (`scripts/modelo.py:127`) por todos;
`SELECT` de `comun.bitacora_evento` por `auditoria` (`scripts/modelo.py:138`).

**No declarados (HECHO en el código):**

| Servicio | Lee | Dónde |
|---|---|---|
| `erp` | `nucleo_financiero.asiento_contable`, `movimiento_contable`, `cuenta_contable` | `servicios/erp/.../infraestructura/PeriodoRepositorio.java:162-163`, `PresupuestoRepositorio.java:134-136,193` (el propio comentario en `PeriodoRepositorio.java:158-161` reconoce que "cerrarlo bien pide una vista materializada… alimentada por eventos") |
| `cumplimiento` | `nucleo_financiero.consumo_limite`, `nucleo_financiero.cuenta_billetera` | `servicios/cumplimiento/.../infraestructura/LimiteRepositorio.java:84,116` |
| `publicidad` | `organizador.organizador` | `servicios/publicidad/.../aplicacion/CU110AltaDeAnunciante.java:177`, `.../infraestructura/CreativaRepositorio.java:94` |

`sql/00_base/03_permisos.sql` **no** da `SELECT` sobre `nucleo_financiero` ni `organizador` a `svc_erp`, `svc_cumplimiento` ni
`svc_publicidad` (grep sin resultado, evidencia). **HIPÓTESIS:** bajo su propio rol esas consultas fallan con `42501`; se
confirmaría ejecutándolas en TEST. Sea cual sea el resultado, violan 98.1.1.

## 7. Qué agrega el MVP en curso (`origin/claude/nice-mayer-29szbv`, recolector corrido sobre esa rama)

Re-corrido en la ronda 2 sobre `85c3d8e1f` (antes `0709782d3`), anexo de `evidencia/H4.S1.M1.txt` generado por
`evidencia/H4.S1.M1-generar.sh`: 399 operaciones (+3) y 281 tipos de evento (+5), de los que 48 tienen consumidor; mismo
conteo de tablas (413/413) y la misma lista de consumidos sin productor. Las filas de abajo coinciden con ese anexo.

| Servicio | Agrega | Choque con una división |
|---|---|---|
| `aportes` | OpenAPI 1.1.0 → **1.2.0** (+3 ops: `consultarMiObligacion`, `listarMisObligacionesAbiertas`, `consultarCuotasDelPeriodo`); evento `aportes.aporte_revertido`; consumidores `grupos.periodo_abierto` y `nucleo_financiero.transaccion_reversada` | Alto: toca cobro, reversa y compensación |
| `grupos` | OpenAPI 1.1.0; evento `grupos.periodo_abierto`; cliente nuevo `CuotasDelPeriodoPorHttp` → `aportes` (refuerza el ciclo `aportes ⇄ grupos`) | Medio |
| `identidad` | OpenAPI **1.2.0** (step-up v2); evento `identidad.usuario_interno_step_up_emitido`; 82 archivos tocados | **Alto**: es el servicio más tocado por el MVP |
| `notificaciones` | consumidor de `identidad.aviso_de_acceso_solicitado`; evento `notificaciones.aviso_de_acceso` | Bajo |
| `nucleo-financiero` | OpenAPI 1.6.0 | Medio |
| `garantia` | OpenAPI 1.3.1 | Bajo |
| Esquema | **ninguna tabla nueva** (mismo conteo 412/413); modifica `.puml` 02, 03, 04, 06, 08, 11, 12 y `scripts/modelo.py` | Cualquier mudanza de tablas debe esperar al merge |

## 8. No cubierto

- El clon es **superficial** (`git rev-parse --is-shallow-repository` → `true`): las métricas de co-cambio están truncadas.

- Nada se ejecutó en runtime: ni las consultas a esquema ajeno, ni las cadenas de llamadas, ni los eventos huérfanos.
- El recolector lee eventos por literal; un tipo de evento armado en tiempo de ejecución (fuera de `indicador_calculado`, que sí
  se contempla) no aparece. Por eso los "sin productor" son HECHO **estático**.
- No se contrastó cada endpoint contra su CU uno a uno: se contrastó la **cantidad de CU por módulo** (tag) y que cada
  operación tenga dueño por prefijo. El cruce endpoint ↔ CU lo hace `scripts/inventario_endpoints.py` y no se corrió acá
  (genera un archivo fuera del lote).
- `docs/Modelos/` es la bóveda generada desde los `.puml` (`docs/entidades/README.md`); se tomó el `.puml` como fuente y no
  se recontó la bóveda.
- Clientes HTTP que no siguen el sufijo `*PorHttp*` (si los hay) no están en §4.
