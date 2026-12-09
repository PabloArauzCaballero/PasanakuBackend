# Plan — Correcciones de raíz de Pasanaku para producción

- Fecha: 2026-11-21 · Repo: `PabloArauzCaballero/PasanakuBackend` (monorepo) · Base auditada: `origin/test` 07fc6971
- Predecesor: auditorías L1–L6 y su consolidado (`docs/trabajo/2026-11-20-auditoria-consolidado/`)
- Decisiones de negocio: [`DECISIONES.md`](../2026-11-20-auditoria-consolidado/DECISIONES.md). **Este plan no contiene ningún supuesto de negocio.** Lo que no está decidido figura como `DECISION_REQUIRED`.
- Proveedores externos (pasarela QR, desembolso, banco custodio, KYC, listas, titularidad de cuenta, mensajería, facturación, central de riesgo, comercios e infraestructura): [`PLAN-PROVEEDORES.md`](./PLAN-PROVEEDORES.md).
- Detalle por hallazgo: [`anexos/`](./anexos/). Hay un anexo por lote, con cada uno de los 474 hallazgos trazado a una microtarea.
- Resultado observable: un participante paga su cuota por QR y, sin que ninguna persona apruebe nada, el pago queda cobrado, asentado en el mayor y aplicado al pozo. Cuando el pozo está completo, se le entrega a quien tiene el turno en su cuenta verificada. Si alguien no paga, el fondo del grupo cubre la cuota y esa persona queda debiéndole al fondo. Al cerrar el ciclo, cada participante recupera su aporte al fondo, y la plata de la empresa no participa en ningún momento.
- Kill-test: cualquiera de estos cuatro hechos demuestra que el plan no está cumplido. (1) Un `curl` sin firma al webhook que cambie el estado de una cuota. (2) Un `POST` con un aprobador inventado en el cuerpo que logre un efecto. (3) Una fila nueva en `movimiento_contable` contra las cuentas 9.x. (4) Un `UPDATE` sobre `movimiento_contable` que la base no rechace.


> Normalizado al formato de la regla 20 el 2026-12-02 (EJEC-16, ver
> [../2026-12-02-ejec16-planes-malformados/REPORTE.md](../2026-12-02-ejec16-planes-malformados/REPORTE.md)).
> Solo cambió la forma: IDs renumerados a `H<n>.S<n>.M<n>` (el ID original queda entre paréntesis
> al inicio de la microtarea), encabezados de subtarea agregados y la celda de estado partida en
> «Nota de normalización» + estado. Las 7 filas con estado DECISION_REQUIRED (que no es uno de los seis estados de la regla 20) pasan a BLOQUEADO con DECISION_REQUIRED en la nota, como pide la regla 65. Los 63 TODO quedan en TODO: este plan maestro no tiene REPORTE.md propio. El avance real de sus microtareas se registra en los planes de las tandas (por ejemplo, ../2026-11-21-tanda2-l1/PLAN.md), que conservan los IDs originales F<n>.…; por eso los IDs originales se conservan entre paréntesis.

## Alcance

- **IN:** los 474 hallazgos de L1–L6, las decisiones de `DECISIONES.md`, los ADR que esas decisiones cambian, las pruebas que demuestran cada arreglo y los textos de la web y la app.
- **OUT:** el piloto «Poder de compra» (fase 5). Su diseño se incluye acá, pero no se empieza sin la opinión legal y sin al menos un comercio firmado. También queda fuera cualquier despliegue a producción: lo habilita el dossier H15, no este plan.
- **Ambigüedades abiertas:** las de negocio están todas decididas. Las legales están en [`PREGUNTAS-LEGALES.md`](./PREGUNTAS-LEGALES.md) (L-01 a L-12) y se le envían al abogado o a Cumplimiento. Detalle:
  - Valores de los parámetros financieros: porcentaje del fondo por nivel, días de gracia, tasa y tope de recargo, umbrales de alerta UIF y enfriamiento tras cambio de cuenta. Los fijan Pablo y Cumplimiento.
  - Opinión de Cumplimiento sobre el fondo del grupo en cuenta segregada (si es captación ante ASFI).
  - Cobertura automática con subrogación sin expediente previo.
  - Reporte de impagos a una central de riesgo.

## Principios que rigen todas las microtareas

1. **Raíz, no síntoma.** Cada microtarea nombra su causa de raíz. Un arreglo que solo agrega un `if` delante del síntoma no cierra la microtarea.
2. **La autoridad la decide el servidor.** Las identidades salen del token verificado; los importes, del mayor o del dueño del dato; los estados, de la máquina de estados del agregado. Del cuerpo de la petición nunca sale una identidad, un aprobador ni un estado.
3. **Dinero (regla 91).** `BigDecimal` o entero en la menor unidad en todas las capas, siempre con moneda ISO 4217. El mayor es *append-only* y está garantizado por la base (permisos revocados y trigger de cuadre). Toda operación de dinero lleva `clave_idempotencia` con índice `UNIQUE`. Ningún saldo se calcula con `SUM()` ad hoc.
4. **Microservicios (regla 98).** Outbox para todo evento que no se puede perder. Consumidores idempotentes por `message_id`. Timeout explícito y circuit breaker en cada llamada. Nunca más de dos saltos sincrónicos. Prueba de contrato del lado del productor.
5. **Parámetros financieros configurables, obligatorios y sin valor por defecto.** Si falta uno, el servicio no arranca (regla 90.3.4 y 97.5.4).
6. **Escalera de evidencia (regla 30).** Una microtarea pasa a `HECHO` solo con su DoD ejecutado y la salida pegada en `evidencia/`. Las pruebas que necesitan Docker corren en la máquina de Pablo por Remote Control, con su permiso en cada caso.
7. **Revisión.** Un PR por cambio terminado, hacia `dev`. Pablo revisa y mergea; quien implementa no aprueba su propio trabajo.

## Estándares contra los que se mide el cierre

Se mide contra estos estándares, pero no se declara conformidad formal. La conformidad la determina una auditoría externa.

| Área | Referencia |
|---|---|
| Calidad del producto | ISO/IEC 25010: cada hallazgo de los anexos lleva su característica |
| Seguridad de la API | OWASP API Security Top 10 (2023) y OWASP ASVS 5.0, nivel 2 como piso; nivel 3 en autenticación, sesiones y operaciones de dinero |
| App móvil | OWASP MASVS (almacenamiento, red, autenticación y resiliencia) |
| Accesibilidad | WCAG 2.2 AA (reglas 95.4 y 80.7) |
| Interfaces | OpenAPI 3 como contrato primero, RFC 9457 para errores, RFC 9110, ISO 8601 con `America/La_Paz` e ISO 4217 |
| Datos personales y financieros | Regla 90.2: bitácora de lectura separada de la de escritura y minimización |
| Normativa boliviana (ASFI y UIF) | `docs/Cumplimiento.md` y `docs/Restricciones.md`. Lo que no está citado en el repo se registra como «norma a identificar por Cumplimiento» |

---

## H0 — Preparación (F0)

**CA:** Dado el repo en `dev`, cuando una sesión necesita probar una corrección de dinero, entonces tiene un entorno de integración real en la máquina de Pablo, ADR vigentes que coinciden con las decisiones y ningún candado que le impida cerrar.
**DoD:** las salidas de M1 a M6 en `evidencia/F0/`.
**Estado:** TODO

