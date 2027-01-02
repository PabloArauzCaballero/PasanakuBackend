---
tags:
  - moc
  - arquitectura
titulo: "Arquitectura — decisiones y su motivo"
fecha_revision: 2026-08-18
---

# Arquitectura de AportaYa

> **Qué es esta carpeta.** Las decisiones técnicas del sistema, una por documento,
> cada una con **el motivo por el que se tomó** y lo que la revertiría. No describe
> cómo se ve el código: describe por qué el código es así y qué se rompe si alguien
> lo cambia sin leer esto.

La cadena completa del proyecto es:

```
Norma → Caso de uso → Restricción → Modelo → Esquema → Arquitectura → Código
```

[[Cumplimiento]] · [[_CasosDeUso]] · [[Restricciones]] · [[_Entidades]] · `sql/` ·
**esta carpeta** · el repositorio de aplicación.

Las seis primeras capas ya existen y mandan. La arquitectura **no puede
contradecirlas**: solo elige con qué herramientas se sostienen.

## La decisión en una línea

> **Java 21 y Spring Boot 3 en catorce servicios, uno por módulo de la bóveda, sobre
> un único PostgreSQL 16 con un esquema por servicio; Flutter para la app y Angular
> para el backoffice y el sitio público.**

El razonamiento completo —incluidas las alternativas evaluadas y por qué perdieron—
está en [[Stack]]. El motivo por el que son catorce y no uno está en
[[ADR-014 Arquitectura de servicios]].

> [!important] Cambio de rumbo del 2026-08-16
> Las trece primeras decisiones se tomaron para un backend **TypeScript en un solo
> despliegue**. El proyecto pasó a **Spring Boot con microservicios** para que los
> carriles de trabajo concurrente tengan propiedad exclusiva de un desplegable entero
> y el conflicto de merge deje de evitarse por convención.
>
> **Diez ADR quedaron superados y se conservan.** No se borran ni se editan: quien
> lea la decisión nueva tiene que poder ver qué se decidió antes y por qué cambió.

## Decisiones vigentes

