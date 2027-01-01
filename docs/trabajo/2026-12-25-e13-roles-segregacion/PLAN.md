# Plan — Roles raíz, segregación de funciones y padrón enmascarado (E13)

- Fecha: 2026-12-25 · Rama: `claude/e13-roles-segregacion-20261225` · Repos: este · Predecesor: #993 (E12) · ADR-095 · Revisa: R6
- Resultado observable: cada área entra con su rol, ve los datos de otras personas enmascarados y nadie puede juntar dos funciones incompatibles, ni por pantalla ni por la base.
- Kill-test: `CU08SegregacionEnLaBaseTest`, que corre con `svc_identidad`. Si un caso no se rechaza, esto no está hecho.

## Alcance
- IN: catálogo de roles, permisos y pares; asignación y excepciones; padrón, revelación y descargas; avisos a Sistemas; revisión de accesos; sus pantallas.
- OUT: autenticador e invitación (E12), cuatro ojos de ERP (E14), registro de asientos (E15), servidores, TEST y fusiones.
- Hallazgos, matriz y decisiones técnicas: [INVENTARIO-Y-MATRIZ.md](INVENTARIO-Y-MATRIZ.md).
- Ambigüedades: D-1 a D-8 de ese documento, a confirmar con el usuario (`DECISION_REQUIRED`). Supuesto mientras tanto: la recomendación escrita ahí.

## Entregas
Orden pedido por la orquestadora el 2026-12-25. **Parte A** (primer pase, obligatoria antes de producción): H1.S2.M1 a M3, H1.S2.M6, H1.S3, H2.S1.M1,
H2.S1.M2, H2.S1.M6, H3.S1.M1 a M3 y H1.S1.M4. **Parte B**: el resto, con D-1 a D-8 provisorias. No se le quita ninguna capacidad a los dos
superadministradores sin el sí del usuario.

## H0 — Inventario y propuesta
**CA:** Dado el pedido, cuando la orquestadora lee la propuesta, entonces sabe qué hay, qué falta y qué tiene que decidir el usuario.
**DoD:** documento y evidencia en la rama. **Estado:** HECHO

### H0.S1 — Propuesta
**CA:** hallazgos con ruta y dudas con recomendación. **DoD:** los tres archivos existen. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Inventario de roles, permisos y puertas | Cada hallazgo tiene archivo o conteo | `evidencia/*.txt` con la salida | HECHO |
| H0.S1.M2 | Roles raíz, matriz y dudas | 14 roles, 11 reglas y 8 dudas con recomendación | leer `INVENTARIO-Y-MATRIZ.md` | HECHO |

## H1 — Nadie junta funciones incompatibles
**CA:** Dado un operador, cuando se le quiere dar un rol que completa un par, entonces el servidor y la base lo rechazan, salvo excepción vigente aprobada por otra persona.
**DoD:** pruebas con `svc_identidad` y matriz negativa por rol en verde. **Estado:** HECHO (2027-01-01): sus microtareas están hechas y la CI pasa

### H1.S1 — Catálogo
**CA:** ningún rol de personal junta un par. **DoD:** prueba sobre la semilla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ADR-095 y casos de uso | La decisión y sus alternativas están escritas | `scripts` de control de la bóveda en verde | HECHO |
| H1.S1.M2 | Permisos nuevos, pares y concesiones corregidas | Ningún rol interno junta un par | prueba de semilla en verde; segunda corrida inserta 0 | HECHO (2026-12-30: con D-1 y D-2 aplicadas ningún cargo junta las filas 1 a 5 (`CU08MatrizFilasUnoACincoTest.java`), las 7 y 8 siguen sembradas y la segunda siembra inserta 0; [evidencia](evidencia/h1s1-catalogo-con-d1-d2.txt). Las filas 1 a 5 no se cargan en `par_incompatible`: impedirían que una cuenta tenga dos cargos, pregunta abierta al dueño. D-1 solo se aplica con dos personas en Seguridad y una en Tesorería) |
| H1.S1.M3 | Duplicados fuera de las asignaciones nuevas | No se ofrecen, y las asignaciones vigentes siguen valiendo | `integrationTest` de roles asignables | HECHO (2026-12-30: `RISK_MANAGER`, `COMPLIANCE_MANAGER`, `COMPLIANCE_ANALYST`, `AUDITOR_READONLY` y `SUPPORT_AGENT` no se ofrecen ni se dan (`CU08DuplicadosSinAsignarTest`), y la siembra de arranque no los invita. `ADMIN_PLATAFORMA` se sigue ofreciendo: con D-1 decidida es administrador general y tiene 15 permisos que `SUPER_ADMIN` no, no es un duplicado; [evidencia](evidencia/h1s1-catalogo-con-d1-d2.txt)) |
| H1.S1.M9 | Cargo `DIRECCION` para aprobar metas de tableros | Solo él tiene `TABLERO_META_APROBAR`; sin dinero ni personas | `integrationTest` con la semilla real | HECHO (2026-12-27: `CargoDireccionRepositorioTest` PASS) |
| H1.S1.M4 | Permisos de tablero por área, para E16 | Cada área lee el suyo; `AUDITORIA_LEER` sigue igual hasta que E16 cambie sus rutas | prueba de semilla | HECHO |
| H1.S1.M5 | `MARKETING` crea campañas y `MARKETING_MANAGER` las aprueba | Ninguno tiene los dos permisos | `SegregacionDeFuncionesTest` | HECHO |