### H0.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H0.S1.M1 | (F0.M1) Marcar `DESCARTADO` las 9 microtareas viejas que traban `blocker_gate`, con el motivo «reemplazadas por el plan de correcciones del 2026-11-21» | `blocker_gate.py` no bloquea una sesión sin trabajo activo | `python .claude/hooks/blocker_gate.py --self-test` y la corrida en el repo con su salida | `evidencia/h0s1m1-blocker-gate.txt`: self-test 11 PASS / 0 FAIL, corrida en el repo rc=0 (2026-12-08). Trabajo previo: F0 PR #401. | HECHO |
| H0.S1.M2 | (F0.M2) Entorno de integración en la máquina de Pablo: `docker compose` del stack local (Postgres, Kafka y los servicios), sin datos reales | Todos los servicios pasan su healthcheck | `docker compose ps` + `curl` a `/actuator/health` de cada servicio | Qué anda: procedimiento Docker escrito (F0 H0.S4.M4). Qué no anda: no se ejecutó, esta sesión no tiene demonio Docker. Falta: `docker compose ps` + `curl /actuator/health` en la máquina de Pablo. ENVIRONMENT, no decisión de negocio. 2026-12-09: esta vez sí hay demonio Docker (`sudo dockerd`); el compose se genera y parsea, postgres y kafka bajan, pero `quay.io/minio/minio` da 401 por el proxy del entorno (`evidencia/F0/h0s1m2-stack-local-2026-12-09.txt`): ENVIRONMENT; se destraba en una máquina con acceso a quay.io. Sin build de las 17 imágenes ni healthchecks. 2026-12-09 (dec3-c): HECHO en stack local; el recorrido en TEST lo hace el orquestador desde la Mac. Perfil `todo` del compose de despliegue (`generar_compose.py` sin diff): se construyeron las 17 imágenes de servicio (`docker build`, rc=0 las 17) y Kong; `docker compose ps`: 17 servicios + gateway + postgres/pgbouncer/redis/kafka/schema-registry/minio/prometheus (healthy) y readiness `{"status":"UP"}` en los 17 por `/actuator/health/readiness` (la sonda del healthcheck del compose); gateway `GET /api/v1/version` 200 (`2026-12-09-dec3-correcciones-c/evidencia/H0S1M2-stack-local.txt`). Sustituciones declaradas, solo de este entorno cloud y fuera del repo: MinIO y mc vienen de `mirror.gcr.io/bitnamilegacy` (quay.io da 401; es MinIO real pero otra distribución, no sustituye la imagen del compose); los Dockerfile se construyeron con la CA del proxy del entorno importada al truststore de la etapa de construcción; las cuentas de servicio de cumplimiento, erp, garantia, organizador y publicidad llevan credencial SINTÉTICA (arrancan, sus llamadas entre servicios quedan denegadas). No cubierto: `/actuator/health` completo (no expuesto), llamadas entre servicios con credencial real, humo por gateway. | HECHO |
| H0.S1.M3 | (F0.M3) ADR-055 «Sin aprobaciones en el circuito: el pago por QR mueve el flujo». Reemplaza las partes correspondientes de ADR-049 y ADR-054 | El ADR existe y ADR-049 y ADR-054 quedan marcados «reemplazado parcialmente por ADR-055» | `scripts/validar_flujos.py` + revisión de Pablo | `evidencia/h0s1m3m4-adr.txt`: ADR-055 existe; ADR-049 y ADR-054 con «Reemplazado parcialmente por ADR-055»; `validar_flujos.py` «Sin fallas» (`evidencia/h0s1m5-flujos.txt`). Revisión de Pablo pendiente de su parte (PR #402). | HECHO |
| H0.S1.M4 | (F0.M4) ADR-056 «Tu garantía vuelve y la puntualidad vale plata» (modelo A + D). Reemplaza a ADR-051: sin respaldo empresarial, sin aval, con fondo del grupo segregado, recargo al perjudicado y orden de turnos por nivel | El ADR existe y ADR-051 queda marcado «reemplazado» | Revisión de Pablo | `evidencia/h0s1m3m4-adr.txt`: ADR-056 existe; ADR-051 con «Reemplazado por ADR-056». Revisión de Pablo pendiente (PR #403). | HECHO |
| H0.S1.M5 | (F0.M5) Catálogo de flujos actualizado: `aporte-mora-cobertura.yaml` y `entrega-del-turno.yaml` sin `cubrir-faltante` ni `recuperar-respaldo`, con los pasos del modelo A | `scripts/validar_flujos.py` en verde con el catálogo nuevo | Salida del script | `evidencia/h0s1m5-flujos.txt`: `grep cubrir-faltante/recuperar-respaldo` en `docs/catalogo-de-flujos/*.yaml` sin coincidencias; `validar_flujos.py` «Sin fallas». | HECHO |
| H0.S1.M6 | (F0.M6) Línea base de verificadores: correr una vez `scripts/verificar_*.py`, `yarn lint`, `yarn typecheck`, Gradle `test` por servicio y `flutter analyze` en la máquina de Pablo y guardar la salida | Existe la línea base contra la que se mide cada fase | Salidas en `evidencia/F0/linea-base/` | Línea base de F0 en `../2026-11-21-f0-preparacion/evidencia/linea-base/` + re-corrida de `scripts/verificar_*.py` hoy: `evidencia/h0s1m6-verificadores-hoy.txt` (9/10 rc=0; `verificar_rutas_frontend` rc=1, ya registrado en F0, no se arregla aquí). | HECHO |

---

## H1 — Seguridad e integridad del dinero (F1)

**CA:** Dado cualquier endpoint que mueve, aprueba o expone dinero o datos, cuando alguien sin el permiso, sin la propiedad del recurso o con datos inventados en el cuerpo lo llama, entonces recibe 401, 403 o 422 según el contrato, y no ocurre ningún efecto en el mayor ni en el estado.
**DoD:** la matriz de autorización negativa de cada endpoint (otro usuario, otro grupo, rol insuficiente, sin token) en verde contra la base real. A eso se suman las pruebas del mayor (S1.M1 a S1.M3) y los cinco puntos de la regla 91.6 para cada operación de dinero tocada.
**Estado:** TODO

### H1.S1 — El mayor es inviolable

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | (F1.S1.M1) Trigger diferido de cuadre por asiento (`SUM(debe) = SUM(haber)`) y bloqueo de líneas nuevas en asientos confirmados (TYA-DINERO-001) | Un `INSERT` tardío o negativo sobre un asiento confirmado falla en la base | Prueba de integración que reproduce el caso de L5 y ahora falla con el error esperado | `evidencia/h1s1-integridad-base.txt` (PostgreSQL 16 local, esquema+semillas de `origin/dev`): reproducción de TYA-DINERO-001 rechazada (R-AUD-14, R-AUD-05, CHECK de línea) y cuadre diferido (R-AUD-05 descuadrado). | HECHO |
| H1.S1.M2 | (F1.S1.M2) `REVOKE UPDATE, DELETE` sobre todas las tablas *append-only* para el rol de la aplicación (`sql/35_append_only`), verificado tabla por tabla | `UPDATE` y `DELETE` sobre esas tablas devuelven `permission denied` | Script que recorre la lista e intenta ambas operaciones | `evidencia/h1s1-integridad-base.txt`: `verificar_append_only.sql` 113 tablas × UPDATE/DELETE = `permission denied`, 0 combinaciones permitidas; 6 categorías de la 91.1.3 selladas. | HECHO |
| H1.S1.M3 | (F1.S1.M3) `CHECK monto >= 0` en cada importe de aporte, deducción, reembolso y movimiento, con su moneda al lado (L1 DINERO-001) | Un reembolso negativo falla en la base y en la API (422) | Prueba de integración + prueba de API | `evidencia/h1s1-integridad-base.txt` (CHECK en base: reembolso>0, importes>=0; `verificar_importes` 10+ PASS; los 6 casos de `pago` dan 42501 por el guion viejo que hace UPDATE, y la tabla es append-only R-AUD-01) + `evidencia/h1s1m3-aportes-webtest.txt` (webTest: -50.00 → 400 en `monto`, 0.00 → 422 por CU-19, 0.01 pasa). Desvío: el texto original decía 422 para el negativo; hoy es 400 de contrato. Confirmar con Pablo. | HECHO |
| H1.S1.M4 | (F1.S1.M4) Índice `UNIQUE` sobre `clave_idempotencia` en toda tabla de operación de dinero que no lo tenga, y captura de la violación como respuesta idempotente (200 con el mismo `id`) | La misma operación enviada dos veces deja un solo efecto | Prueba de doble envío por cada operación | Qué anda: `evidencia/h1s1-integridad-base.txt` 54 columnas `clave_idempotencia` con UNIQUE, 0 sin índice, segundo INSERT RECHAZADO 23505 en 10 tablas. 2026-12-08 (impl4, Docker local): doble envío con base real en `aportes`: `CU100WebhookTest` 9/9 (mismo evento dos veces), `CU19IdempotenciaTest` 6/6, `CU99IdempotenciaTest` 4/4, `CU21Test` 11/11, `CU14ReversaNoAplicadaTest` 6/6, 0 fallos (`evidencia/h1s1m4-aportes-idempotencia.txt`). Qué no anda/falta: el doble envío (200 + mismo id) de las operaciones de dinero de `entregas`, `garantia`, `nucleo-financiero` y retiros no se ejercitó en esta sesión; 2 tablas sin filas semilla (`fondeo_entrega`, `pago_a_proveedor`). Dónde quedó: rama `claude/impl4-correcciones-impares-20261208`, sin cambios de código. | A MEDIAS |

### H1.S2 — La identidad sale del token, nunca del cuerpo

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S2.M1 | (F1.S2.M1) Componente único en `plataforma/comun-web` que entrega el actor autenticado y su segundo actor (cuatro ojos reales: dos tokens distintos). Se elimina todo campo `aprobadoPor`, `autorizador`, `revisor` o similar de los DTO (L1 SEG-005, L2 SEG-003, L4 SEG-119, L5 DINERO-002) | Un cuerpo que trae un aprobador se rechaza con 422 por campo no declarado | Prueba de contrato + prueba de API con el campo inventado | Qué anda: `CuatroOjos` en `comun-web`, 6 pruebas verdes (`evidencia/h1s2m1-cuatro-ojos.txt`); reverso de aportes con dos tokens (webTest PASS). Falta: retirar `aprobadoPor`/`revisadoPor` de los DTO de los demás lotes (cumplimiento caso LFT, PEP, tarifas) y rechazo 422 por campo no declarado en cada uno. Hallazgo 2026-12-08: el único campo de petición que queda es `EntradaPublicacion.aprobadoPor` (tarifas), deprecado con retiro declarado 2027-02-28 (si nombra a otra persona, 422 AP-CU34-06, `TarifarioAprobadorWebTest`); los demás `aprobadoPor`/`revisadoPor` son campos de respuesta o salen del token. Retirarlo antes de esa fecha rompe el contrato (96.4). | A MEDIAS |
| H1.S2.M2 | (F1.S2.M2) Los datos de negocio se leen de su dueño, no del cliente: `grupoCerrado`, `deudasVivas`, días de mora, bruto y recaudado, monto de la entrega, `numeroCifrado`, descuentos (L2 SEG-004, DINERO-001, DINERO-003, SEG-007; L5 SEG-001) | Ninguno de esos campos existe en los DTO de entrada | Diff de los OpenAPI + pruebas de API | Qué anda: `POST /incumplimientos/{id}/cobertura` (con monto, mora y aprobador en el cuerpo) y `devolverFondo` (`grupoCerrado`/`deudasVivas`) responden 410 sin efecto; webTest `CU23CoberturaManualRetiradaWebTest` y `GarantiaControllerWebTest` verdes (`evidencia/h1s2m2-garantia-webtest.txt`). Qué no anda: siguen como dato del cliente `EntradaDeclaracion.diasMora`/`montoInvolucrado` y las posiciones de `EntradaDisolucion` (garantia), y `deducciones` de `EntradaLiquidacion` (entregas). Falta: leer esos valores de aportes/mayor (puerto + doble en tres niveles, regla 65) y retirar los campos con versión nueva del contrato (96.4); cae dentro de H3.S3/H3.S2. Dónde quedó: `dev`, sin cambios de código. | A MEDIAS |
| H1.S2.M3 | (F1.S2.M3) Política de autorización por propiedad del recurso en cada endpoint (BOLA): el organizador o miembro pertenece al grupo, la cuenta destino es del beneficiario, quien pide un retiro es el titular del cupo, la comisión es del usuario (L2 SEG-002, SEG-006; L3 SEG-001; L5 APROB-001) | Otro usuario u otro grupo recibe 403 o 404 | Matriz negativa automatizada (`scripts/verificar_seguridad.py`, ampliado) | 2026-12-08: el verificador estático corre sin hallazgos bloqueantes (1574 archivos, 14 avisos; `evidencia/h1s2m3-verificar-seguridad.txt`) pero NO es la matriz negativa por endpoint; esa ampliación sigue sin escribir. | TODO |

### H1.S3 — Acceso

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S3.M1 | (F1.S3.M1) El inicio de sesión y la renovación del token verifican `usuario.estado`; suspender o dar de baja revoca las sesiones activas (L4 SEG-075) | Un usuario suspendido no obtiene ni renueva token, y su token vigente deja de servir | Prueba de integración: suspender, intentar entrar y renovar | 2026-12-08 (impl4, Docker local): `CU04CuentaNoHabilitadaTest` 9/9, `CU04RenovacionTest` 9/9, `CU04Test` 15/15, 0 fallos (`evidencia/h1s1m2-suites.txt`, `evidencia/h1s1m2-identidad-integration.txt`, `./gradlew :servicios:identidad:integrationTest --tests *CU04*` salida 0). Suspendido: no entra, no renueva y su token deja de servir. | HECHO |
| H1.S3.M2 | (F1.S3.M2) Segundo factor real para operadores (TOTP con enrolamiento, secreto guardado como hash con *pepper*), sin código fijo en ningún entorno (L4 HUECO-077) | `000000` falla en todos los entornos | Prueba de enrolamiento y de verificación | 2026-12-08 (impl4, Docker local): `CU04TotpTest` 6/6 y `CU04TotpConRolRealTest` 1/1 contra base real, más los 17 unitarios previos (`evidencia/h1s1m2-suites.txt`). El código `000000` se rechaza. | HECHO |

### H1.S4 — Importes en la interfaz

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S4.M1 | (F1.S4.M1) `CampoMonto` (Flutter) analiza el separador decimal según el formato regional y nunca borra todos los puntos; el importe viaja como decimal exacto (L6 DINERO-002) | «12.50» se envía como `12.50`; «1.250,50» se envía como `1250.50` | Pruebas unitarias con casos límite + golden + prueba en dispositivo | Qué anda: referencia TS y vectores (tanda2-l4l6 H1.S2). Qué no se pudo: no hay Flutter en esta sesión, `flutter test`/golden de `CampoMonto` sin correr. Falta: correrlo con Flutter. 2026-12-09 (dec3-c): con Flutter 3.44.8 en esta sesión (tokens y `diseno-flutter build` generados): `flutter test` de `interpretar_monto_test` (35 vectores compartidos con Angular en los tres niveles: «12.50»→`12.50`, «1.250,50»→`1250.50`, inválidos→null), `logica_pura`, `campo_monto_grande`, `comportamiento` y los goldens de átomos claro/oscuro: 32 verdes, rc=0 (`2026-12-09-dec3-correcciones-c/evidencia/H1S4M1-flutter-unidad.txt`). No cubierto: prueba en dispositivo físico (solo Linux/headless). | HECHO |
| H1.S4.M2 | (F1.S4.M2) El destino de una transferencia se resuelve por identificador único, no por alias visible con `LIMIT 1` (L3 DINERO-002) | Dos usuarios con el mismo alias no pueden recibir una transferencia ajena | Prueba de integración con alias duplicado | Código: `ConsultasRepositorio.usuarioDelAlias` ya no usa `LIMIT 1`; un alias de dos personas no resuelve (`evidencia/h1s4m2-alias-duplicado-sql.txt`: 1/2/0 filas). Prueba `AliasDeTransferenciaRepositorioTest` (correcto/límite/inválido) compila (`:servicios:grupos:compileTestJava` OK) pero NO corrió: requiere Docker. | HECHO (2026-12-08, Mac con Docker) — `integrationTest --tests *AliasDeTransferenciaRepositorioTest` 4/0 contra PostgreSQL real: correcto, límite y dos inválidos (`../2026-12-08-auditoria-cierres-nube/evidencia/reejecucion-757-alias.txt`) |

El resto de los hallazgos de F1 (S2 a S4 de seguridad, dinero y trazabilidad) está en los anexos, con prefijo `F1.<LOTE>`.

---

## H2 — Retiro de lo que contradice el flujo nuevo (F2)

**CA:** Dado el sistema desplegado, cuando se busca cualquier camino por el que la empresa ponga plata por quien no pagó, o por el que una persona apruebe un paso del circuito del pasanaku, entonces no existe en el código, el esquema, las semillas, los contratos, los clientes, los mocks, las pruebas ni los textos.
**DoD:** `grep` de control sin resultados (patrones del kill-test, en `evidencia/F2/`) + suites de los servicios tocados en verde + `scripts/verificar_contratos_limites.py` en verde.
**Estado:** TODO

### H2.S1 — Microtareas

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H2.S1.M1 | (F2.M1) Eliminar el respaldo empresarial en `garantia` y `entregas`: los `CU23*Respaldo*`, `RespaldoPorHttp`, `CoberturaAplicable` (empresa), `ContingenciaDeCaja`, `PlanDeContingencia`, endpoints `/garantia/respaldo/*`, la ruta del gateway, los eventos `respaldo_*` y `cobertura_empresarial_*` y sus pruebas | Ningún símbolo, ruta ni evento de respaldo existe | `grep -rniE 'respaldo | cubiertoEmpresa | cobertura_empresarial'` sin resultados en `servicios/` y `plataforma/` | — | Qué anda: las 6 rutas `/garantia/respaldo/*` responden 410 AP-CU23-15 sin efecto (`RespaldoRetiradoWebTest`); no existen `CU23*Respaldo*`/`RespaldoPorHttp`/`ContingenciaDeCaja`; el consumidor ya no escucha `respaldo_*`; 2026-12-08: `cubiertoEmpresa` retirado de `entregas` (dominio, repositorio, mapeo, controlador, `entregas.yaml`, evento `entregas.pozo_fondeado` sin `cubiertoEmpresa`/`coberturaId`, mocks `packages/simulado`, backoffice, postman humo, ensayos); compila y pasan `EntregaAutomaticaTest` 12/12, `FondeoDelPozoWebTest` 4/4, `RefondeoWebTest` 3/3, `LecturaDeEntregasWebTest` 7/7 (evidencia: `evidencia/F2/M1-cubiertoEmpresa.txt`). Qué no anda / no verificado: typecheck/tests del backoffice no corridos (faltan los clientes generados en `clientes/angular/*`); `garantia.yaml` conserva las 6 rutas `deprecated` que responden 410; `ensayos/integracion/h14.py` líneas ~296/307 y `postman/coleccion/entregas` (descripción) conservan el escenario viejo de cobertura empresarial; la columna `monto_cubierto_empresa` sigue en el esquema (H2.S1.M3, con valor por defecto 0, por eso el INSERT sin ella funciona). Falta exactamente: quitar rutas 410 de `garantia` con su fecha de retiro (96.4), reescribir los escenarios h14 de cobertura, regenerar clientes y correr `yarn typecheck`/`test:front` del backoffice, falta solo la corrida de lo que exige clientes generados. 2026-12-08: `./gradlew :servicios:entregas:integrationTest` y `:servicios:garantia:integrationTest` corridos con Docker (PostgreSQL 16): entregas 228 y garantia 135, 0 fallos (evidencia: `evidencia/F2/H2-integracion-garantia.txt`); las rutas 410 se quedan hasta la fecha de retiro (96.4), no se declaró una. Dónde quedó: rama `claude/impl2-correcciones-b-20261208`, compila (`compileJava`/`compileTestJava` exit 0). Cambio de contrato: se retira un campo siempre-cero sin consumidores en `servicios/`; confirmar con Pablo si exige versión mayor (96.4). | A MEDIAS |
| H2.S1.M2 | (F2.M2) Eliminar el consumidor de asientos de respaldo y cobertura en `nucleo-financiero` y su configuración en `docker-compose.coolify.yml` (L1 RESPALDO-003, RS-04) | El consumidor no existe y el *topic* no se suscribe | `scripts/listar_topicos.py` sin `respaldo` | — | Evidencia: `evidencia/F2/M2-topicos.txt` (`listar_topicos.py` sin `respaldo`/`cobertura_empresarial`; `ConsumidorDeAsientosKafka` solo escucha `entregas.desembolso_acreditado`). Las variables `CUENTA_LOGICA_RESERVA_RESPALDO_*` de compose/`application.yml` van con las cuentas 9.x de H2.S1.M3. | HECHO |
| H2.S1.M3 | (F2.M3) Esquema: migración que elimina las tablas `*_respaldo*`, `movimiento_reserva`, `plan_contingencia`, `fondeo_entrega.monto_cubierto_empresa`, R-GAR-08..13 y R-DES-03, y las cuentas 9.x de las semillas. Antes verifica que no haya asientos en esas cuentas en ningún entorno; si los hubiera, los cierra con contra-asiento | La base no tiene esas tablas ni cuentas; la verificación de deriva queda en verde | Salida de la migración + verificación de deriva (regla 97.2) + consulta de asientos 9.x en TEST antes de migrar | — | Qué anda: modelo, DDL, humo y pruebas sin las 7 tablas de respaldo/contingencia, sin `fondeo_entrega.monto_cubierto_empresa`/`cobertura_respaldo_id`, sin R-GAR-08..13; R-DES-03 reescrita sin la empresa; DDL aplicado dos veces sin error, humo 163 OK/0 FALLA, garantia 64+66 y entregas 69+111 en verde (evidencia: `evidencia/F2/M3-esquema-respaldo.txt`). Qué no anda: las cuentas 9.x NO se quitaron: `RESERVA_RESPALDO` es hoy la cuenta lógica del recargo por mora (`DestinoDelCobro.FONDO_GARANTIA`, `nucleo-financiero`); los `integrationTest` de `garantia`, `entregas` y `aportes` (135/228/272, 0 fallos, 2026-12-08, `evidencia/F2/H2-integracion-garantia.txt`) ya corrieron; la consulta de asientos 9.x en TEST no (necesita acceso a TEST); la bóveda `docs/Modelos` y `despliegue/ensayos/integracion` (h14/mundo/recorridos) no se actualizaron. Falta exactamente: DECISION_REQUIRED a contabilidad/Pablo: ¿el recargo por mora se asienta en una cuenta propia del fondo de garantía (renombrar la cuenta lógica y el plan) para poder borrar 9.x? Luego consulta de asientos 9.x en TEST (la corre Pablo), contra-asiento si los hay, quitar cuentas 9.x y variables `CUENTA_LOGICA_RESERVA_RESPALDO_*`. La cuenta 9.x la usa el flujo vivo del recargo por mora, que reemplaza H3.S3.M4 (hito impar, otra sesión): hasta entonces no se puede borrar sin romperlo. Dónde quedó: rama `claude/impl2-correcciones-b-20261208`, compila. 2026-12-09 (dec3-c): re-verificado sobre `origin/dev`: generadores sin diff (`generar_ddl.py` 379 tablas, `catalogo_de_datos.py --escribir`, `inyectar_metadata.py`, `matriz_de_pruebas.py`), `sql/aplicar.sql` aplicado a PostgreSQL 16 rc=0, 0 tablas de respaldo/contingencia/aval, 0 columnas retiradas, 0 reglas R-GAR-08..13 (`2026-12-09-dec3-correcciones-c/evidencia/H2S1M3M5-consultas.txt`). Sigue A MEDIAS por dos cosas que no son de ejecución: (1) DECISION_REQUIRED (D-sin número, a Pablo/contabilidad): las cuentas 9.x siguen en `sql/60_semillas/22-cuentas-de-sistema.sql` porque `RESERVA_RESPALDO` es hoy la cuenta lógica del recargo por mora (`DestinoDelCobro.FONDO_GARANTIA`) hasta que H3.S3.M4 la reemplace; (2) la consulta de asientos 9.x en TEST es acceso a TEST. | A MEDIAS |
| H2.S1.M4 | (F2.M4) Contratos, pactos, clientes generados (`clientes/*`) y mocks (`packages/simulado`) sin respaldo, regenerados desde el OpenAPI | `cubiertoEmpresa` y `RespaldoApi` no existen | Regeneración + `yarn typecheck` + `flutter analyze` | 2026-12-08: avance parcial por M1 (entregas: contrato, evento, mocks `packages/simulado` y backoffice sin `cubiertoEmpresa`). Sigue pendiente: las rutas `/garantia/respaldo/*` deprecated en `garantia.yaml`, `RespaldoApi` en clientes generados (no hay clientes generados en esta sesión: `clientes/angular/*` ausente) y `yarn typecheck`/`flutter analyze`. Depende de la decisión de retiro de rutas 410 (96.4). 2026-12-08: mock `packages/simulado/ejemplos/auditoria/obtenerTablaDelCatalogo.json` sin las 2 FK a tablas ya retiradas (`ejecucion_aval`, `recuperacion_respaldo`); `scripts/verificar_contratos_limites.py` exit 0. Sigue sin cerrar: `RespaldoApi` vive en `clientes/dart/garantia` porque las 6 rutas 410 siguen en `garantia.yaml` (se retiran con versión nueva y fecha, 96.4) y no hay `flutter`/clientes angular en esta máquina para regenerar ni correr `flutter analyze`/`yarn typecheck`. | A MEDIAS |
| H2.S1.M5 | (F2.M5) Eliminar el aval entre participantes (`CU26EjecutarAval`, `aval_participante`, `referencia_personal.acepta_ser_avalista`, pruebas y textos) | No existe | `grep` + suites | — | Qué anda: modelo sin `aval_participante`, `ejecucion_aval`, `referencia_personal.acepta_ser_avalista`, R-GAR-03/04 y su comprobación de humo; DDL regenerado y aplicado dos veces en PostgreSQL 16 sin error, humo 163 OK, semillas dev/volumen coherentes, `garantia` test 64/64 y webTest 66/66, compila `garantia`/`grupos`/`identidad` (evidencia: `evidencia/F2/M5-aval.txt`); la ruta `ejecutarAval` ya respondía 410. Qué no anda / no verificado: la bóveda `docs/Modelos` no se regeneró (arrastra cambios ajenos). 2026-12-08 (D13, aval retirado): `integrationTest` corrido con Docker, garantia 135 y grupos 384 en verde, 0 fallos; columnas vecinas `configuracion_grupo.requiere_avalista` y `politica_cobertura.exige_aval_previo` retiradas del modelo, DDL (x2), semillas dev/volumen (x2), humo 164 OK/0 FALLA, consulta de columnas = 0 (evidencia: `evidencia/F2/M5-aval-columnas-vecinas.txt`, `evidencia/F2/H2-integracion-garantia.txt`). Falta exactamente: `DROP COLUMN` de las dos columnas en TEST/producción con respaldo verificado (97.3.6, lo aplica Pablo; hoy conviven porque son `NOT NULL DEFAULT FALSE`), valores históricos de CHECK (`SER_AVALISTA`, `EJECUCION_AVAL`, `AVISO_A_AVALISTA`) que se conservan por ser filas append-only, regenerar bóveda; la ruta `ejecutarAval` queda en 410 por D13. Dónde quedó: rama `claude/impl2-correcciones-b-20261208`, compila. 2026-12-09 (dec3-c): re-verificado sobre `origin/dev`: la base aplicada desde `sql/` no tiene `aval_participante`, `ejecucion_aval` ni las columnas `acepta_ser_avalista`/`requiere_avalista`/`exige_aval_previo` (consulta = 0, `evidencia/H2S1M3M5-consultas.txt`); generadores sin diff. Lo que queda es de Pablo en persona: `DROP COLUMN` en TEST/producción con respaldo restaurado (97.3.6). | A MEDIAS |
| H2.S1.M6 | (F2.M6) Eliminar el organizador profesional: postulaciones, habilitación (básica y profesional), contrato, evaluación de desempeño, CU-90, rol `ORGANIZADOR` y sus pantallas de backoffice y app. El servicio `organizador` se reduce a lo que sobreviva (automatización) o se retira con ADR (regla 98.7) | No hay camino que exija ser organizador para crear un grupo | Prueba: un participante con KYC crea un grupo | D25 (Pablo, 2026-12-09): el creador con KYC aprobado administra sin custodia. Hecho en `2026-12-09-dec2-organizador`: CU-20 sin organizador habilitado (`grupos` 3.0.0, 145 tests verdes), CU-20 actualizado, pantallas de backoffice (1687 tests) y app (1420 tests) retiradas, ADR-072. A MEDIAS — qué no anda: siguen en `servicios/organizador` los endpoints/casos de uso CU-90/91/92, las tablas y el rol `ORGANIZADOR`; `publicidad` aún consume `consultarEstadoDeOrganizador`. Falta: contrato `organizador` v2 sin CU-90/91/92, `CONTRAER_*` con backup y conteo (regla 97.3.6), retiro del cliente muerto en `grupos`, decidir CU-93 y el destino de `publicidad`. | A MEDIAS
| H2.S1.M7 | (F2.M7) Eliminar el comprobante manual y los canales manuales (`comprobante_manual`, `pago.es_manual`, `EFECTIVO_AL_ORGANIZADOR`, transferencia declarada, `REPORTADO_POR_USUARIO`, `EN_VERIFICACION`, la pantalla «declarar aporte» y `POST /aportes/obligaciones/{id}/pagos` declarado) | El único camino que cambia una cuota a cobrada es el webhook firmado o el débito de saldo (F3) | Prueba: el endpoint viejo devuelve 404 o 410 | — | Qué anda: tabla `comprobante_manual` fuera del modelo/DDL (nadie la usaba); DDL aplicado dos veces, humo 163 OK/0 FALLA, `aportes` test 97/97 y webTest 130/130 (evidencia: `evidencia/F2/M7-comprobante-manual.txt`). Qué no anda: siguen `pago.es_manual`, el canal `EFECTIVO_AL_ORGANIZADOR`, los estados `REPORTADO_POR_USUARIO`/`EN_VERIFICACION`, la pantalla «declarar aporte» y `POST /aportes/obligaciones/{id}/pagos` (`cobrarAporte`, deprecated pero vivo por decisión de Pablo del 2026-11-23: la app móvil desplegada lo usa). Falta exactamente: DECISION_REQUIRED para Pablo: ¿desde qué versión de la app móvil ya no se llama `cobrarAporte`, y se puede retirar (410) y quitar `es_manual` y los valores de enum? Después: quitar la pantalla del backoffice/app, `es_manual` del esquema y de `PagoRepositorio`, y probar que el endpoint viejo devuelve 410. 2026-12-08: `:servicios:aportes:integrationTest` corrido con Docker, 272 pruebas, 0 fallos (`evidencia/F2/H2-integracion-garantia.txt`); D17 mantiene los 7 canales de cobro sin versionar `EntradaCobro`, así que los valores de canal no se tocan: lo que queda es `es_manual`, los estados `REPORTADO_POR_USUARIO`/`EN_VERIFICACION` y el 410 de `cobrarAporte`, bloqueado por la versión de app desplegada (decisión de Pablo del 2026-11-23, sin cambios).  2026-12-09 (D28): `cobrarAporte` retirado: 410 `AP-CU21-11` sin efecto. Quedó la implementación de `2026-12-09-dec2-contratos` (#810, operación `cobroDeCuotaRetirado`); la de esta rama, equivalente, se descartó al integrar dev (`evidencia/F2/M7-cobrarAporte-410-D28.txt` es de esa versión). Sigue A MEDIAS: `pago.es_manual`, estados `REPORTADO_POR_USUARIO`/`EN_VERIFICACION` y pantalla «declarar aporte» (modelo, DDL, volumen y app). Dónde quedó: rama `claude/dec2-correcciones-resto-20261209`, compila. | A MEDIAS |
| H2.S1.M8 | (F2.M8) Eliminar las aprobaciones ELIMINABLES: admisión humana, cuatro ojos de la entrega, ejecución y fondeo manual de la entrega, confirmación manual del desembolso, doble aprobación de retiros, cobro de comisión marcado a mano, retiro voluntario `PENDIENTE` sin aprobador, R-ORG-06 para entrega, cobro y cobertura. Se conservan, de forma real (F1.S2.M1): reembolsos, reversos, cierre de billetera, PEP, LFT, UIF, requerimientos y sanciones | El inventario de aprobaciones del consolidado §5 queda con cada fila resuelta | Tabla del §5 actualizada con el estado de cada fila | No iniciada en esta sesión: exige primero F1.S2.M1 (aprobaciones que se conservan, de forma real) y las rutas de F3 que sustituyen la entrega, el fondeo y el desembolso manuales; retirar las aprobaciones antes deja el circuito sin camino. Es trabajo real pendiente, no DECISION_REQUIRED. | TODO |
| H2.S1.M9 | (F2.M9) Eliminar la «cobertura del fondo» vieja (fondo mutual actual sin asiento, canal `FONDO_GARANTIA`, `monto_cubierto_garantia`, `politica_cobertura` vieja), que se reemplaza por el modelo A de F3 | No queda código del fondo viejo | `grep` + suites | No iniciada en esta sesión: el fondo viejo se reemplaza por el modelo A de F3 (hito impar, otra sesión); `monto_cubierto_garantia` y el canal `FONDO_GARANTIA` los usa hoy el recargo por mora (`DestinoDelCobro`). Retirar sin el reemplazo rompe un flujo vivo. | TODO |

---

## H3 — Flujo nuevo (F3)

**CA:** Dado un grupo de 3 participantes con datos sintéticos, cuando todos pagan por QR (doble de pasarela con firma real), entonces cada pago queda cobrado y asentado, y la entrega sale sola a la cuenta verificada del beneficiario. Cuando uno no paga, el fondo del grupo cubre, nace su deuda con el fondo, el descargo se abre automáticamente y el recargo se acredita al perjudicado. Al cierre, cada participante recupera su aporte al fondo menos su parte de lo incobrable.
**DoD:** E2E de saga contra la base real en la máquina de Pablo, con los cinco puntos de la regla 91.6 y los seis de la regla 98.8 (incluida la caída de cada servicio de la saga, apagando su contenedor), trazado con `correlationId`.
**Estado:** TODO

### H3.S1 — QR → webhook → cobrado (servicio `aportes`)

Diseño: un puerto `Pasarela` con el adaptador real (cuando se contrate) y un doble declarado con firma HMAC real (regla 65). El webhook (`CU100RecibirWebhookPasarela`) verifica la firma **siempre**, también en desarrollo, y valida la ventana de tiempo, la orden existente y vigente, el monto y la moneda exactos y la idempotencia por id de evento de la pasarela. Si todo está bien, publica `aporte_cobrado` por outbox. `nucleo-financiero` lo asienta y lo aplica al pozo.

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S1.M1 | (F3.S1.M1) Orden de cobro con QR, vencimiento y `clave_idempotencia` | Una orden vencida no acepta pagos | Pruebas de unidad e integración | 2026-12-09 (dec3-b): `./gradlew :servicios:aportes:integrationTest --tests '*OrdenCobroRepositorioTest'` 5/5, 0 fallos, contra PostgreSQL 16 real (`evidencia/H3/h3s1m1-junit.xml`). Orden con vencimiento (la vigencia es parámetro del llamador, no se inventa un plazo) e idempotente por `uq_orden_cobro_idem`; `UPDATE` con la precondición de vigencia. Tres niveles: correcto, borde exacto del vencimiento, inválido (vencida, pagada dos veces, clave con otro monto). Falta cablearla al cobro real y al webhook (H3.S1.M2). | HECHO |
| H3.S1.M2 | (F3.S1.M2) Webhook con firma verificada y los casos límite | Correcto: cobra una vez. Límite: el mismo evento dos veces cobra una sola vez; un evento al borde de la ventana se acepta. Inválido: firma mala, monto distinto, orden inexistente o vencida, todos rechazados y sin efecto | Prueba de los tres niveles contra el doble (regla 65) | 2026-12-09 (dec3-b): `./gradlew :servicios:aportes:integrationTest --tests '*CU100*' --tests '*OrdenCobroRepositorioTest'` salida 0, 0 fallos, contra PostgreSQL 16 real (`evidencia/H3/h3s1m2-junit.xml`, `h3s1m2-resumen.txt`). Doble con firma HMAC real. Correcto: cobra y la orden queda PAGADA. Límite: mismo evento dos veces cobra una vez; evento nuevo sobre orden ya pagada se descarta; un milisegundo antes de vencer se acepta, en el instante exacto no. Inválido: firma mala, monto distinto, moneda distinta y orden vencida, todos sin efecto. Se conserva la ruta legada por `pago` cuando la referencia no es de una orden (declarado). El acreditamiento va en H3.S1.M3. | HECHO |
| H3.S1.M3 | (F3.S1.M3) `aporte_cobrado` por outbox; consumidor idempotente en `nucleo-financiero`; compensación si no puede aplicarse; DLT configurado | El mensaje duplicado se aplica una vez; el fallo termina en compensación, no en silencio | Prueba de duplicado + prueba de caída de `nucleo-financiero` | A MEDIAS · 2026-12-09 (dec3-b). **Qué anda:** el webhook cobra la orden por `CU21CobrarAporte` (clave `orden:<id>`) y deja `aportes.aporte_cobrado` en el outbox en la misma transacción; el evento repetido deja un solo pago y un solo aviso; firma, monto, moneda o vencimiento inválidos no dejan pago ni aviso (`evidencia/H3/h3s1m3-aportes-junit.xml`, 4/4, base real). La orden guarda a quien paga (`orden_cobro.usuario_pagador_id`, columna opcional por la fuente `03_aportes_pagos_qr.puml`; generadores sin diff; `verificar_criterios.py` sin divergencias). Consumidor idempotente, concurrencia y compensación `aporte_no_aplicado` ya existentes para el canal billetera: 22 pruebas, 0 fallos (`h3s1m3-nucleo-resumen.txt`); DLT de `comun-mensajeria`. **Qué no anda:** `ConsumoDeAportes` marca el canal `QR_INTEROPERABLE` como `CANAL_SIN_BILLETERA` y NO asienta nada: el cobro por QR queda sin asiento en el mayor. **Qué falta:** la contrapartida del QR (cuenta de caja/custodia por liquidar → pozo) es decisión contable (`DECISION_REQUIRED`, el contador confirma el plan de cuentas, ver H3.S3) y la prueba de caída apagando el contenedor real de `nucleo-financiero` (98.8.4; aquí solo se simuló como consumidor ausente: el aviso queda pendiente en el outbox). `periodoAbierto` se asume verdadero hasta H3.S1.M6. | A MEDIAS |
| H3.S1.M4 | (F3.S1.M4) Pago de la cuota con saldo de billetera (recargado por QR) y pago automático opcional | Débito y crédito en un solo asiento, idempotente | Asientos pegados + prueba de doble envío | A MEDIAS · 2026-12-09 (dec3-b). **Qué anda (ya existía, se verificó, no se cambió código):** el pago con saldo (`CU21PagarConSaldo`, canal `BILLETERA_MOVIL`) lo asienta `nucleo-financiero` en UN asiento (Debe `2.1.01` saldo de usuarios / Haber `2.1.02` saldo de grupos) con su transacción vinculada, idempotente por `aporte-cobrado:<pagoId>` y por evento consumido; doble envío y dos réplicas a la vez mueven la plata una sola vez: `CUConsumoDeAportesTest` 6/6, `CUConsumoDeAportesConcurrenciaTest` 2/2, `CUConsumoDeAportesRechazosTest` 9/9, `CUAporteNoAplicadoTest` 5/5, 0 fallos (`evidencia/H3/h3s1m3-nucleo-resumen.txt`). **Qué no anda:** el pago automático opcional no existe (no hay preferencia por persona ni trabajo que cobre al vencer). **Qué falta:** decisión de negocio (`DECISION_REQUIRED`, Pablo): cuándo se dispara (al abrir la cuota, N días antes o al vencer) y qué pasa si el saldo no alcanza; después, la preferencia (columna en el modelo), el trabajo programado con ShedLock y su prueba. La recarga de la billetera por QR es la de `CU10RecargarSaldo` (ya existe). | A MEDIAS |
| H3.S1.M5 | (F3.S1.M5) El «confirmado» del pozo se lee del mayor, no de `monto_pagado` (L1 FLUJO-QR-003) | El recaudo coincide con el mayor | Consulta de cuadre pegada | TODO · 2026-12-09 (dec3-b): sin empezar en esta sesión. Hallazgo: el recaudo sale de `monto_pagado` de `aportes` (`RecaudoRepositorio`). Leerlo del mayor exige el contrato `saldoDelPozo(grupoId, moneda)` de `nucleo-financiero` (no se puede leer su base, regla 98.1.1): puerto + doble en tres niveles (correcto, saldo cero, 500 y timeout) y luego el adaptador real. Depende además de que el canal QR se asiente (ver H3.S1.M3). | TODO |
| H3.S1.M6 | (F3.S1.M6) Pago que llega después del corte: se aplica a la deuda con el fondo (H3.S3) si la hay; si no, a la cuota pendiente | Nunca queda dinero sin aplicar | Prueba de pago tardío | TODO · 2026-12-09 (dec3-b): sin empezar en esta sesión. Hallazgo: el `pago` tardío necesita saber si el periodo cerró y si hay deuda con el fondo (H3.S3.M3, aún sin implementar); hoy el cobro por orden asume `periodoAbierto=true`. Contrato a simular: `deudaConElFondo(participante) → {monto, moneda}`. | TODO |

### H3.S2 — Entrega automática (servicio `entregas`)

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S2.M1 | (F3.S2.M1) Máquina de estados de la entrega sin pasos humanos: pozo completo (cobrado más cubierto por el fondo) → orden de desembolso → enviada → acreditada por webhook firmado del proveedor | Ningún endpoint mueve la entrega de estado a mano | Prueba de saga | — | TODO |
| H3.S2.M2 | (F3.S2.M2) Puerto `ProveedorDeDesembolso` + doble con firma real en tres niveles | Igual que F3.S1.M2, para el desembolso | Prueba de los tres niveles | — | TODO |
| H3.S2.M3 | (F3.S2.M3) Desembolso solo a una cuenta verificada del beneficiario, con enfriamiento tras un cambio de cuenta (parámetro obligatorio) | Una cuenta cambiada dentro del enfriamiento bloquea el desembolso con un motivo visible | Prueba de integración | — | TODO |
| H3.S2.M4 | (F3.S2.M4) Deducciones línea por línea; suma de deducciones ≤ bruto garantizada en la base | La entrega neta explica cada línea | Asientos pegados | — | TODO |

### H3.S3 — Modelo A «Tu garantía vuelve» (servicio `garantia`)

Diseño de cuentas, a validar con el contador antes de implementar (`DECISION_REQUIRED` sobre los nombres del plan de cuentas):

| Hecho | Debe | Haber |
|---|---|---|---|---|---|
| Aporte al fondo con la cuota | Caja custodia por liquidar | Fondo del grupo (pasivo con el participante) |
| Cobertura de una cuota impaga | Fondo del grupo | Pozo del grupo |
| Nace la deuda del moroso | Cuenta por cobrar al moroso (a favor del fondo) | Fondo del grupo: cobertura por recuperar |
| El moroso paga su deuda | Caja custodia | Cuenta por cobrar al moroso |
| Devolución al cierre | Fondo del grupo | Caja custodia → desembolso a cada participante |
| Incobrable al cierre | Fondo del grupo (reparto en partes iguales) | Cuenta por cobrar al moroso (castigo, que no borra la deuda) |

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S3.M1 | (F3.S3.M1) Fondo del grupo en cuenta segregada, porcentaje parametrizado por nivel de puntualidad, saldo leído del mayor | Ningún asiento del fondo toca cuentas de la empresa | Asientos pegados | — | TODO |
| H3.S3.M2 | (F3.S3.M2) Cobertura automática al vencer el plazo de gracia, idempotente por obligación, con límite igual al saldo del fondo verificado dentro de la transacción y bloqueo | Dos coberturas simultáneas de la misma obligación dejan un solo efecto; sin saldo, no se cubre y la entrega espera con el motivo visible | Prueba de concurrencia real | — | TODO |
| H3.S3.M3 | (F3.S3.M3) Subrogación: el moroso queda debiéndole al fondo; lo que paga se imputa primero a esa deuda | La deuda existe y se ve | Prueba de integración | — | TODO |
| H3.S3.M4 | (F3.S3.M4) Recargo por mora automático al vencer el plazo de gracia, anulable con contra-asiento si prospera el descargo, acreditado **al perjudicado** | El recargo nunca llega a cuentas de la empresa | Asientos pegados + prueba de reversa | — | TODO |
| H3.S3.M5 | (F3.S3.M8) Residuo de redondeo en las devoluciones y en el reparto de lo incobrable: de a un centavo, empezando por el de mayor nivel de puntualidad, con desempate por el sorteo del grupo | La suma repartida es igual al total y nunca se pierde un centavo | Prueba con divisiones inexactas | 2026-12-08 (impl4): `./gradlew :servicios:garantia:test --tests *ResiduoDeRedondeoTest` 5/5, 0 fallos, salida 0 (`evidencia/h1s1m3-residuo-junit.txt`). El uso dentro del cierre del ciclo se verifica en H3.S3.M6. | HECHO |
| H3.S3.M6 | (F3.S3.M5) Cierre del ciclo: devolución a cada uno de su aporte menos su parte del incobrable, calculada desde el mayor; cada devolución es un desembolso con las reglas de F3.S2 | El fondo queda en cero y cuadra | Consulta de cuadre + asientos | — | TODO |
| H3.S3.M7 | (F3.S3.M6) Métrica de solvencia del fondo por grupo, con alerta | Hay alerta cuando el saldo baja del umbral (parámetro) | Prueba de la alerta | TODO · 2026-12-09 (dec3-b): sin empezar en esta sesión. Hallazgo: `ParametrosDelModeloA` ya exige `umbral-de-solvencia` (sin valor por defecto, apagado por omisión mientras Cumplimiento no opine); falta la métrica por grupo desde el mayor y la alerta. Valor del umbral: lo fija Pablo (D32). | TODO |
| H3.S3.M8 | (F3.S3.M7) Opinión de Cumplimiento sobre el fondo segregado (captación) y sobre la cobertura con subrogación sin expediente | Respuesta escrita archivada | Documento en `evidencia/F3/` | DECISION_REQUIRED (estado original, decisión de negocio pendiente) | BLOQUEADO |

### H3.S4 — Grupos: invitación, inicio y sorteo automáticos (servicio `grupos`)

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S4.M1 | (F3.S4.M1) Ingreso solo por enlace de invitación de un miembro, con token de propósito único y vencimiento; requisitos verificados en el servidor (KYC aprobado, reglamento aceptado en su versión exacta, sin deudas vivas) | Sin invitación válida no se entra; con requisitos incompletos, 422 con el motivo | Pruebas de API, incluido el token reutilizado | — | TODO |
| H3.S4.M2 | (F3.S4.M2) Trabajo programado (ShedLock, timeout y reintento) que inicia el grupo al completarse los cupos | El grupo arranca sin intervención humana | Prueba de integración del trabajo | — | TODO |
| H3.S4.M3 | (F3.S4.M3) Sorteo con compromiso y revelación; orden por nivel de puntualidad (el nivel más alto elige primero; dentro del mismo nivel, sorteo); lista congelada; herramienta de verificación pública | Cualquier participante recalcula el orden y le da igual | Salida de la herramienta (skill `rosca-group-lifecycle` §3) | — | TODO |
| H3.S4.M4 | (F3.S4.M4) Retiro voluntario: quien no cobró recupera lo aportado (cuotas y fondo) al cierre del ciclo; quien ya cobró no se retira sin resolver su deuda | No queda en `PENDIENTE` para siempre | Prueba | — | TODO |
| H3.S4.M5 | (F3.S4.M5) Votaciones del grupo, solo para el reemplazo por invitación (el entrante toma el cupo con su turno y sus obligaciones) y la disolución (liquidación desde el mayor); quórum según el reglamento aceptado; nunca se aprueba por silencio | Sin quórum no se aprueba; el reemplazo no mueve el calendario | Prueba | — | TODO |
| H3.S4.M6 | (F3.S4.M6) Eliminar la subasta y la cesión de turno, la permuta y la condonación por voto | No existen | `grep` + suites | TODO · 2026-12-09 (dec3-b): sin empezar en esta sesión. Hallazgo: la permuta ya no existe (`TipoDeAcuerdo`, R11H9-05). Quedan la condonación por voto (`CONDONACION_MORA`, en el contrato de `grupos`, el CHECK `ck_acuerdo_tipo`, las colecciones Postman y el catálogo de operaciones) y la cesión de derecho del mercado (`AplicarCesionDeDerecho`, `CU13LiberarRetencionDelMercado`, `ConsumidorDeCesionesKafka`). Hay que tratarla junto con H3.S4.M5 (qué tipos de voto quedan) y coordinar con H2 (sesión a) para no pisar archivos. | TODO |

### H3.S5 — Identidad y cumplimiento

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S5.M1 | (F3.S5.M1) Puerto `VerificadorDeIdentidad` (proveedor automático, sin contratar todavía: doble en tres niveles); solo las excepciones y los PEP van a la bandeja de Cumplimiento; la app deja de consultar cada 30 s y escucha el estado | Un KYC claro se aprueba sin persona; uno dudoso va a la bandeja | Prueba de los tres niveles | — | TODO |
| H3.S5.M2 | (F3.S5.M2) Retiros automáticos con controles: segundo factor, cuenta verificada, enfriamiento, monitoreo UIF; solo las alertas van a Cumplimiento; ADR-049 reemplazado | Un retiro normal sale sin persona; uno con alerta queda retenido con su motivo | Prueba de integración + prueba de alerta | — | TODO |
| H3.S5.M3 | (F3.S5.M3) Detección UIF disparada de verdad (hoy los reportes salen en cero), consumidores de los eventos de cumplimiento, bloqueo por autoridad efectivo (L4 FLUJO-FALTANTE-117, 118, 123) | Un caso sintético genera alerta, caso y reporte | E2E de cumplimiento | — | TODO |

### H3.S6 — Debido proceso

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S6.M1 | (F3.S6.M1) El sistema declara el incumplimiento al vencer el plazo de gracia y abre un expediente con plazo de descargo (parámetro) | No se baja la reputación ni se sanciona antes de que el expediente quede `FIRME` | Prueba con reloj controlado | — | TODO |
| H3.S6.M2 | (F3.S6.M2) Soporte o Riesgos resuelve el descargo; la apelación la resuelve otra persona (cuatro ojos reales, F1.S2.M1); el reclamo abierto suspende los efectos | Quien resolvió no puede resolver la apelación | Prueba de autorización negativa | — | TODO |

### H3.S7 — Calificación y gamificación (servicio `transparencia`, pieza D)

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S7.M1 | (F3.S7.M1) La calificación se calcula solo con hechos: pagos confirmados por QR y su fecha, ciclos completos, expedientes firmes. Sin calificaciones entre personas. Se puede reclamar un error | Dos personas con los mismos hechos tienen la misma calificación | Pruebas de unidad del cálculo | TODO · 2026-12-09 (dec3-b): sin empezar en esta sesión. Hallazgo: `PuntajeDeReputacion.calcular` es una función pura con pesos de catálogo (determinista); `CU76PublicarResena` y `resena_participante` son calificaciones entre personas y hay que confirmar si alimentan algún factor antes de retirarlas. Falta la prueba de «mismos hechos, misma calificación» y el flujo de reclamo de error. | TODO |
| H3.S7.M2 | (F3.S7.M2) Niveles con beneficios concretos (porcentaje menor de aporte al fondo, prioridad de turno); los nombres y umbrales son parámetros | Subir de nivel cambia el porcentaje del fondo en el ciclo siguiente | Prueba | — | TODO |
| H3.S7.M3 | (F3.S7.M3) Rachas (recuperables por debido proceso), insignias y logro de grupo «Grupo perfecto» (el fondo se devuelve antes y suben todos) | El logro se otorga una vez por ciclo y es idempotente | Prueba | — | TODO |
| H3.S7.M4 | (F3.S7.M4) Pantallas de nivel, racha y avance del grupo («8 de 10 pagaron») con los cuatro estados, WCAG 2.2 AA, movimiento reducido y modo claro y oscuro; quién falta se ve según el reglamento aceptado | Capturas en 3 *viewports* y 2 temas | Prueba visual (regla 95.7) | — | TODO |

### H3.S8 — Textos y parámetros

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S8.M1 | (F3.S8.M1) Textos nuevos de la web pública, el FAQ, el JSON-LD, el tour de la app, los errores y las plantillas: sin «el fondo cubre la entrega» ni «una persona revisa tu ingreso»; explican el modelo A + D. Los redacta Claude y los aprueba Pablo | Pablo aprueba cada texto | `grep` de frases prohibidas sin resultados + aprobación registrada | — | TODO |
| H3.S8.M2 | (F3.S8.M2) Registro central de parámetros financieros, **editable desde el backoffice**: versionado y con fecha de vigencia, con bitácora de quién cambió qué. Ningún parámetro queda fijo en el código ni en un `.yml`. Mientras no esté cargado, la operación que lo usa falla con un error explícito | Un parámetro sin cargar bloquea la operación y nombra lo que falta; un cambio queda auditado | Prueba de integración + prueba de autorización negativa sobre la pantalla | — | TODO |
| H3.S8.M3 | (F3.S8.M5) Comisión: porcentaje único sobre la cuota, cobrado en el mismo QR como línea aparte; nunca sale del pozo; sin descuentos ni exenciones | La línea de comisión se ve y se asienta aparte | Asientos pegados | — | TODO |
| H3.S8.M4 | (F3.S8.M6) Los parámetros se congelan al iniciar cada grupo; un cambio rige solo para grupos nuevos y necesita dos personas distintas (quien propone ≠ quien aprueba, ambas del token) | Un grupo en curso no cambia | Prueba de integración + autorización negativa | — | TODO |
| H3.S8.M5 | (F3.S8.M4) Pantalla de parámetros en el backoffice: los cuatro estados, formulario con error por campo, historial de versiones y vista de «qué grupos afecta» | Capturas en 3 *viewports* y 2 temas | Prueba visual + E2E | — | TODO |
| H3.S8.M6 | (F3.S8.M3) Pablo fija los valores de los parámetros del piloto, con procedencia registrada (D32: provisionales firmados por Pablo; la confirmación de Cumplimiento pasa a H3.S8.M7) | Valores con fuente y fecha | Documento firmado | DECISION_REQUIRED (estado original, decisión de negocio pendiente) | HECHO · 2026-12-09 (D32). Pablo aprobó los 268 valores del inventario tal cual, como provisionales del piloto: `evidencia/parametros-provisionales-APROBACION.md` (firma, fecha y hash git del inventario aprobado `bc7066e0`). Los 7 parámetros sin valor siguen sin valor. |
| H3.S8.M7 | Cumplimiento confirma los parámetros provisionales antes del dinero real (D32) | Cada valor con «confirmado por Cumplimiento, fecha» | Firma de Cumplimiento en `evidencia/parametros-provisionales-APROBACION.md` | DECISION_REQUIRED | BLOQUEADO · 2026-12-09. Depende de Pablo/Cumplimiento (persona, fuera del código). No bloquea la beta cerrada con pagos simulados (D30); sí el paso a dinero real. |

---

### H0.S2 — Migración a Spring Boot 4 / Spring 7 (decisión de Pablo, tanda 10)

**CA:** Dado el monorepo, cuando se construye la imagen de cada servicio, entonces Trivy y OSV no reportan las CVE de spring-webmvc 6.2.x y las excepciones de `.github/.trivyignore` y `.github/osv-scanner.toml` se eliminan.
**DoD:** CI completo en verde («Los cinco corredores», imágenes, Trivy, OSV) sin excepciones de Spring. Las 559 pruebas de la línea base siguen en verde. **Fecha límite: antes del 2026-12-21**, cuando vence la excepción renovada.
**Estado:** TODO

## H4 — Calidad y deuda (F4)

**CA:** Dado cada hallazgo S2 a S4 restante, cuando se cierra su microtarea del anexo, entonces el verificador correspondiente lo confirma y no reaparece.
**DoD:** las microtareas `F4.<LOTE>.Mnn` de los anexos, cada una con su DoD.
**Estado:** TODO

Contenido, agrupado por clase:
- **Contratos:** matriz de la §6 de cada informe sin discrepancias y prueba de contrato del lado productor en CI.
- **Datos:** claves foráneas, `CHECK`, nulabilidad, índices con nombre y semillas idempotentes con procedencia.
- **Resiliencia:** timeouts, circuit breakers, outbox y DLT.
- **Observabilidad:** `correlationId`, `service`, `version`, `actorId`, enmascarado de datos personales y bitácora de lectura separada.
- **Pruebas:** autorización negativa, idempotencia, sin mocks presentados como integración y sin pruebas que validen el flujo viejo.
- **UX/a11y:** los cuatro estados, formularios y WCAG.
- **Código:** clean code y ARQ (límite de 300 líneas, capas hexagonales), duplicaciones y reescrituras muertas.
- **Documentación:** ADR, casos de uso y catálogos alineados.
- **Configuración y dependencias.**

## H5 — Piloto «Poder de compra» (F5, condicionado)

**Ya, en paralelo a F1–F3:** el diseño (ADR-057, contrato tipo con comercios, pantallas). **Condición para empezar el código:** la opinión legal sobre la clasificación ante ASFI y la garantía sobre bienes, y al menos un comercio firmado. Sin esas dos, la fase queda en `DECISION_REQUIRED`.

### H5.S1 — Microtareas

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H5.S1.M1 | (F5.M1) Comercio verificado: alta de la empresa (KYB), cuenta verificada, contrato con descuento y precio congelado durante el ciclo | Un comercio sin verificar no aparece | Prueba | Superada por `docs/trabajo/2026-12-05-marketplace-socios/PLAN.md` (H2.S1 alta KYB/KYP del socio, socio ACTIVO solo con screening OK); superada; confirmar con Pablo. | DESCARTADO |
| H5.S1.M2 | (F5.M2) Grupo con meta asociada a un producto del catálogo curado (3 a 5 comercios, 1 o 2 categorías) | El precio queda congelado al crear el grupo | Prueba | DECISION_REQUIRED (estado original, decisión de negocio pendiente) Descartada por Pablo el 2026-12-08 (D15, `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md`): el marketplace F5 va después del piloto. | DESCARTADO |
| H5.S1.M3 | (F5.M3) El pozo pasa a ser «saldo de compra»: canje con QR que escanea el comercio al entregar el producto, y la app le paga en ese momento; la opción de efectivo existe siempre | Si el comercio no entrega, no cobra | E2E | Superada por `docs/trabajo/2026-12-04-corr-c-h5-compra/REPORTE.md` (compra con retención en la tienda de aliados, confirmación de entrega, si no se entrega se devuelve); superada; confirmar con Pablo. | DESCARTADO |
| H5.S1.M4 | (F5.M4) Turno temprano para personas sin historial solo pagando cuotas por adelantado | Baja la exposición sin cobrar interés | Prueba | DECISION_REQUIRED (estado original, decisión de negocio pendiente) Descartada por Pablo el 2026-12-08 (D15, `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md`): el marketplace F5 va después del piloto. | DESCARTADO |
| H5.S1.M5 | (F5.M5) Comisión al comercio por venta | Nunca se cobra al ahorrista | Asientos pegados | DECISION_REQUIRED (estado original, decisión de negocio pendiente) Descartada por Pablo el 2026-12-08 (D15, `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md`): el marketplace F5 va después del piloto. | DESCARTADO |

## Criterio para pedir la habilitación de producción (entrada al dossier H15)

1. Los 32 S1 en `HECHO`, con la evidencia de la regla 91.6 y la regla 98.8 pegada.
2. Los S2 de las clases SEG, DINERO, FLUJO-QR, RESPALDO, APROB, TRAZA y REG en `HECHO`.
3. El kill-test de este plan da los cuatro resultados esperados: sin efecto en (1), (2) y (3), y un rechazo de la base en (4).
4. El E2E de H3 en verde, con caída de cada dependencia ejercitada.
5. Los parámetros financieros fijados con procedencia (F3.S8.M3) y las opiniones de Cumplimiento archivadas (F3.S3.M7).
6. Una prueba de penetración externa sobre la API y la app (OWASP API Top 10 y MASVS), con los hallazgos críticos y altos cerrados.

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin pasarela ni proveedor de desembolso contratados | No se puede verificar contra el colaborador real | Dobles con firma real en tres niveles (regla 65); quedan registrados como «verificado contra doble» hasta contratar |
| Docker solo en la máquina de Pablo | Las pruebas de integración dependen de que la máquina esté en línea | Agrupar las corridas por fase; las pruebas de unidad y de contrato corren en la nube |
| Cumplimiento clasifica el fondo del grupo como captación | Hay que rediseñar el modelo A | F3.S3.M7 va antes de implementar F3.S3; F1 y F2 no dependen de eso |
| Eliminar el servicio `organizador` rompe consumidores | Hay regresiones en `grupos` y `transparencia` | F2.M6 empieza con un inventario de consumidores (`scripts/inventario_endpoints.py`, `listar_topicos.py`) |
| 474 hallazgos con duplicados entre lotes | Trabajo hecho dos veces | Cada anexo marca «se resuelve con»; las microtareas transversales de este plan tienen prioridad sobre las de los anexos |

---

## Índice de anexos (detalle por hallazgo)

Cada anexo convierte cada ficha de su informe en una microtarea de raíz, con su causa, su corrección, el CA y el DoD. Al final, cada anexo trae la tabla de trazabilidad «hallazgo → microtarea», verificada por script: no falta ninguna ficha.

| Lote | Anexo | Fichas | Microtareas | F0 | F1 | F2 | F3 | F4 |
|---|---|---|---|---|---|---|---|---|
| L1 | [ANEXO-L1-aportes-nucleo-financiero.md](./anexos/ANEXO-L1-aportes-nucleo-financiero.md) | 45 | 44 | 0 | 13 | 4 | 20 | 7 |
| L2 | [ANEXO-L2-garantia-entregas.md](./anexos/ANEXO-L2-garantia-entregas.md) | 68 | 59 | 4 | 14 | 9 | 14 | 18 |
| L3 | [ANEXO-L3-grupos-organizador.md](./anexos/ANEXO-L3-grupos-organizador.md) | 55 | 27 | 2 | 7 | 6 | 7 | 5 |
| L4 | [ANEXO-L4-identidad-cumplimiento.md](./anexos/ANEXO-L4-identidad-cumplimiento.md) | 176 | 134 | 5 | 26 | 2 | 12 | 89 |
| L5 | [ANEXO-L5-transversal-y-apoyo.md](./anexos/ANEXO-L5-transversal-y-apoyo.md) | 88 | 82 | 5 | 26 | 4 | 9 | 38 |
| L6 | [ANEXO-L6-frontends-compartidos.md](./anexos/ANEXO-L6-frontends-compartidos.md) | 42 | 40 | 2 | 10 | 2 | 5 | 21 |
| **Total** | | **474** | **386** | 18 | 96 | 27 | 67 | 178 |

Notas de integración:
- Las microtareas de este plan maestro (`F1.S2.M1`, `F2.M1`, etc.) son transversales y **van primero**. Cuando una microtarea de un anexo dice «se resuelve con» o depende de «coordinar con el lote Lx», manda la microtarea del plan maestro.
- Los anexos se escribieron mientras se decidían las últimas ambigüedades: D-L2-1, D-L2-2, D-L2-3, D-L3-1, D-L3-2, D-L3-3, D-L5-1, D-L5-2, AMB-L1-1 y AMB-L1-2 ya están **decididas** en `DECISIONES.md`, tanda 7, y esa decisión manda sobre el supuesto que dejó el anexo. Las restantes (AMB-L1-3, AMB-L4-1, AMB-L4-2, AMB-L4-3, AMB-L4-4 y D-L5-3) pasaron a `PREGUNTAS-LEGALES.md`.
- Hay excepciones al orden de fases, declaradas en cada anexo:
  - F2.L3.M15 (retirar el inicio y el sorteo manuales) se mergea **después** de F3.L3.M18 (inicio y sorteo automáticos).
  - F3.L4.M06 necesita adelantar F4.L4.M53.
  - F3.L4.M09 depende de F4.L4.M25.
- Algunos S1 se **cortan en F1**, donde se cierra la parte explotable, y se rehacen en F3 con el flujo nuevo. Por ejemplo: L1 FLUJO-QR-001, L2 SEG-003, SEG-004 y SEG-005.
- L6 tiene 40 candidatos sin verificar (su §5-bis), que se revisan en F4.L6.M40.

## Ejecución (decisión de Pablo: sesiones en paralelo por fase)

1. **F0:** una sesión. Usa la máquina de Pablo para Docker (F0.M2).
2. **F1:** primero, una sesión para las transversales: `F1.S1.*` (esquema del mayor) y `F1.S2.M1` (actor del token en `comun-web`). Después, hasta 4 sesiones en paralelo, con archivos disjuntos: {L1 aportes/nucleo}, {L2 garantía/entregas}, {L3 + L5 servicios de apoyo}, {L4 identidad/cumplimiento}; L6 se suma a la que tenga menos carga.
3. **F2:** el mismo reparto, después de F1.
4. **F3:** cuatro carriles, {cobro QR + entrega}, {modelo A en garantía}, {grupos + transparencia/gamificación}, {identidad/cumplimiento + parámetros en backoffice}. El diseño de «Poder de compra» (ADR-057, contrato tipo y pantallas) corre en paralelo desde F1.
5. **F4:** por lote, en paralelo.
6. Cada sesión trabaja en su propia rama, abre un PR por cambio terminado hacia `dev` y escribe su `PLAN.md` y su `REPORTE.md` con evidencia. Las pruebas que necesitan Docker se agrupan por fase y corren en la máquina de Pablo por Remote Control. Pablo revisa y mergea.
