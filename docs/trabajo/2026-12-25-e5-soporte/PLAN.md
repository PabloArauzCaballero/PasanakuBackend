# Plan — E5 · Motor de soporte: ticket desde la app, atención en el backoffice y reclamo formal

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e5-soporte-20261225` · Predecesor: ninguno
- Resultado observable: una persona abre un ticket desde Ayuda (o desde un movimiento), conversa en vivo con un operador que lo toma en `/soporte` del backoffice, y desde la misma Ayuda puede presentar un reclamo formal con número y plazo.
- Kill-test: con el servicio levantado, abrir un ticket con el token de una persona y pedir sus mensajes con el token de otra: si no da 404, o si una nota interna aparece en cualquier respuesta a la persona, esto NO está hecho.

> **Qué parte de este plan está en cada rama (2026-12-26).** H1 a H5 están en la unión para TEST. H6 llega por partes: fotos y
> audios del chat (`-h25`, ya en la unión); operación adjunta y avisos (`-h27`); «Mis reclamos» sigue en `-h2`. H7 está en `-h3` y H8 en `-h6`:
> hechos y probados ahí, para después de TEST. El simulador de pagos (#1023) tiene su plan aparte,
> `docs/trabajo/2026-12-25-e5-simulador-y-menu/`, con 12 de 12 microtareas hechas.

## Hechos (leídos en código)
| Hecho | Dónde |
|---|---|
| `conversacion.socio_comercial_id` es `NOT NULL` y su única `(cliente, socio)`; con NULL el generador emite `NULLS NOT DISTINCT`: habría **un solo** ticket por persona | `sql/10_tablas/17_conversaciones/conversacion.sql`, `scripts/generar_ddl.py` |
| Boleto de un uso, socket, latidos, fan-out por Kafka y route de Kong ya existen | `servicios/conversaciones/.../tiempo_real/`, `scripts/generar_gateway.py:110` |
| `auditoria.ticket_soporte` no la escribe ni la lee ningún servicio (solo catálogo de datos y semillas de dev) | grep del 2026-12-25 |
| `POST /reclamos/propios` existe, idempotente por `Idempotency-Key`; la app no lo usa y la pantalla no tiene enlace | `cumplimiento.yaml:573`, `pantalla_reclamo_pendiente.dart` |
| No hay lectura de reclamos propios en el contrato | `cumplimiento.yaml` |
| El calendario hábil con feriados nacionales ya está en la plataforma | `CalendarioDelCatalogo.java` |
| El token no trae el nombre del operador | `EmisorDeAcceso.java:154` |

## Estándares consultados y qué cambiaron
| Fuente | Qué pide | Cómo cambió el diseño |
|---|---|---|
| [OWASP WebSocket Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/WebSocket_Security_Cheat_Sheet.html) y [ASVS 5.0 · WebSocket](https://cornucopia.owasp.org/taxonomy/asvs-5.0/04-api-and-web-service/04-websocket) | Token en el primer mensaje, no en la URL; una conexión no es acceso ilimitado: autorizar cada acción; revalidar la sesión | El socket de soporte **solo avisa** (`ticketId`, `version`). El contenido se lee por REST, con el permiso del token en cada pedido. Una nota interna no tiene camino hacia el socket |
| [ISO 10002:2018](https://www.iso.org/standard/71580.html) y la [guía de auditoría de TC 176](https://committee.iso.org/files/live/sites/tc176/files/PDF%20APG%20New%20Disclaimer%2012-2023/ISO-TC%20176-TF_APG-CustomerComplaints.pdf) | Seguimiento, acuse, evaluación, respuesta, comunicación y cierre | Código de ticket en el acuse, historial append-only, cierre con mensaje a la persona, reapertura. Solo leí el resumen público, no la norma |
| [Ley 393](https://www.asfi.gob.bo/sites/default/files/2025-07/Ley%20N%C2%B0%20393%20de%20Servicios%20Financieros.pdf) y materiales de ASFI | Reclamo: primera instancia en la entidad, segunda en la Defensoría; 5 días hábiles según resultados de búsqueda | Ticket y reclamo separados. La app muestra el plazo **que devuelve el servidor**, no un número escrito a mano. El reglamento vigente (Libro 4°) dio HTTP 503: **sin verificar** |
| [WCAG 2.2 · 4.1.3](https://www.w3.org/WAI/WCAG22/Understanding/status-messages.html), [ARIA23](https://www.w3.org/WAI/WCAG21/Techniques/aria/ARIA23) | Mensajes nuevos anunciados sin mover el foco | `role="log"` en el hilo del backoffice, región viva en la app |
| [nginx · WebSocket proxying](https://nginx.org/en/docs/http/websocket.html) | `Upgrade` es salto a salto; `map` de `Connection`; HTTP/1.1; timeout de 60 s | `location` exacta del socket con `map` y `proxy_read_timeout` de 75 s (el servidor late cada 25 s) |

## Alcance
- IN: tablas `*_ticket` y contrato de soporte en `conversaciones`; ADR-075, CU-160, CU-161; permiso `TICKET_ATENDER`; app `pantallas/soporte` y formulario de reclamo; backoffice `rutas/soporte`; nginx del backoffice.
- OUT: `servicios/auditoria`, `servicios/identidad`, `pantallas/conversaciones`, `lib/navegacion`, archivos del PR #969, el chat cliente-negocio, el servidor de TEST. Push de «te respondieron»: lo despacha `notificaciones` (el evento queda publicado). Ver el estado de un reclamo propio: falta la operación en `cumplimiento`.
- Ambigüedades registradas (todas a confirmar con Pablo): (A1) horario y SLA: valores de PRUEBA por configuración; (A2) el SLA corre en horas de atención y se pausa mientras se espera a la persona; (A3) la prioridad la fija la categoría y solo la cambia el operador; (A4) cualquier operador con permiso puede reasignar, con motivo; (A5) retención del contenido de los tickets: sin definir, no se purga nada; (A6) se puede reasignar solo a quien usó la bandeja hace poco, porque el permiso ajeno no se puede consultar sin llamar a identidad.

## H1 — El servidor recibe, atiende y audita tickets
**CA:** Dado un participante con sesión, cuando abre un ticket y un operador lo toma y responde, entonces los dos ven el mismo hilo, nadie más lo ve y cada acto queda en el historial.
**DoD:** `./gradlew :servicios:conversaciones:check` y esquema aplicado en limpio, sin deriva.
**Estado:** HECHO

### H1.S1 — Decisión y modelo
**CA:** la decisión y las tablas existen y el esquema aplica. **DoD:** `aplicar.sql` EXIT=0 dos veces. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ADR-075, CU-160 y CU-161 | la bóveda los reconoce | `python3 scripts/verificar_boveda.py` → 0 | HECHO |
| H1.S1.M2 | Tablas y restricciones `R-TKT` | regenerar no deja diferencias y aplica dos veces | `generar_ddl.py` + `psql -f sql/aplicar.sql` ×2 → 0 | HECHO |
| H1.S1.M3 | Permiso `TICKET_ATENDER` en la semilla | SOPORTE y SUPPORT_AGENT lo tienen; segunda siembra no inserta | `sembrar.sql` ×2 + conteo | HECHO |

### H1.S2 — Contrato y casos de uso
**CA:** las operaciones responden según el contrato. **DoD:** `test` y `webTest`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contrato OpenAPI de soporte | genera la interfaz | `:servicios:conversaciones:compileJava` → 0 | HECHO |
| H1.S2.M2 | Plazo del SLA en horario de atención | cruza noche, fin de semana y feriado | `test --tests '*HorarioDeAtencion*'` | HECHO |
| H1.S2.M3 | CU-160 abrir, listar, conversar, cerrar | reintento no duplica; ajeno 404 | `test --tests '*CU160*'` | HECHO |
| H1.S2.M4 | CU-161 bandeja, tomar, reasignar, prioridad, estado, notas, historial | dos operadores toman a la vez: gana uno | `test --tests '*CU161*'` | HECHO |
| H1.S2.M5 | Adjuntos por el pipeline existente | tipo por bytes; ajeno 404 | `integrationTest --tests '*CU160*'` + recorrido real con almacén | HECHO |
| H1.S2.M6 | Matriz negativa por HTTP | 401, 403, 404 en cada operación | `webTest` | HECHO |

### H1.S3 — Tiempo real
**CA:** el aviso llega a la persona y a los operadores, y a nadie más. **DoD:** prueba con socket real. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Boleto con ámbito y marco `novedad_soporte` | una conexión de chat no recibe avisos de soporte y al revés | `test --tests '*AvisosDeSoporte*'` | HECHO |
| H1.S3.M2 | Fan-out entre réplicas por Kafka | dos réplicas, un aviso cada una | misma prueba | HECHO |
| H1.S3.M3 | (agregada) El boleto se emite con el rol real del servicio: el RLS lo negaba, también en el chat de `dev` | participante emite 201 y el socket lo canjea | `integrationTest --tests '*CU153BoletoTest'` | HECHO |
| H1.S3.M4 | (agregada) Las colas muertas de los dos oyentes de `conversaciones` entran en `listar_topicos.py` | el script lista las dos `.DLT` | `python3 scripts/listar_topicos.py` | HECHO |

## H2 — La persona pide ayuda y reclama desde la app
**CA:** Dada la pantalla Ayuda, cuando la persona elige «Hablar con soporte» o «Presentar un reclamo», entonces entiende la diferencia y completa cualquiera de los dos.
**DoD:** analyze, pruebas de widget y a11y, capturas en tres anchos y dos temas revisadas. **Estado:** HECHO
### H2.S1 — Tickets
**CA:** crear, listar y conversar con los cuatro estados. **DoD:** `flutter test`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Datos y estado (REST + avisos) | un aviso trae lo nuevo sin duplicar | `flutter test test/widget/soporte` | HECHO |
| H2.S1.M2 | Crear ticket, con contexto de operación | error conserva lo escrito; sin doble envío | `flutter test test/widget/soporte` | HECHO |
| H2.S1.M3 | Mis tickets | cargando, datos, vacío, error | ídem | HECHO |
| H2.S1.M4 | Hilo del ticket con adjuntos | envía, recibe, reintenta; cerrado no deja escribir | ídem | HECHO |
| H2.S1.M5 | Entradas desde Ayuda y desde un movimiento | los dos llevan al formulario | ídem | HECHO |
### H2.S2 — Reclamo formal
**CA:** el reclamo se ingresa y muestra número y plazo del servidor. **DoD:** `flutter test`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Formulario contra `/reclamos/propios` | misma clave al reintentar; monto exige moneda | `flutter test test/widget/soporte/reclamo_test.dart` | HECHO |
### H2.S3 — Prueba visual
**CA:** sin desborde ni texto cortado. **DoD:** capturas miradas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Capturas en 3 anchos × 2 temas | revisadas y corregidas | script de capturas | HECHO |

## H3 — El operador atiende desde el backoffice
**CA:** Dado un operador con `TICKET_ATENDER`, cuando entra a Soporte, entonces ve la bandeja, toma, responde, anota y cierra; sin el permiso no entra.
**DoD:** typecheck, lint, vitest, Playwright y capturas revisadas. **Estado:** HECHO
### H3.S1 — Pantallas
**CA:** bandeja y ficha completas. **DoD:** specs. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Ruta, menú y permiso | sin permiso no abre | `yarn test:front` | HECHO |
| H3.S1.M2 | Bandeja con filtros y vencimiento | cuatro estados y paginado | ídem | HECHO |
| H3.S1.M3 | Ficha: chat, notas, tomar, reasignar, prioridad, cierre | nota y mensaje no se confunden | ídem | HECHO |
| H3.S1.M4 | Avisos en vivo | reconecta con boleto nuevo | ídem | HECHO |
### H3.S2 — Borde y prueba visual
**CA:** el socket pasa por nginx. **DoD:** handshake 101 por nginx real. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S2.M1 | `Upgrade` en el nginx del backoffice | 101 en el socket; el resto igual | nginx real contra un servidor WebSocket | HECHO |
| H3.S2.M2 | E2E y capturas en 3 anchos × 2 temas | miradas y corregidas | Playwright | HECHO |

## H4 — Cierre
**CA:** PR a dev abierto con el reporte. **DoD:** gates en verde. **Estado:** HECHO
### H4.S1 — Integración
**CA:** el recorrido completo funciona contra el servicio real. **DoD:** guion. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Recorrido contra el servicio real por HTTP y socket | persona ↔ operador, nota no se filtra | guion con salida | HECHO |
| H4.S1.M2 | Gates del repo | verdes | scripts del CI | HECHO |
| H4.S1.M3 | REPORTE y PR | PR abierto | enlace | HECHO |

## H5 — Correcciones de la revisión R3 sobre el PR #983
**CA:** los tres P1 y los P2 de R3 no se reproducen más. **DoD:** cada uno con una prueba que falla sin el arreglo; suites, E2E y recorrido real de nuevo en verde. **Estado:** HECHO
### H5.S1 — Servidor
**CA:** el plazo no se esconde ni se pierde. **DoD:** `:servicios:conversaciones:{test,webTest,integrationTest}`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | P1-1 · esperar exige haberle escrito | sin respuesta, 422 y el plazo sigue corriendo | `*CU161PlazosTest*` | HECHO |
| H5.S1.M2 | P1-2 · cambiar prioridad conserva pausa y reapertura | subir y bajar, con pausa y reabierto | ídem | HECHO |
| H5.S1.M3 | P2-1 · mismo orden de candados al subir foto y escribir | 25 vueltas en paralelo sin interbloqueo | ídem | HECHO |
| H5.S1.M4 | P2-2 · rastro de lectura en ficha, notas e historial | una fila por lectura; la bandeja, decidida en ADR-075 §5 | `*CU161AtenderTest*` | HECHO |
| H5.S1.M5 | La foto la sirve el servicio, no un enlace a MinIO | bytes, permiso en cada pedido, sin caché | `*SoporteWebTest* *AtencionWebTest*` | HECHO |
### H5.S2 — Clientes
**CA:** lo escrito antes de conectar aparece solo. **DoD:** specs, `flutter test`, E2E y capturas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S2.M1 | P1-3 · backoffice se pone al día en cada `listo` | aparece una vez, sin pisarse con otra lectura | `ng test` | HECHO |
| H5.S2.M2 | P1-3 · app se pone al día en cada `listo` | ídem | `flutter test test/widget/soporte` | HECHO |
| H5.S2.M3 | «Esperar a la persona» pide el mensaje | obligatorio si lo último lo dijo la persona | `ng test` y E2E | HECHO |
| H5.S2.M4 | P2-5 · ningún fallo al enviar queda callado | se dice y se conserva lo escrito | `flutter test test/widget/soporte` | HECHO |
| H5.S2.M5 | P3 · «Mis tickets» no pierde las páginas abiertas con cada aviso | conserva páginas | ídem | HECHO |
### H5.S4 — Con el rol real de la base (ADR-093, lo pidió F1)
**CA:** todo `conversaciones` anda con `svc_conversaciones`, no solo con el dueño. **DoD:** suite e2e del servicio con ese rol y `verificar_rol_real.py` de #989. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S4.M1 | Las bases de prueba conectan con el rol real | 55 de 55 operaciones | `verificar_rol_real.py` (unido a `aaa6a2f2a`) | HECHO |
| H5.S4.M2 | Marcar leído en el chat con negocios daba error con el rol real | se marca y avisa | `*CU153Lectura*` | HECHO |
| H5.S4.M3 | Quitar una reacción daba error con el rol real | se quita | `*CU154Reaccionar*` | HECHO |

### H5.S3 — Cierre
**CA:** todo vuelve a pasar junto. **DoD:** recorrido real y gates. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S3.M1 | Recorrido real con los tres P1 y la foto | TODO OK | guion | HECHO |
| H5.S3.M2 | Avisos de vencimiento y «te respondieron» | declarados con dueño (P2-3) | REPORTE | HECHO |
| H5.S3.M3 | Gates y PR al día | verdes | scripts del CI | HECHO |

## H6 — Chat del negocio sin depender de publicidad (PR aparte, después del #983)
**CA:** Dado un miembro dado de alta o revocado en un socio, cuando `publicidad` lo publica, entonces entra o sale del chat, y revocarlo corta la conexión abierta. **DoD:** Kafka real y rol `svc_conversaciones`. **Estado:** HECHO
### H6.S1 — Consumidor
**CA:** idempotente y sin volver atrás. **DoD:** pruebas de integración. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M9 | La operación adjunta al ticket se confirma con su servicio dueño | si no contesta, se abre igual y el operador ve «sin verificar» | `*OperacionesDeLaPersona*`, `*CU160*`, `ng test` | HECHO |
| H6.S1.M10 | Aviso de ticket por vencer (equipo) y «te respondieron» (persona) | un aviso por hecho, sin contenido | integración en `conversaciones` y `notificaciones` | HECHO |
| H6.S1.M1 | Acordar el evento con E7 | esquema escrito | mensaje y contrato | HECHO |
| H6.S1.M2 | Consumidor de miembros que alimenta `miembro_socio_chat` | lo trae E7 en su PR (`daf92d714`), con sus pruebas; el contrato es `publicidad.miembro_de_socio_actualizado` {socioId, usuarioId, rol, activo, version} | integración con Kafka y `svc_conversaciones`, cuando entre su PR | HECHO (`bbc5a9872f`; `CU155AccesoQueSeQuitaKafkaTest` 3/3 y `CU155CambioSinAplicarKafkaTest` 6/6, Kafka real, 2026-12-27) |
| H6.S1.M3 | Revocar corta el chat abierto | no le llega el mensaje siguiente y el socket cierra con 4403; el acceso devuelto recupera lo perdido | `*CU155RevocarMiembroEnVivoTest*` (acceso y réplica reales; la fila la escribe la fixtura en lugar de E7) | HECHO |
| H6.S1.M6 | El CI de la app corre `test/conversaciones` | el job lo muestra | run de CI | HECHO |
| H6.S1.M7 | «Mis reclamos»: lectura solo de los propios en `cumplimiento` y su pantalla | ajeno no se ve | webTest e integración | HECHO (2026-12-30: ya está en `dev`; `ReclamosController.java:112`, `pantalla_mis_reclamos.dart:22`; `flutter test …/mis_reclamos_test.dart` en verde, `*CU52MisReclamos*` 3/3 y `*ReclamoPropio*` 6/6; `evidencia/cien-mis-reclamos.txt`) |
| H6.S1.M11 | Lectura adelantada de R3 y T2: rol real en la prueba de avisos, bandeja además del push, tope total al confirmar la operación, rutas de tickets en el inventario de capturas | quien no tiene push se entera igual; cuatro lecturas lentas no se suman | integración de `notificaciones`, `*OperacionesDeLaPersona*`, `inventario_test.dart` | HECHO |
| H6.S1.M12 | Los avisos de soporte cruzan por Kafka entre los dos servicios | el evento real llega a la bandeja | recorrido con los dos servicios | HECHO |

## H7 — Reclamo del negocio antes de los 7 días (PR aparte, rama `-h3`)
**CA:** Dado un negocio que entregó y un cliente que no muestra el código, cuando el negocio reclama, entonces el dinero sigue retenido, el cliente se entera y tiene 3 días hábiles para contestar, y una persona de soporte decide una sola vez a quién le corresponde. Nunca se resuelve solo.
**DoD:** suite de `conversaciones` y `notificaciones`, `ng test`, `flutter test`, capturas en tres anchos y dos temas, gates.
**Decidido por el usuario (lo transmite la orquestadora):** retenido hasta que resuelva soporte; 3 días hábiles, configurable; alarma de soporte a los 3; si no contesta, decide soporte.
**Contra dobles (regla 65):** los eventos de `publicidad` (E3) y la congelación del núcleo (E11) no existen todavía.
**Estado:** HECHO (contra dobles)

### H7.S1 — Servidor
**CA:** el caso se abre, se contesta, se resuelve y se cierra una sola vez aunque los eventos se repitan. **DoD:** integración con `svc_conversaciones`. **Estado:** HECHO (contra dobles)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Contrato de los tres eventos con E3 y E11 | nombres y campos escritos | `contratos/esquemas-eventos` y mensajes | HECHO |
| H7.S1.M2 | Tabla `reclamo_entrega` y restricción R-TKT-05 | una resolución no se reescribe; el ticket no se cierra con el reclamo abierto | `aplicar.sql` ×2, humo, deriva | HECHO |
| H7.S1.M3 | Abrir desde el evento: ticket del cliente con el plazo que fija publicidad (3 días hábiles) | repetido no abre otro; el cliente recibe aviso | `*CU162*` | HECHO |
| H7.S1.M4 | El cliente contesta en el hilo o desde su compra | pasa a revisión y corre el plazo de soporte | `*CU162*` | HECHO |
| H7.S1.M5 | Soporte resuelve NEGOCIO o CLIENTE con motivo | una vez; no antes de que conteste o venza si es a favor del negocio; no alguien de ese negocio | `*CU162*`, `*WebTest*` | HECHO |
| H7.S1.M6 | Cierre por entrega con código | cierra sin decisión; si ya se resolvió, no cambia nada | `*CU162*` | HECHO |

### H7.S2 — Pantallas
**CA:** el cliente entiende qué se le pide y hasta cuándo; el operador ve lo necesario para decidir. **DoD:** pruebas y capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S2.M1 | Backoffice: tarjeta del reclamo y diálogo para resolver | sin motivo no envía; el rechazo se explica | `ng test` | HECHO |
| H7.S2.M2 | App: el hilo explica el reclamo, el plazo y que no se puede cancelar | se ve y se puede contestar | `flutter test test/widget/soporte` | HECHO |
| H7.S2.M3 | Capturas miradas | tres anchos, dos temas | guiones de capturas | HECHO |
| H7.S2.M4 | Regresión y reporte | todo en verde | suites y gates | HECHO |
| H7.S2.M5 | Conectar con `publicidad` y el núcleo reales | el caso completo, con el dinero | recorrido con los tres servicios, cuando existan los eventos de E3 y la congelación de E11 | HECHO (2026-12-30: publicidad, conversaciones y nucleo-financiero reales: devolución y pago, con el asiento 2.1.01 / 2.3.02 por 45,00; `../2026-12-30-cien-por-ciento/compras/evidencia/recorrido_reclamo.txt` 41/41) |
| H7.S2.M6 | «¿No fuiste vos?» abre un ticket de seguridad con el tema elegido | ruta fija `/soporte/tickets/nuevo/seguridad` | `flutter test test/widget/soporte` | HECHO |

| H6.S1.M5 | Los adjuntos del chat también se sirven por el servicio | ídem H5.S1.M5 | webTest | HECHO |

## H8 — Respuestas guardadas y encuesta al cerrar (PR aparte, rama `-h6`)
**CA:** Dado un ticket atendido, cuando se cierra, entonces la persona puede decir cómo la atendieron y el equipo lo ve; y dado un operador que contesta lo mismo seguido, entonces parte de un texto del equipo sin que nada se envíe solo.
**DoD:** suite de `conversaciones`, `ng test`, `flutter test`, capturas en tres anchos y dos temas, gates. **Estado:** HECHO
**Decidido (lo transmite la orquestadora, 2026-12-25):** la encuesta es opcional, sin push y la ve el equipo; las respuestas las usa quien atiende, y crearlas, cambiarlas o archivarlas es de la jefatura de soporte, con historial. El permiso lo siembra E13; el nombre `RESPUESTA_SOPORTE_EDITAR` es propuesta mía.

### H8.S1 — Servidor
**CA:** una sola calificación por ticket; nadie pisa el cambio de otro. **DoD:** integración con PostgreSQL. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Tablas `encuesta_ticket` y `respuesta_guardada`, R-TKT-06 y R-TKT-07 | la base rechaza lo que el servicio no deja | `aplicar.sql` ×2 en base limpia, humo | HECHO |
| H8.S1.M2 | `calificarMiTicket` | solo cerrado y contestado; repetir no cambia nada; ajeno 404 | `*CU160CalificarAtencionTest*` | HECHO |
| H8.S1.M3 | `listarRespuestasGuardadas`, `guardarRespuesta`, `archivarRespuesta` | título único, versión y tope | `*CU161RespuestasGuardadasTest*` | HECHO |
| H8.S1.M5 | Permiso propio para cambiarlas e historial de versiones | un agente recibe 403; cada cambio deja una fila y el reintento no | `*CU161RespuestasGuardadasTest*`, `*RespuestasWebTest*` | HECHO |
| H8.S1.M6 | El permiso sembrado y asignado a una jefatura | con la semilla real, la jefatura entra y el agente no | recorrido con la semilla de E13 | HECHO (`8d68b9499f`; `RespuestasConLaSemillaWebTest`: con la semilla real la jefatura entra y el agente recibe 403) |
| H8.S1.M4 | Matriz negativa por HTTP | 401 y 403 en cada operación | `*RespuestasWebTest*` | HECHO |

### H8.S2 — Pantallas
**CA:** se entienden y no pierden lo escrito. **DoD:** pruebas y capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S2.M1 | Backoffice: pantalla de respuestas y su entrada en el menú | crear, cambiar, archivar, buscar | `ng test` | HECHO |
| H8.S2.M2 | Backoffice: elegir una al responder, y ver la encuesta | se suma al borrador, no se envía | `ng test` | HECHO |
| H8.S2.M3 | App: encuesta en el ticket cerrado | sin estrellas no manda; si falla, lo escrito sigue | `flutter test test/widget/soporte` | HECHO |
| H8.S2.M4 | Capturas miradas | tres anchos, dos temas | guiones de capturas | HECHO |

## H9 — El reclamo de entrega lo decide una persona y lo confirma otra (lote D, 2026-12-27)
**CA:** Dado un reclamo abierto, cuando quien atiende propone a quién le corresponde el dinero, entonces no se publica nada hasta
que otra persona, con un permiso que ya autoriza devoluciones, lo confirma; y nada dice «pagado» antes del pago.
**DoD:** suites de `conversaciones` y `publicidad`, `ng test`, `flutter test` de soporte, aplicar el esquema dos veces.
**Decidido por el dueño (lo transmite la orquestadora, 2026-12-27):** va antes de conectar `publicidad`. **Estado:** HECHO (2026-12-30: `conversaciones` 285 de integración, `publicidad` 699, `ng test` soporte 53/53 y el recorrido real; repetido sobre la unión, salida en `evidencia/h9-suites-20261230.txt`)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H9.S1.M1 | Propuesta, confirmación y rechazo en `conversaciones`, con la precondición en la escritura y en la base | quien propone no confirma; un agente común recibe 403 | `*CU162*`, `*ReclamoDeEntregaWebTest*` | HECHO — `conversaciones`: 64 unitarias, 149 web, 280 de integración, 0 fallas |
| H9.S1.M2 | Backoffice: propuesta pendiente, confirmar y rechazar; app y backoffice sin «se le paga» | se ve quién falta; ningún texto afirma un pago | `ng test`, `flutter test test/widget/soporte` | HECHO — `ng test` soporte 46/46; `flutter test test/widget/soporte` 79/79 |
| H9.S1.M3 | `publicidad` abre el reclamo (congela en el núcleo y publica) | sin congelación no sale evento; repetir no abre otro | `*ReclamoDeEntrega*` de `publicidad` | HECHO — contra el doble del núcleo: `publicidad` 195 unitarias, 235 web, 601 de integración, 0 fallas |
| H9.S1.M4 | `publicidad` consume la resolución una vez y la ejecuta en el núcleo | el mismo mensaje dos veces mueve una vez | `*ReclamoDeEntrega*` de `publicidad` | HECHO — misma corrida; `CU162ReclamoDeCompraTest` prueba la decisión duplicada y el núcleo caído |
| H9.S1.M5 | Confirmar pide el segundo factor atado al reclamo y su importe | sin paso, o de otro reclamo u otro monto, se rechaza | `*SegundoFactorDeReclamo*`, `*CU162*`, `ng test` soporte | HECHO — `conversaciones`: 64 unitarias, 149 web, 280 de integración, 1 de memoria, 0 fallas |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E3 cambia `conversaciones` a la vez | conflictos | archivos y tablas nuevas; en los compartidos, solo agregados |
| Una nota interna llega a la persona | fuga grave | tabla aparte, sin evento con contenido, prueba dedicada |
| Horario y SLA sin definir | promesa falsa | parámetros de prueba declarados; la app no promete hora exacta |

SIMULACION-65 (solo H7.S2.M5, 2026-12-27): contrato `publicidad.reclamo_de_entrega_*` contra un doble en `conversaciones`,
`CU162*` 11/11 — aceptado: abre y resuelve; limite: evento dos veces, fuera de orden, dos resoluciones a la vez; invalido:
evento ilegible o incompleto y 409 ([salida](../2026-12-27-cierre-recorridos/evidencia/dobles.txt)). El doble no mueve dinero:
el recorrido con los tres servicios sigue sin hacer.