### H1.S2 — Rechazo en servidor y base
**CA:** ningún camino de escritura evita la regla. **DoD:** kill-test rechazado. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Consulta de conflictos ya existentes | Lista los casos sin escribir nada | correrla sobre datos con un conflicto sembrado | HECHO |
| H1.S2.M2 | Disparador en la base | La base rechaza cada caso del kill-test | `integrationTest` con rol real | HECHO |
| H1.S2.M3 | Dos asignaciones simultáneas | Entra una sola | prueba de concurrencia real | HECHO |
| H1.S2.M4 | Excepción temporal con segunda persona | Sin aprobación o vencida, se rechaza | `integrationTest` | HECHO (2026-12-27: tabla `excepcion_segregacion`, `par_incompatible.admite_excepcion` para las filas 7 y 8, disparador R-SEG-21 y 5 endpoints. Identidad: `test` 361, `webTest` 282, `integrationTest` 774 con los 5 de `CU08ExcepcionTemporalTest`, `contractTest` 26, sin fallos; después `--tests` de excepciones y `RolesControllerWebTest` PASS. `aplicar.sql` y siembra dos veces sobre una base con datos, salida 0. La pantalla es M5) |
| H1.S2.M6 | Dos personas para dar un rol `ALTO` o `CRITICO` | Con una sola persona queda pendiente | `integrationTest` | HECHO |
| H1.S2.M7 | El despliegue y el arranque comprueban al dueño del control | Sin `BYPASSRLS`, el guion no escribe nada e identidad no levanta | `probar_duenio_del_esquema.sh` y `ArranqueControlDeAccesosTest` | HECHO |
| H1.S2.M8 | Quien aprueba ve quiénes reciben un permiso y aprueba para esos | Si cambian los titulares, se rechaza, también con cambios simultáneos | `CU135QuienesRecibenTest` y capturas miradas | HECHO |
| H1.S2.M9 | Medir un aviso no frena el hecho | Con la métrica rota, el acto ocurre | `CU134ControlesDeLecturaTest` y `MetricasPorInstanciaBarridoTest` | HECHO |
| H1.S2.M5 | Pantalla de asignación y excepciones | Muestra el conflicto antes de enviar | prueba de pantalla y capturas miradas | HECHO (2026-12-30: el diálogo muestra el choque y no deja enviar; pedido y bandeja de excepciones; `aviso-de-conflicto.ts`, `visual-segregacion.e2e.ts` 12/12 y capturas miradas; [evidencia](evidencia/h1s2m5-h1s3m3.txt)) |

