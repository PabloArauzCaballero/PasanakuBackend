> **AVANCE: 65 / 65 — 100 %.** Al 2027-01-01; H1.S3.M3 con el criterio cambiado por decisión del dueño.

# Reporte — Roles raíz y segregación de funciones (E13)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · PR abiertos sin correr controles: #1066, #1067, #1068 y #1082, que los trae a los tres; F1 da el turno
- Peldaño: `TESTED`. Con todos los servicios levantados se probaron el recorrido por cargo y lo de `-h20`; nada en TEST.

| Rama | Commit | Qué trae | Revisión de R6 |
|---|---|---|---|
| `-h2` | 5aac5b99c | La base rechaza funciones incompatibles; identidad comprueba al dueño del control al arrancar | **Aprobada** |
| `-h6` (sobre #993) | f6a2fe65a | Contacto enmascarado, tope de búsquedas, avisos, permisos nuevos y control de rutas por rol | **Aprobada** |
| `-h5` | 156c9f8cc | Segunda persona para roles de riesgo alto, también en el alta | **Aprobada** |
| `-h9` | dd421336a | Quien aprueba ve quiénes reciben un permiso | **Aprobada** |
| `-h7` | 7a6298572 | Cuatro rutas de `organizador` piden permiso | **Aprobada** |
| `-h8` | 63108ab50 | Ocho rutas de `cumplimiento` piden permiso | **Aprobada** |
| `-h10` | dd1be1ac8 | Dos personas para responder a una autoridad, y aviso de plazo | **Aprobada** |
| `-h11` | 4c7130dae | Qué tarea no puede terminar cada rol | **Aprobada** |
| `-h12` (con `-h5`, unida a E14) | 282f9922f | Acreditar, conciliar y cerrar el día piden su permiso; Tesorería ya no concilia. Es #1082 | **Aprobada** la unión |
| `-h13` (sobre `-h10`, `-h11` y `-h12`) | a539adb2c | El resto de las rutas de dinero, tarifas e ingreso a grupos; se abren las pantallas que faltaban | **Aprobada** |
| `-h14` (sobre #978 de E8) | 6fa88d77b | `MARKETING` y `MARKETING_MANAGER` | **Aprobada** |
| `-h15` (sobre `-h13`) | 1b10c18fd | Dos personas para poner en marcha un tarifario o una regla automática; mostrador sin el motivo de una medida; CU-49 por funciones | **Aprobada** |
| `-h16` (sobre `-h12`, para TEST) | 41c120afc | Las fotos de identidad las abre solo Cumplimiento, con motivo | **Aprobada** por R4 y R6 |
| `-h18` (sobre `-h16`, para TEST) | 4793d86eb | La bitácora tapa documentos, cuentas, teléfonos y correos | **Aprobada** por R4 y R6 |
| `-h20` (sobre `-h12`, para TEST) | 01eb73241 | Alta de proveedores de pago, control de contratos y errores que salían como 500 | **Aprobada** |
| `-h21` (`-h20`, `-h16`, `-h18` y #1098 de E17) | cc5a9f754 | La unión para TEST; la edad solo la ve quien puede ver el documento | **Aprobada** por R4 |
| `-h22` (sobre `-h21`) | 3eec6ae3a | Cargos equivalentes, aviso de rol sin permisos y bitácora sin frenos | **Aprobada** |
| `-h23` (sobre `-h22`, unida a E14) | af371d9d6 | Auditoría no genera estados financieros y encuentra los ya generados | **Aprobada** en cc4ce49f4; falta mirar el último commit, que corrige una descripción |
| `-h24` (`-h22` con `-h15`) | 5fa6c8347 | La unión de la línea de TEST con la de producción | Sin pedir |
| `-h25` (sobre `-h24`) | 593a0fb7a | Lo que ningún cargo debe tener lo dice el catálogo; los tres permisos de confirmar | Sin pedir |
| `-h26` (sobre `-h25`) | 75d0bf872 | A un proveedor de pago lo activa otra persona | Sin pedir |
| `-h27` (sobre `-h26`) | 8971ec12d | Devengar y reintentar inversiones a mano lo aprueba otra persona | Sin pedir |
| `-h28` (sobre `-h27`) | ba9946974 | Al administrador de un grupo lo cambian dos personas | Sin pedir |
| `-h29` (sobre `-h28`) | d1f1be72b | Generar cuotas a mano pide un motivo y queda en la bitácora | Sin pedir |
| `-h30` (sobre `-h29`) | d40b47eb7 | Listas, rechazo y motivo para las tres segundas personas; permiso de compra grande, sin cargo | Sin pedir |
| `-h31` (`-h30` y `-h16` de E5) | 243671f1e | La bandeja única, y las observaciones de R6 sobre `-h29`, que había rechazado | **Aprobada** |
| `-h32` (sobre `-h31`, con el `-h16` nuevo de E5) | 6dba41eb8 | Revocar o quitar un permiso cierra las sesiones; rechazo de reembolsos y comisiones en la bandeja | Pedida |
| `-h33` (sobre `-h32`, con E5 en b224b895e) | 7d98c8e87 | Vencimiento de los pedidos, antigüedad en la bandeja y siembra de TEST corregida | Pedida |
| `claude/e13-roles-test-20261225` (`-h23` y `-h13`, sobre #1162) | 644fd0352 | **La unión para TEST.** Probada entera en el servidor y en el frente; falta Flutter. `evidencia/decima-tanda.txt` | Pedida |
| `claude/e13-corrida-9-20261225` | e3e709858, más este reporte | **La unión de las corridas 8 y 9 para TEST.** Qué trae y qué se corrigió: `evidencia/union-8-y-9.txt` | Pedida |
| `claude/e13-aviso-superusuarios-20261225` (sobre `dev`, para TEST) | 3fec37e42 | Las alarmas críticas llegan por correo a los superusuarios (condición 173) | **Aprobada** por R4; falta la unión que dé F1 |
| `-h19` (sobre `-h18`) | 18b1c09a4 | Preparada: no decide una identidad quien no ve el documento | No se integra hasta que decida el usuario |

Cada rama va sobre la anterior, salvo `-h2`, que va sobre `dev`, y las que dicen otra cosa. Todas tienen `dev` en 48186822b; desde `-h6`, también #993 en 95a4a1553.
Orden de entrada: #993, `-h2`, `-h6`, `-h5`, `-h9`, `-h7`, `-h8`, `-h10`, `-h11`, `-h13`. `-h12` puede entrar apenas esté `-h5`, y `-h14` cuando esté #978. `-h3` y `-h4` entran dentro de `-h6`.

## Cierre del 2026-12-30

El número sale de las filas de [PLAN.md](./PLAN.md). Las secciones de abajo son las de sus fechas y no se reescribieron.

### A medias
| ID | Qué anda | Qué no anda y qué falta | Dónde quedó |
|---|---|---|---|
| H1.S3.M3 | Ninguna ruta pide un cargo; una nueva hace fallar el build | La lista del barrido tiene 18 menciones que no abren rutas y el CA la pide vacía | `RutasPorRolContratoTest`; `evidencia/h1s2m5-h1s3m3.txt` |
| H3.S1.M3 | El fallo agotado llega a cola muerta, dispara ALR-16 y se lee por la API | Falta verlo en la pantalla del backoffice contra el servicio real | `evidencia/h3-h4-correo-recorrido.txt` |

### Pendiente
H2.S1.M4, H4.S1.M1, H4.S1.M5 y H4.S1.M11: TODO, como dice el plan.

### Pregunta para el dueño
Los pares de funciones incompatibles quedan como están. ¿Se cambia alguno? Esta unión no los toca.

## 2026-12-27 · D-1 y D-7 decididas y aplicadas

Detalle en `INVENTARIO-Y-MATRIZ.md` §6-bis. La siembra necesita dos personas activas en Seguridad y una en Tesorería; dados los
cargos, volver a correr `psql -v ON_ERROR_STOP=1 -f sql/60_semillas/sembrar.sql`. Orden de despliegue: `aplicar.sql`, siembra, servicios.

- Prueba: `CU08GuardaDeAdministradoresTest`, 5 sin fallos; `aplicar.sql` y siembra dos veces sobre una base con datos, salida 0;
  `probar_con_el_rol.py`, 68 consultas, 0 fallas.
- No cubierto: ningún entorno desplegado; el rechazo de R-SEG-33 llega a la pantalla como dato inválido, sin mensaje propio; D-2 y
  H2.S1.M9 sin aplicar.

## Lote D (2026-12-27, rama `claude/f1-cierre-roles-20261227`)

Las decisiones D-1 a D-8 se usaron como provisorias. A los dos superadministradores no se les quitó ninguna capacidad.

- **Completado:** H2.S1.M3, H2.S1.M5 y H2.S2.M1 (ver la columna Estado del plan).
- **A medias:** H1.S1.M2 (faltan las filas 1 a 5, D-1 y D-2: lo destraba el dueño); H1.S1.M3 (`ADMIN_PLATAFORMA` sigue ofrecido, D-1); H4.S1.M3 (sin corrida con correo local; D-7).
- **Pendiente:** H1.S2.M4, H1.S2.M5, H4.S1.M1 y H4.S1.M11.

Qué rol es raíz y cuál es un duplicado es dato del catálogo (`identidad.rol.clase_catalogo`, NULL | RAIZ | DUPLICADO): el
código no nombra roles. **Despliegue:** primero `sql/aplicar.sql` (agrega la columna) y `sql/60_semillas/sembrar.sql`
(marca las filas ya sembradas), después identidad. Sin la semilla, los duplicados se ofrecen como antes y el comodín de la
siembra no invita alias. Probado sobre una base con el esquema y las semillas de `dev` y sobre una limpia: 14 raíz, 5
duplicados, segunda corrida sin error y `svc_identidad` puede leer la columna.

**Cargo `DIRECCION`** (H1.S1.M9): aprueba metas de tableros; cinco permisos de tablero, sin dinero, personas ni
`AUDITORIA_LEER`, sin asignados, no raíz. `TABLERO_META_APROBAR` ya existía en la rama (riesgo medio, sin cargo): pasa a
**riesgo alto** para que el cargo se dé con aprobación de otra persona, y la semilla actualiza las bases ya sembradas. Al
unir con la rama de tableros debe quedar esa fila. `CargoDireccionRepositorioTest` y la matriz del backoffice PASS. Falta
`CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE`, que se suma al unir ERP.
- **No cubierto:** la descarga y la revelación desde la pantalla contra el servidor real; captura del aviso de vencimiento.
- **Visto y ajeno al lote:** `tareas-por-rol.spec.ts` marca sin pantalla la toma y la resolución de tareas de reclamos, y `matriz-de-roles.spec.ts` pasa las 200 líneas.
- **Ambigüedad:** la descarga del padrón usa `PARTICIPANTES_LEER` y cuenta para el tope de búsquedas; no se creó un permiso de exportar. A confirmar con el dueño.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1, M2 | Inventario, roles raíz, matriz y dudas | — | `INVENTARIO-Y-MATRIZ.md` |
| H1.S1.M1 | ADR-095 | `verificar_boveda.py` | TODO OK |
| H1.S1.M4 | Permisos de tablero por área | semilla dos veces | PASS |
| H1.S2.M1, M2, M3 | La base rechaza conflictos por los dos caminos y con cambios simultáneos | `integrationTest --tests '*Segregacion*'` | PASS, 12 pruebas |
| H1.S2.M6 | Un rol ALTO o CRITICO espera a otra persona | `CU08DosPersonasTest`, `CU08SegundaPersonaTest`, `EscritoresDeAccesosBarridoTest` | PASS, 8 + 6 + 1 |
| H1.S2.M7 | Sin `BYPASSRLS` el guion (de D1) no escribe nada e identidad no levanta | `probar_duenio_del_esquema.sh`, `ArranqueControlDeAccesosTest` | PASS, 10 comprobaciones y 4 pruebas |
| H1.S2.M8 | Quien aprueba ve quiénes reciben un permiso; si cambian, se rechaza | `CU135QuienesRecibenTest`; sin el freno fallan 4 de 6 | PASS, 6 |
| H1.S2.M9 | Con la métrica rota el acto ocurre igual | suite completa forzada, tres veces | PASS, 0 fallas en las tres |
| H1.S3.M4, M5 | Doce rutas piden permiso, con la matriz comparada | `RutasConvertidasContratoTest`, `SegregacionDeFuncionesTest`, `webTest` | PASS |
| H1.S3.M6 | Recorrido de 96 pantallas con 35 roles del personal; 113 casos en `tareas-que-no-cierran.txt` | `ng test` de `nucleo/tareas` | PASS, 6 |
| H1.S4.M1, M3 | La respuesta a una autoridad la prepara una persona y la aprueba otra; alarma de plazo | `integrationTest`, `webTest` y `testBarrido` de cumplimiento | PASS, 431 + 143 + 2 |
| H1.S4.M2 | Pantalla de preparar y aprobar | `visual-requerimientos.e2e.ts` | PASS, 6; capturas miradas |
| H1.S3.M2 | Tesorería no concilia y Contabilidad no acredita, con los permisos sembrados | `nucleo-financiero`: `integrationTest`, `webTest` | PASS, 902 + 196 |
| H1.S3.M7 | Ninguna ruta de un servicio de dinero pide un cargo | `RutasPorRolContratoTest` | PASS |
| H1.S3.M8 | Quien es parte de un grupo no resuelve sus ingresos | `grupos`: `integrationTest`, `webTest` | PASS, 423 + 226 |
| H1.S3.M9 | 17 de los 24 casos de rol sin pantalla, resueltos; uno no era una tarea, y los 6 de `SUPER_ADMIN` esperan D-1 y D-2 | `ng test` completo | PASS, 1855 |
| H1.S1.M5 | Marketing son dos personas | `SegregacionDeFuncionesTest` | PASS |
| H1.S4.M4 | El plazo no se corre ni se archiva sin responder | `CU45DosPersonasRolRealTest` | PASS |
| H1.S3.M1 | Una ruta nueva que pida un rol hace fallar el build | `RutasPorRolContratoTest` | PASS |
| H2.S1.M1, M2, M6 | Contacto enmascarado, búsqueda con rastro y tope | `CU134ControlesDeLecturaTest` | PASS |
| H3.S1.M2 | Sistemas y Seguridad entre los destinatarios | `CU134ControlesDeLecturaTest` | PASS |

Salidas en [`evidencia/tercera-tanda.txt`](evidencia/tercera-tanda.txt), [`evidencia/parte-a.txt`](evidencia/parte-a.txt) y [`evidencia/h1s2-rechazo-en-la-base.txt`](evidencia/h1s2-rechazo-en-la-base.txt).

Quinta tanda, 2026-12-25 (salidas en `evidencia/quinta-tanda.txt`):

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S3.M10 | Quien publica un tarifario no lo pone en vigencia y quien define una regla no la enciende | `integrationTest` de tarifas y organizador, con el rol del servicio | PASS |
| H2.S1.M7 | Las fotos de identidad quedan en cuatro cargos, con motivo en la bitácora de lectura | `QuienVeElDocumentoWebTest`, `CU02MotivoDeLecturaTest` | PASS |
| H2.S1.M8 | La bitácora no muestra ni guarda datos de contacto, documentos ni cuentas | `CUBitacoraDeAccesosTest` y corrida real | PASS |

Sexta tanda, 2026-12-25 (salidas en `evidencia/sexta-tanda.txt`):

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S3.M13 | Se puede dar de alta un proveedor de pago, y ningún contrato pone un límite sin validador | pedido real por la entrada; `verificar_contratos_limites.py --self-test` | PASS, 201 y 400 |
| H1.S3.M14 | `RISK_MANAGER`, `COMPLIANCE_ANALYST` y `SUPPORT_AGENT` llegan a lo de su equivalente | `webTest` de transparencia, cumplimiento y notificaciones | PASS, 81 + 137 + 63 |
| H1.S3.M16 | Errores 400 y 406 en vez de 500; siete cargos guardan su avance en los tutoriales | `FormatosDelPedidoWebTest`, `TutorialesWebTest` y pedido real | PASS |
| H1.S3.M17 | La pantalla avisa que un rol no tiene permisos | `ng test` y seis capturas miradas | PASS |
| H2.S1.M10 | La fecha de nacimiento y la edad no salen del servidor sin `DOCUMENTO_IDENTIDAD_VER` | `QuienVeElDocumentoWebTest` y punta a punta contra un doble | PASS |

Séptima tanda, 2026-12-25 (salidas en `evidencia/septima-tanda.txt`):

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S3.M11 | Un permiso marcado «sin asignar a propósito» no lo puede tener ningún cargo, y `RETIRO_APROBAR` sale de las bases viejas | `PermisosSinCargoContratoTest` | PASS |
| H1.S3.M12 | Con una sola persona no se activa un proveedor de pago, no corre un devengo ni cambia el administrador de un grupo; la base también lo rechaza | `CU99DosPersonasTest`, `CU123DosPersonasTest`, `CU68SustitucionDosPersonasTest`, con el rol del servicio | PASS |
| H1.S3.M15 | Los dos auditores no generan estados financieros y encuentran los generados | `erp` y backoffice completos | PASS, 203 + 64 y 2039 |
| H1.S3.M19 | Generar cuotas dos veces no duplica, y queda quién, por qué y cuántas | `CU21CalendarioTest`, `CalendarioWebTest` | PASS |

Octava tanda, 2026-12-25 (salidas en `evidencia/octava-tanda.txt`):

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S3.M20 | Una bandeja con las seis clases, con rechazo | backoffice completo y `visual-segunda-persona.e2e.ts` | PASS, 1985 y 12; capturas miradas |
| H1.S3.M21 | Un pedido viejo no revive | `integrationTest` de grupos | PASS, 464 |
| H3.S1.M4 | Una alarma crítica llega una sola vez a cada superusuario | recorrido local con Kafka real y un doble de Gmail | PASS; evidencia en su rama |

Novena tanda, 2026-12-25 (salidas en `evidencia/novena-tanda.txt`):

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H4.S1.M2 | Un acceso ya emitido deja de valer en 0,2 s como mucho; con Kafka detenido, al vencer: 15 minutos como máximo | `evidencia/corte-de-sesiones.py` con los servicios reales | PASS |
| H1.S3.M22 | Un pedido vencido no se decide y se avisa una vez | `integrationTest` de grupos y notificaciones | PASS, 468 y 211 |

## A medias
### H1.S1.M2 — Permisos nuevos, pares y concesiones corregidas
- Qué anda: 12 permisos y 5 pares nuevos; ningún rol junta un par.
- Qué no anda: los pares de accesos, credenciales, técnicos y tarifas contra dinero no están sembrados. Los dos superadministradores los juntan.
- Qué falta exactamente: la respuesta a D-1 y D-2; después, quitar esas concesiones y sembrar los pares.
- Dónde quedó: `-h4`, compila y pasa.

### H1.S3.M3 — Las 77 rutas que piden un rol
- Qué anda: 44 convertidas, siete de ellas en `-h22`. Ninguna de los servicios de dinero pide ya un cargo, y una nueva hace fallar el build.
- Qué no anda: quedan rutas de `cumplimiento`, `transparencia`, `notificaciones` y `grupos` que piden un cargo.
- Qué falta exactamente: convertir esas, cada una con su permiso; ninguna deja a dos cargos equivalentes con accesos distintos. Las 11 retiradas de `organizador` se borran con el contrato.
- Dónde quedó: `-h13`, `-h15` y `-h22`, compilan y pasan. La lista vigente es `rutas-por-rol.txt`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 · El correo llega | TODO | La rama `-h3` de E12, que registra el canal |
| H3.S1.M3 · Alarma si el correo no sale | TODO | Las alarmas de E6 |
| H2.S1.M9 · Decidir una identidad exige ver el documento | BLOQUEADO (`DECISION_REQUIRED`) | Que el usuario confirme si los superadministradores dejan de aprobar identidades |
| H1.S3.M18 · `SUPPORT_MANAGER` | HECHO el 2026-12-27 (`8d68b9499f`) | Nada. Queda por confirmar con el dueño: con `TICKET_ATENDER` puede decidir un reclamo de entrega, que mueve dinero retenido |
| H4.S1.M5 · Cada cargo termina sus tareas desde la pantalla | TODO | Nada; ver `RECORRIDO-POR-CARGO.md` para lo ya medido |
| H1.S4.M5 · Hash de la respuesta a una autoridad | TODO | Lo sugirió R6; no frena |
| Parte B: H1.S1.M3, H1.S2.M4, M5, H2.S1.M3, M4, M5, H2.S2, H4 | TODO | Va después de la parte A, con D-1 a D-8 provisorias |

## Evidencia
```text
R-SEG-21: conflicto; el usuario … reuniría ENTREGA_EJECUTAR con ENTREGA_AUTORIZAR, funciones de personas distintas
```
- Artifact de capturas: todavía ninguno; se tomaron y se miraron en el contenedor. Las publica el CI del PR.

## No cubierto
- `-h15`, `-h16` y `-h18`: no se corrió el backoffice completo ni los servicios juntos.
- `-h21` y `-h22`: no se probaron con los servicios juntos. El backoffice completo pasó en `-h12`; en `-h22` se corrió con el cambio de `-h23` puesto.
- `-h24` a `-h33`: no se probaron con los 17 servicios juntos; de `-h33`, solo identidad y notificaciones. El aviso de pedido vencido no se recorrió con Kafka. La bandeja se miró contra un servidor simulado.
- La app móvil: no hay Flutter en este contenedor.
- La bitácora de TEST no se miró: la corrida real fue sobre una base local con datos de prueba.
- Un correo real. El recorrido identidad → Kafka → notificaciones se hizo solo para el aviso de alarmas.
- El paso de CI que prueba el guion del dueño del esquema: vuelve cuando el guion de D1 esté en `dev`.
- `-h2` sola se corrió antes de su último commit, que cambia un teléfono de prueba; ese archivo sí corrió dentro de las ramas de arriba.
- El recorrido por rol lee código: no ve un botón escondido por otro permiso, ni un segundo factor, ni un servidor en marcha.
- Las pantallas que ahora se abren para más roles no tienen capturas nuevas: cambian el menú y la campana, no su dibujo.
- El umbral de la alarma de plazo (48 horas) es sintético: lo confirma Cumplimiento.
- TEST: falta correr ahí la consulta de personas con permisos incompatibles.
- Las rutas que piden un rol siguen fuera de la regla de pares: el control evita que aparezcan más, no arregla las que hay.
- La segunda persona se exige en el servicio, no en la base. La siembra de desarrollo y los guiones que escriben directo quedan fuera.
- El texto nuevo del alta de operador no tiene captura: solo pruebas de pantalla.
- COSO, ISO 27001 y el reglamento vigente de ASFI no se consultaron en su fuente. No se afirma cumplimiento.

## Desvíos del plan
- La orquestadora dividió el trabajo en dos partes y sumó el rastro de búsquedas y la segunda persona a la primera.
- R6 encontró seis P1 en el código de E13, ya corregidos: el control aprobaba si su dueño no veía las filas, el aviso se perdía sin
  destinatarios, Gradle no volvía a correr el control de rutas, y tres en la segunda persona (alta, titular y pedido repetido).
  Los tres últimos esperan su nueva revisión.
- Las 12 conversiones se dieron por hechas sin correr las pruebas de identidad, que leen la misma siembra. Chocaban con D6; la orquestadora decidió
  y ahora pasan: `COMPLIANCE_MANAGER` y `COMPLIANCE_ANALYST` ganan cinco permisos, y quedan dos excepciones escritas en el ADR-095.
- La primera clasificación de rutas decía 50 urgentes. Eran 39: 11 están retiradas y no hacen nada.

- Se sumaron la respuesta a autoridades con dos personas y el recorrido por rol: los pidió la orquestadora. El freno propio del guion de despliegue se
  retiró porque D1 hizo uno equivalente.

## Riesgos residuales

- **Kafka detenido:** cerrar una sesión tarda hasta 15 minutos en valer en los demás servicios (con Kafka sano, menos de un segundo). Aceptado por la coordinación, a confirmar por el usuario. Paso para Operaciones: `docs/operacion/kafka-down.md`, «Cerrar una sesión mientras Kafka está detenido».
- **En TEST nadie puede contestar la apelación de un incumplimiento** desde una pantalla: `QUE-BLOQUEA-TEST.md`.
- Con las tres segundas personas, el pedido y la aprobación los tiene el mismo cargo: hacen falta dos personas con ese cargo para completar cualquiera.
- Con Kafka detenido, una sesión cerrada puede seguir usándose hasta 15 minutos.
- El entorno de TEST necesita `-h33`: de `-h26` a `-h32` su siembra falla.
- Si se asigna un cargo a los permisos de confirmar cobros, recargas y desembolsos o de aprobar compras grandes, hay que sumarlos a `FuncionesOperativas`: ninguna prueba lo recuerda.
- `aportes` 4.0.0, `inversiones` 2.0.0 y `grupos` 4.0.0 cambian una respuesta o un cuerpo que ya existía; las versiones son provisorias.
- Quien registra un requerimiento puede preparar su respuesta; aprobarla, no. De los oficios anteriores no se sabe quién los registró.
- Pagar una factura de proveedor, crear una campaña y listar las campañas no lo termina ningún rol desde el backoffice. Lo del ERP lo corrige E14.
- Al desplegar `-h7` y `-h8`, quien ya tenga la sesión abierta recibe 403 en esas 12 rutas hasta que renueve su token.
- Con la segunda persona obligatoria, un entorno con un solo administrador no puede dar roles de riesgo alto. Hacen falta dos.
- El dueño del esquema necesita `BYPASSRLS`. Sin eso nadie puede asignar roles, tampoco el alta de clientes.
- Los conflictos anteriores a la regla siguen vigentes hasta que alguien los corrige.

- Contabilidad ahora concilia la custodia y cierra el día; antes eran dos cargos. R6 lo aceptó: ninguna de las dos mueve plata. Si el cierre llega a corregir diferencias a mano, hay que separarlos.
- `SUPER_ADMIN` pasa a resolver solicitudes de ingreso: ya tenía el permiso y el servidor no lo aceptaba.
- Cuatro roles que ya podían revelar un dato reciben la ficha enmascarada donde se pide. No se consultó con Cumplimiento.
- Un backoffice viejo contra el servidor nuevo de `-h10` dice «Respuesta registrada» cuando solo quedó preparada: se despliegan juntos.

## Decisiones y ambigüedades
- Los 7 días del vencimiento son provisionales y configurables (`GRUPOS_VIGENCIA_DEL_PEDIDO`): los fijó la orquestadora y los confirma el usuario.
- `FONDO_ADMINISTRAR` y `PROVEEDORES_ADMINISTRAR` siguen en los superadministradores, aunque ninguna operación los pide: quitarlos es parte de D-1 y D-2, sin respuesta.
- Los tres permisos de aprobar no los hereda `SUPER_ADMIN`, igual que los de pedir, por la misma razón.
- `MERCHANT_OPERATIONS` sigue sin permisos: lo confirmó Pablo el 2026-12-10 (D6). La orquestadora había pedido darle lecturas, lo retiró y lo consulta.
D-1 a D-8 en `INVENTARIO-Y-MATRIZ.md`, a confirmar con el usuario; los plazos, también con Cumplimiento.

## 2026-12-30 · Lote `roles`

Las filas cerradas, lo que queda y las preguntas están en [el reporte del lote](../2026-12-30-cien-por-ciento/roles/REPORTE.md). Queda una fila: H4.S1.M5.

## Actualización 2026-12-30 (recorridos2)
H4.S1.M5 A MEDIAS, ver evidencia/h4s1m5-*.md. Las secciones de arriba son del cierre anterior.

## Actualización 2027-01-01
H4.S1.M5 HECHO: ver [el reporte](../2027-01-01-pantalla-cobranza/REPORTE.md). H1.S3.M3 y H3.S1.M3 siguen A MEDIAS.

## 2027-01-01 · Decisión del dueño y cierre de H1.S3.M3 y H3.S1.M3

Reemplaza lo dicho arriba sobre esas dos filas, que queda como historia.

### Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S3.M3 | Las 16 menciones quedan con su motivo y el registro solo se achica | `./gradlew :plataforma:comun-pruebas:contractTest --tests '*RutasPorRolContratoTest'` | 7 pruebas, 0 fallas; las cuatro mutaciones fallan ([salida](../2027-01-01-cierre-decisiones/evidencia/rutas-por-rol-mutaciones.txt)) |
| H3.S1.M3 | El aviso de envío agotado se ve en el backoffice | corrida 53172303161 | PASS ([salida](../2027-01-01-tareas-sueltas/evidencia/aviso-agotado.txt)) |

### A medias
ninguna

### Pendiente
ninguna

El hito H2 sigue A MEDIAS: las 65 microtareas están hechas, pero su DoD pide el recorrido real del administrador general pantalla por pantalla y ese no está hecho.

### Riesgos residuales
- La prueba no impide subir el techo en el mismo cambio que agrega una mención; usar de nuevo una constante o una lista que ya tiene el cargo tampoco suma. Las dos cosas quedan a la revisión del diff.
- Tres de las menciones que quedan sí deciden algo, sin ser rutas anotadas: `ConsultarNivelKyc` (quién lee el nivel de verificación de otra persona), `UsuarioRepositorio` (quién entra con tres factores) y `PerfilDeAcceso` (departamentos con acceso a datos). Los pares incompatibles de R-SEG-21 no las ven.