| # | Decisión | Elección | Supera a |
| --- | --- | --- | :-: |
| [[ADR-014 Arquitectura de servicios\|014]] | Cuántos servicios y dónde está el límite de cada uno | Catorce servicios, uno por módulo; el libro contable entero en uno | — |
| [[ADR-015 Lenguaje, runtime y framework\|015]] | Lenguaje, runtime y framework de los servicios | Java 21 · Spring Boot 3 · MVC con hilos virtuales | 001 |
| [[ADR-016 Acceso a datos con jOOQ\|016]] | Cómo habla el código con las 306 tablas | jOOQ generado desde la base viva · **JPA prohibido** | 002 |
| [[ADR-017 Propiedad de datos por servicio\|017]] | Si se parte la base y cómo | Un clúster, un esquema y un rol por servicio; FK cruzadas conservadas | — |
| [[ADR-018 Outbox transaccional y mensajería\|018]] | Efectos externos, eventos entre servicios y cron | Outbox en PostgreSQL · relevo a Kafka · ShedLock | 003 |
| [[ADR-004 Frontend\|004]] | App del participante y backoffice | Expo + React/Vite · **superada por 044** | 044 |
| [[ADR-019 Dinero con BigDecimal\|019]] | Cómo viaja un importe por el sistema | `BigDecimal` dentro de `Dinero`; cadena decimal en JSON | 005 |
| [[ADR-020 Contratos OpenAPI primero\|020]] | Contrato entre servicios y con los clientes | OpenAPI escrito primero; servidor y clientes generados | 006 |
| [[ADR-021 Sesión, RLS y pooling\|021]] | Identidad de la sesión hasta la base, con catorce pools | `SET LOCAL` en la transacción · el token del usuario cruza la red | 007 |
| [[ADR-022 Comunicación entre servicios\|022]] | Cómo se llaman entre sí y qué pasa si algo queda a medias | Gateway sin lógica · Resilience4j · saga orquestada | — |
| [[ADR-023 Composición atómica en Java\|023]] | Cómo se descompone el código, front y back | Átomos, moléculas y organismos · verificado con ArchUnit | 009 |
| [[ADR-024 Autenticación y sesión distribuida\|024]] | Cómo se autentica y cómo llega la identidad a la base | `identidad` emite · los trece validan la firma localmente | 010 |
| [[ADR-027 Infraestructura de mensajería en el modelo\|027]] | Dónde viven el outbox, la idempotencia de consumo, el estado de saga y ShedLock | Cuatro tablas por esquema, generadas por plantilla · `comun` documentado | — |
| [[ADR-028 Mecánica de saga\|028]] | Cómo se ejecuta, recupera y compensa una saga | Orquesta el servicio del hecho · barredor con ShedLock · compensación por reverso · intervención manual a cuatro ojos | — |
| [[ADR-029 Catálogo legible por todos los servicios\|029]] | Cómo lee un servicio los umbrales, límites y tarifas que no posee | `catalogo` con lectura universal · vigencias insertadas con doble control | — |
| [[ADR-030 Revocación de sesión y validación de respaldo\|030]] | Cómo se propaga una revocación y qué pasa en el arranque en frío | Tema compactado directo (excepción única al outbox) · `GET /sesion/validez` · propagación ≤ 5 s medida | — |
| [[ADR-031 Lecturas, réplica y rol auditor\|031]] | Qué se lee de la réplica, quién cruza esquemas y con qué huella | Dos excepciones enumeradas · `BYPASSRLS` compensado con registro obligatorio · rezago con umbral | 011 |
| [[ADR-032 Aplicación del esquema\|032]] | Cómo llega `sql/` a una base, en efímero y en producción | `psql aplicar.sql` único mecanismo · diferencia revisada a cuatro ojos · Flyway descartado | — |
| [[ADR-025 Empaquetado y despliegue de los servicios\|025]] | Cómo se empaqueta y se pone en producción | Una imagen por servicio · manifiestos generados · migración como trabajo aparte | 012 |
| [[ADR-026 Pruebas de un sistema distribuido\|026]] | Qué se considera probado | JUnit 5 + Testcontainers · contrato entre servicios · prueba de saga | 008 |
| [[ADR-013 Respaldo y continuidad\|013]] | Qué se respalda y cómo se prueba que sirve | Punto en el tiempo + ensayo de restauración obligatorio | — |
| [[ADR-033 Puertos y adaptadores\|033]] | Dónde vive lo que está afuera y cómo se elige su implementación | Puerto en `dominio/puertos/` · adaptadores en `infraestructura/adaptadores/` · el local por omisión | — |
| [[ADR-034 Almacenamiento de archivos\|034]] | Dónde van los archivos y qué se guarda en la columna | Adaptador local en disco · clave de objeto, nunca una URL pública | — |
| [[ADR-035 Canales por defecto\|035]] | Por qué canal avisa la plataforma mientras no haya contrato | Bandeja interna + correo, con push como aviso · WhatsApp y SMS apagados | — |
| [[ADR-036 Android primero\|036]] | En qué orden se construyen las dos plataformas móviles | Android primero · iOS por pase de paridad, por bloque de pantallas | — |
| [[ADR-037 Alta disponibilidad y balanceo\|037]] | Cuántas réplicas, qué se replica abajo y cómo se reparte la carga | Tres niveles de criticidad · ninguno con menos de 2 réplicas · el tope de escalado atado al pool | — |
| [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida\|038]] | Cómo entra un operador al backoffice y cómo recupera el acceso si lo pierde | Dos factores en todo acceso · TOTP, nunca SMS · recuperación aprobada por otra identidad · lo hace cumplir la base | — |
| [[ADR-039 Sin efectivo · la plataforma no opera dinero físico\|039]] | Si la plataforma opera dinero en efectivo por corresponsales | No: solo ingreso electrónico y salida a cuenta bancaria · `CU-57` obsoleto · dos tablas retiradas | — |
| [[ADR-040 Fronteras de transparencia, reputación y riesgo\|040]] | Cómo cruzan la frontera de servicio la transparencia, la reputación y el riesgo | Proyección local por eventos en vez de llamadas · el átomo del sorteo baja a `plataforma` con su protocolo público · `CU-97` se parte en dos servicios · la restricción efectiva vive en `identidad` | — |
| [[ADR-041 Sitio público · el tercer producto\|041]] | Si existe una tercera superficie sin sesión y con qué se construye | Sí, tercer producto · **estático por omisión**, SSR declarado página por página · enmienda ADR-004 · el *con qué* lo enmienda 044 | — |
| [[ADR-042 Política de rastreadores de IA\|042]] | Qué agentes automáticos pueden leer el sitio y para qué | Búsqueda sí, entrenamiento no · `/verificar/` y `/publico/` fuera del índice para todos · `robots.txt` generado y con prueba | — |
| [[ADR-043 Capa web probada con MockMvc\|043]] | Cómo se prueba la capa web, y quién hace cumplir `@Permiso` | Corte MVC (`@WebMvcTest`) con dobles del caso de uso, en el corredor `webTest` y **sin Docker** · sábana de seguridad por servicio · `GuardiaDePermiso` autoriza en tiempo de petición · extiende ADR-026 | — |
| [[ADR-044 Frontend en Angular y Flutter\|044]] | Con qué se escriben la app, el backoffice y el sitio | **Flutter** para la app · **Angular** para las dos superficies web (SSR híbrido en el sitio) · tokens y clientes **generados** para los dos mundos · Prism como único simulado · Shorebird para parches · supera 004, enmienda 041 | 004 |
| [[ADR-045 Tutoriales interactivos como datos\|045]] | Cómo se enseña a usar AportaYa desde adentro de AportaYa | Los tutoriales son **datos**, no código · un motor compartido por las dos superficies web (`packages/tutoriales`) y otro en la app, con el mismo modelo · el elemento se marca con `data-tutorial-id` · el progreso detrás del puerto `AlmacenDeProgreso` · el motor viaja perezoso | — |
| [[ADR-046 Alcance de la idempotencia\|046]] | Qué identifica una reserva de idempotencia, y qué operaciones adoptan el helper | Identidad completa **`(usuario_id, operacion, clave_idempotencia)`**, nunca solo la clave · `exigirNueva` compara el hash del cuerpo: mismo hash finalizado → replay (`200`), mismo hash sin finalizar → `409` en proceso, otro hash → `409` conflicto · vencida o con una respuesta transitoria (`≥500`) se reutiliza la fila · solo adoptan el helper las operaciones con efecto financiero o irreversible | — |
| [[ADR-049 Doble aprobación de retiros\|049]] | Cómo se exige la doble aprobación de un retiro grande, y por qué no alcanza con el CHECK de la base | `EstadoDeRetiro` (enum puro) decide `AUTORIZADA` vs `EN_REVISION` según umbral · `ck_retiro_doble_aprobacion` y la aplicación exigen la segregación solicitante≠aprobador **por separado**, deliberadamente · el `UPDATE` condicionado por estado reemplaza al lock explícito en la carrera entre aprobadores | — |
| [[ADR-052 Decisiones adoptadas por delegación del dueño\|052]] | Ocho decisiones delegadas que el endurecimiento dejó abiertas | Vendedor cobra `precio − cargos` y la plataforma ingresa los cargos · admisión humana `true` en producción y `false` en TEST · sustitución de administrador **manual** · CU-18 con **solo sí/no** y límite de consultas · el grupo **se abre solo** al confirmarse el precio · QR **fuera** del pago a proveedor · autorizante y aprobador **del token** · las billeteras las abre `nucleo-financiero` **al evento** · *pendiente de ratificación* | — |
| [[ADR-053 Rediseño bancario de la app\|053]] | Cómo se ve y cómo se mueve la app del participante | Dirección **«Banca Verde Profunda»** · el **verde de marca es la acción** y el **naranja queda solo para la urgencia de pago** · Bricolage e Instrument · íconos **Lucide** fijados en `3.1.20` · pestaña central «QR» · movimiento que respeta «reducir movimiento» · enmienda 044 | — |
| [[ADR-054 Grupos sin organizador humano\|054]] | Quién puede abrir un grupo y quién lo opera; reemplaza el «No» de ADR-051 D-12 (D1…D10, aceptadas por el dueño 2026-10-31) | **Grupos autogestionados** (`es_autogestionado = true`, `organizador_id NULL`) operados por la plataforma: el creador es **anfitrión**, no organizador · el **enlace es la admisión** en `MANUAL_POR_INVITACION` · **inicio y sorteo automáticos** (R-GRP-20) · si no llega al 75 % en la fecha límite, **`CANCELADO` y devolución íntegra automática** · emparejamiento (CU-68 §5-7) también sin organizador, con admisión humana por interruptor · organizador habilitado solo para profesionales · **sin columna nueva**: `es_autogestionado` × `tipo_conformacion` × `visibilidad` · límites por catálogo, ningún número nuevo · *pendiente de ratificación de Cumplimiento (R-ORG-06, titularidad por proveedor) y Legal (reglamento)* | — |
| [[ADR-055 Sin aprobaciones en el circuito\|055]] | Qué pasos del circuito aprueba una persona y cuáles avanzan solos (decisiones de Pablo, 2026-11-21) | **Ninguna aprobación en el circuito**: cobro solo por webhook firmado (sin comprobante manual), admisión solo por invitación con requisitos verificados en el servidor, sin organizador (el **creador** administra la configuración con límites y no toca dinero), inicio y sorteo automáticos (sin llenar a la fecha límite decide el creador), disolución automática por mora con umbral, cobertura con el fondo del grupo, entrega y retiros automáticos con controles, KYC por proveedor · **cuatro ojos reales** (dos tokens) solo en reembolsos, reversos, cierre de billetera, PEP/LFT/UIF, autoridad, descargo/apelación y parámetros · *pendiente de aprobación de Pablo en el PR* | 049 y 054 (parcial), 052 DD-2 |
| [[ADR-056 Tu garantía vuelve y la puntualidad vale plata\|056]] | Quién cubre al que no paga, qué vale la puntualidad, a dónde va el recargo y cómo se cobra la comisión (modelo A + D, decisiones de Pablo, 2026-11-21) | **Fondo del grupo** en cuenta segregada, nunca de la empresa · cobertura automática al vencer la gracia, con **subrogación** · al cierre vuelve a cada uno su aporte; lo incobrable se compensa primero con la devolución del moroso y el resto lo absorben solo los que cumplieron · **orden de turnos por nivel** y sorteo dentro del nivel · **recargo al fondo del grupo** (o a quien esperó si el fondo no alcanzó), anulable con contra-asiento · «Grupo perfecto»: menos aporte al fondo en el ciclo siguiente · residuo de a un centavo por nivel · **comisión de porcentaje único** en el mismo QR, línea aparte · parámetros obligatorios sin valor por defecto, en el backoffice con **cuatro ojos** y vigencia **solo para grupos nuevos** · plan de cuentas *a validar con el contador* | 051 |
| [[ADR-057 Poder de compra · dónde vive el comercio aliado\|057]] | Dónde vive el comercio aliado de la fase 5 «Poder de compra» (solo diseño) | **Sin servicio nuevo**: el comercio aliado es un módulo `alianzas` dentro de `publicidad` (extiende `socio_comercial`) · el canje y el pago al comercio son un **destino de la entrega** en `entregas`, después de escanear · la opción de recibir el dinero existe siempre · la comisión la paga el comercio, vía `tarifas` · **sin dinero real ni tablas** hasta la opinión legal **L-11** y un comercio firmado | — |
| [[ADR-058 Integración con proveedores externos\|058]] | Cómo entra cualquier proveedor externo (pasarela, desembolso, banco, KYC, listas, titularidad, mensajería, facturación, central de riesgo, comercios, infraestructura) | **Un marco común** (RM-01 a RM-20): puerto propio y adaptador que declara capacidades · clave de idempotencia de la operación · **ingreso común de webhooks firmado siempre** · un timeout no es un fallo · salud medida y conmutación · **candado por código** sin contrato vigente ni sandbox aprobado · doble en tres niveles · **segundo proveedor obligatorio** para cobro y desembolso · SMS, push y correo, sin WhatsApp · enmienda 035 | — |
| [[ADR-059 Orden de cobro por calificación\|059]] | Cómo se decide el orden de cobro de un grupo (decisión del usuario 2026-12-01/02) | **Por la calificación interna**, no por sorteo: mejor puntaje primero, **sin historial al final**, empate por fecha de ingreso · se **congela al iniciar** (CU-137), con foto inmutable del puntaje por cupo (`calificacion_turno`, R-GRP-21) · `transparencia` lo expone solo al servicio de grupos, con timeout, circuito y fallo limpio · cada uno ve **solo su** calificación · **inamovible**: sorteo, permuta y subasta → 410 · los grupos ya sorteados conservan su orden · la última firma ya no conforma el grupo | 056 (parcial: «sorteo dentro del nivel») · 054/055 (parcial: «sorteo automático») |
| [[ADR-060 Kong OSS DB-less reemplaza a Spring Cloud Gateway\|060]] | Qué es la entrada pública y cómo reparte entre réplicas (decisión de Pablo, 2026-12-02) | **Kong Gateway OSS 3.9.1 DB-less** con la config **generada** por `scripts/generar_gateway.py`: una route por prefijo, `jwt` RS256 con el JWKS de identidad, `rate-limiting` en Redis, `cors`, `correlation-id`, `opentelemetry`, upstreams `round-robin` (§9) con healthchecks activos y pasivos; NGINX de borde retirado (AMB-3) | — |
| [[ADR-061 Debezium descartado\|061]] | Si se agrega CDC (Debezium) entre PostgreSQL y Kafka | **No**: el outbox transaccional con relevo ya da atomicidad hecho + evento y entrega al menos una vez, con `OutboxE2ETest` en verde · Debezium sumaría un clúster con *slots* de replicación y publicaría la forma de la tabla (98.1.5) · se revisa por frescura del outbox, costo del *polling* o tablas sin caso de uso · *pendiente de confirmación de Pablo* | — |
| [[ADR-062 Vault descartado por ahora\|062]] | Si se agrega Vault/OpenBao para los secretos | **No por ahora**: secretos como variables de entorno de Coolify, validados al arrancar, con inventario y rotación ensayada · el *unseal* sería una operación sin dueño en un solo VPS · **vence**: revisión obligatoria antes de dinero real, al pasar a más de un host, por auditoría de lectura, incidente o credenciales dinámicas · *pendiente de confirmación de Pablo* | — |
| [[ADR-063 mTLS y service mesh descartados por ahora\|063]] | Cómo se autentica una llamada entre servicios | **JWT RS256 validado por cada destino** (cuenta de servicio `SERVICIO_*` o token del usuario), sin mTLS ni mesh · medido: sin credencial, firma ajena o cabecera sin firmar → 401 · llamadas que no actúan por una persona usan **cuenta de servicio** · se revisa al pasar a más de un host o Kubernetes · *pendiente de confirmación de Pablo* | — |
| [[ADR-064 Registro de esquemas de eventos\|064]] | Cómo se versionan y protegen los esquemas de los eventos de Kafka | **Confluent Schema Registry 7.7.1** (misma línea que el broker), perfil `esquemas` sin puerto publicado · **JSON Schema** extraído del código (`Map.of` literal → `contratos/esquemas-eventos/`, nunca a mano) · subject `aportaya.<tipo>-value` con **BACKWARD por subject** · modelo cerrado: campo opcional nuevo pasa, campo quitado o tipo cambiado → 409 · licencia Confluent Community (no OSI), uso interno permitido: *decisión de Pablo 2026-12-03*; Karapace como reemplazo documentado | — |
| [[ADR-070 Servicio conversaciones\|070]] | Dónde vive el chat cliente ↔ socio del marketplace (D9) | **Servicio nuevo `conversaciones`** (módulo 17, esquema propio): ciclo de vida de datos, escala y riesgo propios (regla 98.7) · socio y producto por API de publicidad con timeout y breaker · miembros del socio por réplica con versión (Ola 2), doble mientras tanto · push por evento a notificaciones, sin contenido · sin dinero · *pendiente de confirmación de Pablo* | — |
| [[ADR-071 Protocolo de tiempo real de conversaciones\|071]] | Cómo se conecta, ordena y reanuda el chat en vivo | **WebSocket `aportaya.chat.v1` por Kong** con **boleto de un uso y 60 s** (hash en base, nunca token en la URL) · `secuencia` por mensajes y `version` por cambio, asignadas con la fila bloqueada · `idCliente` idempotente · reanudación por versión desde `evento_conversacion` · fan-out entre réplicas por Kafka · *pendiente de confirmación de Pablo* | — |
| [[ADR-065 Socios · saldo por socio, roles y portal\|065]] | Dónde viven el saldo, el retiro, los roles y el portal de los socios del marketplace | **cuenta `SOCIO_COMERCIAL` por socio** (del mayor) · **retiro = retiro de billetera de CU-11** en nucleo-financiero, bandera apagada en producción (L-11) · rol global `ANUNCIANTE` + **rol por socio en el vínculo** (ADMIN/VENTAS/ATENCION) · KYB en publicidad, cribado en cumplimiento · `apps/portal-socios` · *pendiente de confirmación de Pablo en las ambigüedades A2* | — |
| [[ADR-072 Retiro del organizador profesional\|072]] | Qué hace el servicio `organizador` tras D25 | **Se queda reducido** (automatización, estado para `publicidad`, CU-93 a confirmar); el creador con KYC administra sin custodia. Propuesta, pendiente de Pablo |
| [[ADR-075 Motor de soporte\|075]] | Dónde vive el ticket de soporte y cómo llega en vivo | **En `conversaciones`, con tablas propias** · el socket solo avisa y el contenido se lee por REST con el permiso de cada pedido · notas internas en tabla aparte · un ticket no es un reclamo · horario y SLA de prueba, *pendientes de Pablo* | — |
| [[ADR-091 Libro de asientos del backoffice\|091]] | Dónde se lee el libro y cómo se encuentra lo que falta | **En `nucleo-financiero`**, dueño del mayor · el control parte de los **movimientos** y distingue «falta» de «todavía no genera asiento» · la entrega se cruza en el backoffice · exportar exige más que leer · *pendiente de confirmación del usuario* | — |
| [[ADR-076 Sin hilos virtuales y arranque sin broker\|076]] | Qué hilos usan HTTP, consumidores y tareas en Java 21, y qué pasa sin Kafka | **Hilos de plataforma**; los oyentes arrancan cuando el broker contesta; readiness no depende de Kafka (enmienda a ADR-015) | — |
| [[ADR-088 Motor de enlaces dentro de publicidad\|088]] | Dónde viven los enlaces cortos con QR | **Módulo de `publicidad`**, sin servicio nuevo · código al azar, destino editable · fuera de la lista permitida lo aprueba otra persona · 302 sin caché · dominio por configuración · *pendiente de confirmación: dominio, lista y roles* | — |
| [[ADR-089 Paginas de enlaces con versiones inmutables\|089]] | Cómo se publican las páginas de enlaces | Borrador y **versiones inmutables**, bloques de texto plano, misma aprobación que los enlaces · *pendiente de confirmación: dominio y roles* | — |
| [[ADR-090 Registro propio de errores de los clientes\|090]] | Dónde y cómo se registran los errores de la app y las webs | **En `auditoria`, sin el mensaje del error**, ruta pública con topes. Propuesta, pendiente del usuario |
| [[ADR-092 Primer autenticador, códigos de respaldo e invitaciones\|092]] | Cómo activa su autenticador un operador que todavía no puede abrir sesión, y qué pasa si pierde el teléfono | **Permiso opaco de un uso** (no una sesión) tras clave y código al correo · diez códigos de respaldo de 120 bits con hash · recuperación que el dueño puede frenar · siembra por invitación. Propuesta |
| [[ADR-093 Las pruebas corren con el rol real de la base\|093]] | Con qué rol de base corren las pruebas de integración | **El código bajo prueba con `svc_*` y la sesión real** (`ComoElServicio`); el dueño solo para fixturas · la persona lee y el servicio escribe como sistema tras validar · sin `FOR UPDATE` en append-only · control en CI por operación (`verificar_rol_real.py`) | — |
| [[ADR-094 El rescate de una inversión devuelve capital propio\|094]] | Con qué plata se paga un rescate | **Solo el capital de esa orden** (`R-BIL-39`, en la base) · el rendimiento queda pendiente hasta que conste recibido · invertir viene apagado · *cuenta y reconocimiento, a decidir por Contabilidad* | — |
| [[ADR-095 Segregación de funciones garantizada en la base\|095]] | Dónde se garantiza que nadie reúna funciones incompatibles | **En la base** (`R-SEG-21`), por los dos caminos y con cambios simultáneos; el servicio avisa antes. Quitar acceso nunca se rechaza. Propuesta | — |
| [[ADR-097 El extracto sale del libro y se comprueba sin decir de quien es\|097]] | Cómo se emite un extracto y cómo lo comprueba un tercero | **Desde el libro, en una sola foto, y solo si cierra** · código al azar con su huella en la base · la comprobación pública no dice de quién es ni cuánto · el archivo no se guarda | — |
| [[ADR-098 Motor de tableros del negocio\|098]] | Tableros del negocio con serie, metas, avisos y descarga, sin que se pueda deducir a nadie | **Se amplía `auditoria`** · cada servicio calcula lo suyo · las áreas ven una publicación por mes · las metas las aprueba Dirección | Servicio de tableros aparte |
| [[ADR-099 Recuperación de clave de la persona\|099]] | Cómo vuelve a entrar quien olvidó su clave, sin abrirle la puerta a otro | **Código de un solo uso al correo ya confirmado**, respuesta que no dice si la cuenta existe, aviso por todos los canales y 24 h sin sacar plata; sin correo, vía asistida con dos personas |
| [[ADR-100 Código del celular por WhatsApp con OpenWA-OTP\|100]] | Cómo confirma su celular quien no usa correo | **Código por WhatsApp con una pasarela propia en red interna**, apagado por omisión, con topes en nuestra base; solo para el código de verificación |