### H1.S3 — Puertas por permiso
**CA:** ninguna ruta interna pide un código de rol. **DoD:** barrido en verde. **Estado:** HECHO (2027-01-01): ninguna ruta interna pide un código de rol

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Barrido que detecta rutas que piden un rol | Falla con una ruta nueva de ese tipo | `RutasPorRolContratoTest` | HECHO |
| H1.S3.M2 | Conciliar separado de acreditar | Tesorería recibe 403 al conciliar; Contabilidad, al acreditar | `QuienConciliaLaCustodiaWebTest` y `BilleteraControllerWebTest`, con los permisos sembrados | HECHO |
| H1.S3.M3 | Resto de las rutas, por servicio y con su dueña | La lista del barrido queda vacía | `testBarrido` | HECHO (2027-01-01), con el criterio cambiado por decisión del dueño («Dejarlas con su motivo», ver la nota bajo la tabla): las 16 menciones están en `rutas-por-rol.txt`, cada una con su motivo; una mención nueva (también otra aparición de un cargo ya listado en la clase), una línea sin motivo o una línea agregada al registro hacen fallar `contractTest`. Subir el techo en el mismo cambio no lo frena la prueba, lo frena la revisión del diff. Nadie gana ni pierde accesos. [prueba de que falla](../2027-01-01-cierre-decisiones/evidencia/rutas-por-rol-mutaciones.txt) |
| H1.S3.M4 | Cuatro rutas de `organizador` piden permiso | Entran los mismos roles que antes, más los equivalentes que decidió la orquestadora | `RutasConvertidasContratoTest` y `webTest` | HECHO |
| H1.S3.M5 | Ocho rutas de `cumplimiento` piden permiso | Entran los mismos roles que antes, más los equivalentes que decidió la orquestadora | `RutasConvertidasContratoTest` y `webTest` | HECHO |
| H1.S3.M6 | Qué tarea no puede terminar cada rol, y cuál no puede terminar nadie | Un caso nuevo hace fallar la prueba; la lista solo se achica | `tareas-por-rol.spec.ts` | HECHO |
| H1.S3.M7 | Ninguna ruta de un servicio de dinero pide un cargo | Falla con una nueva, esté o no en la lista | `RutasPorRolContratoTest` | HECHO |
| H1.S3.M8 | Quien puede resolver una solicitud de ingreso llega y la resuelve, salvo que sea parte del grupo | Quien participa u organiza recibe el rechazo, con el rol real | `CU68AdmisionTest` y `CU68AceptarIngresoTest` | HECHO |
| H1.S3.M9 | Se abre la pantalla de lo que el rol ya puede hacer | De las 24, quedan solo las de `SUPER_ADMIN` (D-1, D-2) | `tareas-por-rol.spec.ts` | HECHO |
| H1.S3.M10 | Tarifario y reglas automáticas piden otra persona para entrar en vigencia (condición 95) | Quien lo definió no lo pone en vigencia | `integrationTest` con rol real | HECHO |
| H1.S3.M11 | Operaciones que ningún cargo debe tener: permiso propio marcado «sin asignar a propósito» con su motivo, y retiro de `RETIRO_APROBAR` | Falla si alguien lo asigna sin quitar la marca | `contractTest` sobre la siembra | HECHO (`-h25`) |
| H1.S3.M12 | Segunda persona para dar de alta un proveedor de pagos, procesar inversiones y sustituir administradores (PRODUCCIÓN) | Con una sola persona no se completa, tampoco directo en la base | `integrationTest` con rol real | HECHO (`-h26`, `-h27` y `-h28`; solo servidor, sin pantalla) |
| H1.S3.M13 | El alta de un proveedor de pago funciona con un pedido correcto (condición 129) y ningún contrato pone un límite que el servidor no sabe validar | 201 con la fila en la base; lo que no entra, 400 con su campo | `AltaDeProveedorDePagoWebTest`, `verificar_contratos_limites.py --self-test` y pedido real por la entrada | HECHO |
| H1.S3.M14 | Los cargos equivalentes llegan a las mismas operaciones | Siete rutas piden un permiso en vez del cargo | `webTest` de transparencia, cumplimiento y notificaciones | HECHO |
| H1.S3.M15 | Auditar no escribe: generar un estado financiero es solo de Contabilidad | Los dos auditores reciben 403 al generar y pueden encontrar los generados | `ErpControllerWebTest` y el listado de E14 | HECHO (`-h23`, unida al listado de E14) |
| H1.S3.M16 | Errores de quien llama que salían como 500, y tutoriales para todo el personal | Sin archivo 400, formato no disponible 406; siete cargos guardan su avance | `FormatosDelPedidoWebTest`, `TutorialesWebTest` y pedido real | HECHO |
| H1.S3.M17 | Asignar un rol sin permisos lo avisa (`MERCHANT_OPERATIONS` sigue sin ninguno, D6) | El aviso aparece solo con ese rol | `ng test` y capturas miradas | HECHO |
| H1.S3.M18 | `SUPPORT_MANAGER` | Atiende y edita respuestas guardadas; no toca dinero | siembra y `contractTest` | HECHO (`8d68b9499f`; siembra ×2, `:servicios:identidad:contractTest` y `webTest` en verde, `matriz-de-roles.spec.ts`) |
| H1.S3.M19 | Generar cuotas a mano: se repite sin duplicar, pide un motivo y queda registrado (PRODUCCIÓN) | Dos pedidos dejan las mismas cuotas y dos filas en la bitácora; sin motivo, 400 | `CU21CalendarioTest` y `CalendarioWebTest` | HECHO (`-h29`) |
| H1.S3.M20 | Una sola bandeja para lo que espera a otra persona, con rechazo y motivo | Seis clases; tres anchos y dos temas; sin permiso, la sección no aparece | `visual-segunda-persona.e2e.ts` y capturas miradas | HECHO |
| H1.S3.M21 | Un pedido viejo de cambio de administrador no revive | Tras ir y volver, no se lista ni se aprueba, tampoco en la base | `CU68SustitucionRechazadaTest` | HECHO |
| H1.S3.M22 | Un pedido de cambio de administrador vence a los 7 días (provisional), se avisa a quien lo pidió y cada pedido muestra su antigüedad | Vencido no se decide, tampoco en la base; un solo aviso | `CU68PedidoVencidoTest`, `CU80PedidoVencidoTest` | HECHO |

**H1.S3.M3, decisión del dueño (2027-01-01): «Dejarlas con su motivo».** El CA de la tabla se conserva como estaba («La lista del barrido queda vacía»); desde esta decisión la fila exige que cada mención que quede tenga su explicación y que la lista solo pueda achicarse.

**Texto anterior de H1.S3.M3, se conserva:** A MEDIAS (2026-12-30): anda: ninguna ruta pide un cargo y una nueva hace fallar el build (`RutasPorRolContratoTest`, `testBarrido` PASS). No cumple el CA: la lista del barrido no quedó vacía, tiene 18 menciones que no abren rutas, cada una con su motivo. Falta: quitarlas de la lista o que el dueño del plan cambie el CA; [evidencia](evidencia/h1s2m5-h1s3m3.txt)

### H1.S4 — Respuesta a una autoridad, con dos personas
**CA:** Dado un requerimiento, cuando una persona prepara la respuesta, entonces solo otra la aprueba, y el plazo avisa antes de vencer.
**DoD:** pruebas con `svc_cumplimiento` y capturas miradas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | La base y el servicio exigen dos personas (R-UIF-15) | Se rechaza la misma persona, también directo en la base; los oficios viejos piden dos firmas nuevas | `CU45DosPersonasRolRealTest` | HECHO |
| H1.S4.M2 | Pantalla de preparar y aprobar, con el plazo a la vista | Tres anchos y dos temas | `visual-requerimientos.e2e.ts` y capturas miradas | HECHO |
| H1.S4.M3 | Alarma antes de que venza el plazo | La alarma existe con su guía | `testBarrido` | HECHO |
| H1.S4.M4 | El plazo no se corre y un oficio sin responder no se archiva | La base lo rechaza con el rol del servicio | `CU45DosPersonasRolRealTest` | HECHO |
| H1.S4.M5 | Se aprueba el contenido, no solo la dirección: guardar el hash de la respuesta | Cambiar el archivo se nota | `integrationTest` | HECHO (2026-12-30: columna `hash_respuesta`, R-UIF-15 en la base, `cumplimiento` 6.0.0 y las dos pantallas; `RequerimientoRepositorio.java`, `huella-de-archivo.ts`. `cumplimiento` 1005 pruebas sin fallos con el caso «otro archivo»; [evidencia](evidencia/h1s4m5-huella-de-la-respuesta.txt). El archivo no se guarda: se guarda su SHA-256) |

## H2 — Se ve todo, enmascarado
**CA:** Dado el administrador general, cuando abre cualquier pantalla, entonces carga y ningún dato personal o financiero viaja completo.
**DoD:** barrido de respuestas y recorrido real. **Estado:** A MEDIAS: las microtareas de S1 y S2 están hechas; falta el recorrido real del administrador general pantalla por pantalla mirando las respuestas de red