## Decisiones superadas

Se conservan como expediente. **Ninguna manda**; se leen para entender qué cambió.

| # | Decía | La supera |
| --- | --- | --- |
| [[ADR-001 Lenguaje y runtime\|001]] | TypeScript · Node 22 · NestJS/Fastify | [[ADR-015 Lenguaje, runtime y framework\|015]] |
| [[ADR-002 Acceso a datos\|002]] | Kysely con tipos introspectados | [[ADR-016 Acceso a datos con jOOQ\|016]] |
| [[ADR-003 Trabajos, outbox y planificador\|003]] | Graphile Worker en la misma base | [[ADR-018 Outbox transaccional y mensajería\|018]] |
| [[ADR-005 Dinero y decimales\|005]] | `numeric` como string + `decimal.js` | [[ADR-019 Dinero con BigDecimal\|019]] |
| [[ADR-006 Contratos y validación\|006]] | Zod compartido, OpenAPI derivado | [[ADR-020 Contratos OpenAPI primero\|020]] |
| [[ADR-007 Sesión, RLS y pooling\|007]] | `SET LOCAL` + PgBouncer, un solo proceso | [[ADR-021 Sesión, RLS y pooling\|021]] |
| [[ADR-008 Pruebas\|008]] | Vitest + Testcontainers, cinco niveles | [[ADR-026 Pruebas de un sistema distribuido\|026]] |
| [[ADR-009 Composición atómica\|009]] | Los cuatro niveles en carpetas de TypeScript | [[ADR-023 Composición atómica en Java\|023]] |
| [[ADR-010 Autenticación y sesión\|010]] | Autenticación dentro de un único proceso | [[ADR-024 Autenticación y sesión distribuida\|024]] |
| [[ADR-012 Empaquetado y despliegue\|012]] | Imágenes Node para API y worker | [[ADR-025 Empaquetado y despliegue de los servicios\|025]] |
| [[ADR-011 Lecturas y réplica\|011]] | Réplica repartida sin decidir permisos; refresco "desde el worker" | [[ADR-031 Lecturas, réplica y rol auditor\|031]] |
| [[ADR-051 Garantía del pozo, comisión y autogestión\|051]] | La empresa respalda el faltante con una reserva por ciclo; comisión como cargo separado; sin grupos sin organizador | [[ADR-056 Tu garantía vuelve y la puntualidad vale plata\|056]] |
| [[ADR-050 Rate limiting distribuido en el borde\|050]] | Rate limiting en Spring Cloud Gateway (`RedisRateLimiter`, `KeyResolver` y filtros propios) | [[ADR-060 Kong OSS DB-less reemplaza a Spring Cloud Gateway\|060]] (el corte por tasa en Redis, fallando cerrado, se mantiene) |
| [[ADR-086 Avisos comerciales al teléfono\|086]] | Cómo se mandan y miden los avisos comerciales al teléfono | En `notificaciones`, con el permiso en `identidad`, dos personas, una fila por destinatario y «sin medición» donde nadie informa — **propuesta** | — |
| [[ADR-087 Anuncios que gestiona alguien que no es de sistemas\|087]] | Cómo arma un anuncio alguien que no es de sistemas y qué se mide | `/anuncios` en `publicidad`, lugares y públicos de lista cerrada, sin enlaces externos y «sin medición» con cero vistas |