### H2.S1 — Padrón y lectura general
**CA:** padrón con búsqueda, filtros y páginas, sin dato completo en la red. **DoD:** pruebas web e integración. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Correo y teléfono del personal enmascarados | La respuesta no contiene el dato sembrado | `webTest` | HECHO |
| H2.S1.M2 | Búsqueda que no permite adivinar | Un fragmento no encuentra; sin resultados queda rastro; hay límite | `integrationTest` | HECHO |
| H2.S1.M6 | Tope de búsquedas por persona | Pasado el tope responde 429 | `integrationTest` | HECHO |
| H2.S1.M7 | Las fotos de identidad las abre solo Cumplimiento, con motivo; la administración ve al titular ofuscado (condición 116) | Con los permisos sembrados, los demás cargos reciben 403 | `QuienVeElDocumentoWebTest` y `CU02MotivoDeLecturaTest` | HECHO |
| H2.S1.M8 | La bitácora de eventos no muestra ni guarda documentos, cuentas, teléfonos ni correos | Se tapan al leer y al escribir; la fila guardada no cambia | `CUBitacoraDeAccesosTest` y corrida real de los que escriben | HECHO |
| H2.S1.M9 | No decide una identidad quien no puede ver el documento | `ADMIN_PLATAFORMA` y `SUPER_ADMIN` reciben 403 al decidir | `QuienVeElDocumentoWebTest` en -h19 | HECHO (2026-12-29, decisión 6 del dueño: `kyc` 3.0.0; `QuienVeElDocumentoWebTest` y `AutorizacionNegativaTest` en verde) |
| H2.S1.M10 | Al unir #1098 de E17: fecha de nacimiento y edad se omiten sin `DOCUMENTO_IDENTIDAD_VER`; la ficha dice «no tenés permiso», no «no consta», y la decisión avisa que no se puede ver si es menor | Con los permisos sembrados, los demás cargos no las reciben | `QuienVeElDocumentoWebTest` y prueba de pantalla | HECHO |
| H2.S1.M3 | Descarga enmascarada y con rastro | El archivo no trae el dato y hay una fila por persona | `integrationTest` | HECHO (2026-12-27: `POST /identidad/participantes/exportaciones`, mismo permiso y mismo tope horario que la búsqueda; `CU134DescargaDelPadronTest` con `svc_identidad` y `DescargaDelPadronWebTest` PASS en la corrida completa de `identidad`) |
| H2.S1.M4 | `LECTURA_GENERAL` | Abre las lecturas y recibe 403 en toda escritura | matriz negativa por rol | HECHO (2026-12-30: 38 consultas de `identidad`, `auditoria` y `notificaciones`, lista en `lecturas-generales.txt`; matriz en `SabanaDeSeguridadWeb.java` sobre todos los servicios y `LecturaGeneralContratoTest` PASS; [evidencia](evidencia/h2s1m4-lectura-general.txt). No abre búsquedas, datos reservados ni consultas de otros lotes) |
| H2.S1.M5 | Pantalla del padrón | Los cuatro estados, tres anchos y dos temas | capturas miradas | HECHO (2026-12-27: filtro por estado, páginas por cursor y descarga; `padron.spec.ts` PASS y `visual-padron.e2e.ts` con servidor simulado, 4 estados × 3 anchos × 2 temas, capturas miradas) |

### H2.S2 — Revelar
**CA:** ver un dato pide permiso, motivo y segundo factor, vence y avisa. **DoD:** pruebas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Vencimiento de la revelación | Vencida, hay que volver a pedirla | `integrationTest` con reloj fijo | HECHO (2026-12-27: `venceEn` a los 15 min, D-3 provisorio; `CU134VencimientoDeRevelacionTest` con reloj fijo y `revelar-y-proponer.spec.ts` PASS. Sin captura del aviso en pantalla) |

## H3 — Sistemas se entera siempre
**CA:** Dado un cambio de acceso o una revelación, cuando ocurre, entonces cada superusuario recibe un correo, o aparece una alarma visible.
**DoD:** recorrido con un servidor de correo local que falla y se recupera. **Estado:** HECHO (2027-01-01): [recorrido con el correo caído y repuesto](evidencia/h3-h4-correo-recorrido.txt) y H3.S1.M3

### H3.S1 — Correo obligatorio
**CA:** no se puede apagar. **DoD:** pruebas de `notificaciones`. **Estado:** HECHO (2027-01-01): sus microtareas están hechas y la CI pasa

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Correo registrado como canal verificado | El aviso no queda suprimido | recorrido real identidad → Kafka → notificaciones | HECHO (2026-12-30: identidad publica el correo confirmado y notificaciones lo registra como canal verificado; 28 avisos de acceso salieron a los dos superusuarios; [recorrido](evidencia/h3-h4-correo-recorrido.txt)) |
| H3.S1.M2 | Destinatarios de Sistemas en cada aviso | Invitación, rol, alta, baja y revelación les llegan | `integrationTest` | HECHO |
| H3.S1.M3 | Reintento y alarma si no sale | El fallo agotado se ve en el backoffice | correo local caído | HECHO (2027-01-01): visto en el backoffice contra los servicios reales, corrida 53172303161 ([salida](../2027-01-01-tareas-sueltas/evidencia/aviso-agotado.txt)) |
| H3.S1.M4 | Fallas críticas y pendientes, con E6 y E10 | Una alerta crítica llega una sola vez | duplicado del mismo evento | HECHO (rama `claude/e13-aviso-superusuarios-20261225`; el evaluador es de E6) |

**Texto anterior de H3.S1.M3, se conserva:** A MEDIAS (2026-12-30): anda: reintentos, agotado a cola muerta, ALR-16 y el aviso que devuelve `GET /notificaciones/avisos-internos`. Falta: verlo en la pantalla del backoffice contra el servicio real, que es lo que pide el CA; solo se miró la API. [recorrido](evidencia/h3-h4-correo-recorrido.txt)

## H4 — Accesos revisados y usuarios de arranque
**CA:** Dada una revisión, cuando se da de baja un acceso, entonces la sesión abierta deja de servir.
**DoD:** recorrido con sesión viva. **Estado:** HECHO (2027-01-01)

### H4.S1 — Revisión y siembra
**CA:** se sabe quién tiene qué y desde cuándo no lo usa. **DoD:** pruebas y recorrido. **Estado:** HECHO (2027-01-01)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Accesos sin uso y constancia de revisión | El informe los separa y guarda quién revisó | `integrationTest` | HECHO (2026-12-30: sección `SIN_USO` con el último ingreso y constancia append-only (R-SEG-37), en `CU08RevisarAccesos.java` y «Revisión de accesos»; `CU08RevisarAccesosTest` PASS; [evidencia](evidencia/h4s1m1-sin-uso-y-constancia.txt). El plazo de 30 días es provisorio (D-6) y no suspende a nadie) |
| H4.S1.M2 | Revocar corta siempre la sesión | La petición siguiente recibe 401 | recorrido real | HECHO |
| H4.S1.M3 | Siembra de los 14 roles raíz, sobre la de #993 | 14 invitados; la segunda corrida, 0 | `integrationTest` y correo local | HECHO (2026-12-30: 14 invitados por correo al doble de Gmail y 0 en la segunda corrida; `CU197SiembraTest` PASS; [recorrido](evidencia/h3-h4-correo-recorrido.txt). D-7 quedó decidida el 2026-12-27) |
| H4.S1.M4 | Recorrido con el servidor en marcha, un usuario por cargo | Ningún cargo entra donde la siembra y el código no lo dejan | `evidencia/recorrido-por-cargo.py` y su salida | HECHO |
| H4.S1.M5 | Cada cargo termina sus tareas principales de punta a punta, desde la pantalla | La tarea queda hecha en la base | recorrido real por cargo | HECHO (2027-01-01): de los 37 cargos, 36 hicieron su tarea desde la pantalla y MERCHANT_OPERATIONS no tiene ninguna por decisión del dueño (`../2026-12-31-final-recorridos/`, `../2027-01-01-pantalla-cobranza/evidencia/`). La tarea de cada cargo se eligió por sus permisos; falta que Operaciones confirme la tarea |
| H4.S1.M11 | Cargar la ficha a una cuenta interna que no la tiene, entre dos personas y nadie sobre sí mismo | Queda la ficha y su rastro | `integrationTest` y prueba de pantalla | HECHO (2026-12-30: `SolicitudesDeFicha.java`, R-SEG-38 y la sección «Cuentas sin ficha» de Revisión de accesos; `CU08SolicitudDeFichaTest` y `cuentas-sin-ficha.spec.ts` PASS; [evidencia](evidencia/h4s1m11-ficha-entre-dos.txt)) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Quitar permisos a `SUPER_ADMIN` deja a alguien sin entrar a algo | Alto | Primero existe el rol que toma la función; después se quita |
| El disparador rechaza bases que ya tienen conflictos | Alto | H1.S2.M1 antes de activarlo |
| Archivos de otras sesiones | Medio | Pedir el cambio a la dueña y seguir contra un doble |
| #993 sin fusionar toca los mismos archivos de identidad | Medio | Apilar sobre su rama |