## Documentos de referencia

| Documento | Responde |
| --- | --- |
| [[Método de arquitectura]] | **Cómo se diseña siempre**: los ocho pasos, dónde vive cada garantía, señales de mal diseño |
| [[Estructura del repositorio]] | Dónde vive cada archivo y por qué el nombre lleva `CU-NN` |
| [[Flujo de una transacción]] | Qué pasa, en orden, entre la petición y el `COMMIT` — y qué pasa cuando cruza servicios |
| [[Entornos y despliegue]] | Cómo se aplica el esquema, se siembra y se opera |
| [[Prompts/_Prompts\|Prompts generalistas]] | Los tres prompts —general, backend, frontend— que imponen la composición atómica |
| [[Lineamientos adoptados y descartados]] | Qué se tomó de los lineamientos externos y qué se eliminó por contradecir la bóveda |
| [[Procedimiento de desarrollo]] | Cómo se construye un flujo entero —contrato, backend, app, humo— y qué lo cierra |
| [[Contrato de implementación para IA]] | Las reglas duras contra la invención: fuentes de verdad, prohibiciones y defaults |

## Cómo se usa esta carpeta al programar

1. Lee el caso de uso y sus restricciones (skill `implementar-desde-boveda`).
2. Sigue el [[Método de arquitectura]], sin saltar pasos.
3. Lee el ADR de la capa que vas a tocar. Si tu diseño lo contradice, **el ADR gana**
   hasta que alguien escriba uno nuevo que lo supere. **Si el ADR está marcado como
   superado, no manda: manda el que lo superó.**
4. Usa la skill de la tecnología correspondiente: `back-spring`, `datos-jooq`,
   `trabajos-outbox`, `movil-flutter`, `web-angular`, `web-backoffice`.
5. Las reglas que valen para todas: `arquitectura-atomica`, `codigo-limpio`,
   `contratos-api`, `dinero-decimal`, `pruebas-cu`, `entorno-monorepo`, y
   `revision-codigo` antes de fusionar.

## Cuándo se escribe un ADR nuevo

Cuando la decisión sea **cara de revertir**: cambia la forma del código en muchos
lugares, ata a un proveedor, o afecta cómo se garantiza una restricción. Un ADR no
se edita para cambiar de opinión: se escribe uno nuevo que **supera** al anterior y
el viejo queda marcado como superado, con la fecha. La historia de por qué se
decidió algo es evidencia, y en este proyecto la evidencia no se borra.

> El cambio del 2026-08-16 es el ejemplo grande de esta regla: diez decisiones
> superadas de una vez, ninguna borrada.

## Ver también

[[Stack]] · [[Index]] · [[Restricciones]] · [[_CasosDeUso]]
