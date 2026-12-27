# Reporte — Preparar los pases a `test` y a `main` (D1)

> **AVANCE: 61 / 65 — 93,8 %.** Hoy no se puede fusionar: 275 de las 301 condiciones siguen abiertas.

> **Si empezás desde cero, leé primero la [HOJA-CORTA.md](./HOJA-CORTA.md)** (un solo pase, el domingo 27/12 de 10:00 a 16:00 de Bolivia) y el [reporte del cierre](../2026-12-26-s2-guia-pase-completo/REPORTE.md), con el resultado de las pruebas y lo que falta. Los números de este reporte son anteriores.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/d1-pases-20261225` (esto), `-h2` (#1010), `-h3` (#1014), `-h4` (#1018), `-h5` (#1021), `-h7` (#1024), `-h8` (#1027), `-h9` (#1028), `-h10` (#1030), `-h11` (#1038), `-h12` (#1039), `-h16` (#1054), `-h13` (#1049), `-h14` (#1050), `-h15` (#1051)
- Peldaño: `VERIFIED` en Docker para `test` 5b391ffd8 → `dev` d3d7f9ca5. **Nada se comprobó en un servidor.** Se repite con el `dev` final.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 | Matriz de condiciones, riesgos de `main` e informe a la orquestadora | ver los documentos | PASS |
| H2.S1 | Datos: 0 filas perdidas, 0 columnas borradas, 0 deriva en 11.813 objetos, segunda pasada sin cambios, 17.000 = 17.000 | `ensayo/datos.sh` | PASS, `evidencia/ensayo-datos-d3d7f9ca5.txt` |
| H2.S2 | 17 servicios y Kong sanos después del pase; vuelta atrás completa; tiempos | `ensayo/stack.sh` | PASS en la segunda corrida, `evidencia/ensayo-pase-d3d7f9ca5.txt` |
| H3.S1 | Variables y guía única | consultas de la guía corridas sobre la base vieja | PASS |
| H3.S2.M12 | La cabecera del sitio público no se mueve cuando llega la ayuda (#1027) | `cabecera-estable` | PASS; aprobado por R4 |
| H3.S2.M13 | El guion del esquema frena sin tocar nada si falta `BYPASSRLS` (#1028) | `ensayo/permiso-esquema.sh` | PASS; aprobado por R6 |
| H3.S2.M14 | Alta de cliente completa y un rol a personal, con el código nuevo | `ensayo/alta.py` | PASS, `evidencia/alta-de-cliente.txt` |
| H3.S2.M15 | Grafana con https e ingreso, listo y **sin publicar** (#1030) | `despliegue/ensayos/grafana/probar_grafana.sh` | PASS, 38 comprobaciones; aprobado por R3 |
| H3.S2.M16 | Los once servicios no arrancan sin su cuenta, y arrancan con ella (#1038) | `ensayo/cuentas-de-servicio.sh` | PASS, `evidencia/cuentas-de-servicio.txt`; aprobado por R6 |
| H3.S2.M18 | Transferir y comprar sin código se rechaza y no mueve plata; el código no sirve para otro importe | `ensayo/sin-codigo.py`, con la rama de #1037 | PASS, `evidencia/sin-codigo.txt` |
| H3.S2.M19 | La app vieja pide actualizarse (#1049) | pruebas de la app y de Kong | PASS; aprobado por R3 |
| H3.S2.M22 | El autodespliegue frena si falta una cuenta de servicio (#1051) | `probar_reconstruir.sh` | PASS: 44 bien, 0 fallas; sin revisar |
| H3.S2.M23 | Límite de tiempo en los trabajos del CI (#1050) | comparación del YAML | PASS; sin correr en Actions |
| H3.S2.M24 | Un interruptor mal escrito no deja arrancar (#1054) | `ensayo/interruptores.py` | PASS: 136 corridas de los 17 servicios, 0 mal; sin revisar |
| H3.S2.M25 | #1034 sobre 5.000 cotizaciones viejas | `ensayo/cotizaciones-viejas.sh` | PASS: ninguna fila cambia, índice válido |
| H3.S2.M26 | Consulta de expedientes de mora para la guía | siete casos sintéticos en una transacción deshecha | PASS: 2 firmes, 3 abiertos, 2 cerrados |
| H3.S2.M27 | Orden de #1034, #1035 y #1036, y retiros a medias | 18 pruebas de retiro sobre `dev` e49132030; consulta en el banco | PASS: con `entregas` o el proveedor caídos se rechaza sin retener |
| H3.S2.M28 | Repetidos que harían fallar #1043 | `ensayo/movimientos-repetidos.sql` | PASS: los detecta, y sin mirarlos el esquema falla |
| H3.S2.M29 | Lectura de Coolify antes del corte | `ensayo/mirar-cuentas.sh` | PASS con Coolify simulado |
| H3.S2.M31 | El pase desde las dos versiones posibles de TEST | `ensayo/dos-bases.sh` | PASS: mismo esquema y mismas filas en 524 tablas |
| H3.S2.M32 | Las consultas previas de la guía, en las dos versiones | `ensayo/consultas-de-la-guia.sh` | PASS |
| H3.S2.M30 | La exigencia de cuenta solo se apaga con perfil `local` o `test` (#1051) | `probar_reconstruir.sh` | PASS: 48 bien, 0 fallas |
| H3.S2.M35 | Ensayo del esquema sobre una copia, antes del corte (#1071) | `evidencia/ensayo-en-copia.txt` | PASS: siete situaciones |
| H3.S2.M36 | Controles nuevos de la guía: corrida completa del CI, tipo de cambio, espera de la cuenta destino, superusuarios, funciones incompatibles | `evidencia/consultas-nuevas.txt` | PASS: casos bien, límite y mal. La corrida completa en verde se probó con respuesta simulada: todavía no hay ninguna real |
| H3.S2.M33 | Suites enteras de #1051 y #1054, y las dos aprobadas | los cinco corredores | PASS: #1054, 8.838 pruebas, 0 fallas. En #1051 tres se pasaron de su tope con la máquina cargada; sus módulos dieron verde después. Falta el CI |
| H3.S2.M34 | Una base de `main` se actualiza a `dev`, todo o nada (#1071), aprobada por R4 | `ensayo/base-de-main.sh`, `ensayo/todo-o-nada.sh` | PASS: 11 casos; al frenar, la base queda idéntica. Falta el CI |
| H3.S2.M37 | Una cuenta del almacén por servicio (#1100) | `cuentas-del-almacen.sh comprobar` contra MinIO real, y los cinco corredores | PASS: 24 combinaciones; 8.840 pruebas, 0 fallas. Sin revisar |
| H3.S2.M38 | El guion crea la cuenta de `aportes` (#1099) | dos corridas en una base real | PASS: 12 creadas, después 0. Aprobado por R4, que lo repitió; falta el CI |
| H3.S2.M39 | Orden de búsqueda fijo en las funciones de la base (#1116, condición 131) | prueba de humo y los cinco corredores | PASS: 161 de 161 desde cero, `test` y `dev`. Suite antes del último ajuste: 8.937 pruebas y 1 fallo por tiempo en kyc; repetido, 212 y 0. Después del ajuste, solo `entregas`, en verde. `evidencia/base-131-130.txt` |
| H3.S2.M40 | La base limita quién cierra cada retención (condición 130, `R-BIL-51`, rama `-h21`) | `CU13QuienCierraLaRetencionTest` y las de CU-12, CU-13 y CU-17 | PASS con SQL directo. Encontró que una sola retención de autoridad con fecha pasada frenaba el vencimiento de todas: corregido. Sin revisar |
| H3.S2.M41 | `publicidad` alcanza `socios/` y `paginas-de-enlaces/`, y nadie más (#1100) | `cuentas-del-almacen.sh comprobar` contra MinIO real | PASS: 28 combinaciones; con un permiso de más, frena. Sin revisar |
| H3.S2.M42 | Las cuentas de servicio se comprueban con un token y se resincronizan (#1127) | el guion, con PostgreSQL e identidad reales | PASS: detecta clave, semilla y llaves cambiadas, y las repara sin borrar. `evidencia/cuentas-desincronizadas.txt`. Sin revisar |
| H3.S2.M43 | `CODIGO_CORREO_FIJO`: el alta no manda correo, y el código no sirve para nada más de lo probado | identidad real | PASS. En producción se ignora, no impide arrancar. No probado en transferencia, compra ni pago QR |
| H3.S2.M44 | Condición 135 con el `nucleo-financiero` viejo sobre el esquema de E11 | sus propias pruebas de integración, con el `sql/` nuevo | PASS: 31 de 170 fallan como se espera, al confirmar la transacción. El reembolso queda en la cola de error: paso agregado a la guía |
| H3.S2.M45 | `identidad` aguanta ingresos simultáneos, y los 17 servicios juntos (condición 171, #1136 y E17) | `ensayo/ingresos.py` | PASS: 1, 3, 5, 11, 40 y 100 a la vez, sin reinicios ni errores de conexión; 17 servicios listos en 59 s; 5.940 MB en total. `evidencia/ingresos-simultaneos.txt` |
| H3.S2.M46 | Un reembolso apartado durante el corte se paga una sola vez | `ensayo/reembolso-apartado.sh`, con Kafka y los dos servicios reales | PASS: tres reprocesos y dos entregas repetidas, un pago; los asientos cuadran. `evidencia/reembolso-apartado.txt` |
| H3.S2.M20 | Las pruebas de navegador de la app corren en CI (#1050) | paso «goldens · la app en el navegador (Chrome)» del trabajo «App — goldens (Linux)», en 26e3d3d8d | PASS el 25/12 a las 09:18 UTC. Este reporte lo daba por no corrido: estaba atrasado. Falta fusionarla: choca con `dev`, y la unión está lista en `claude/d1-union-1050-20261225` |
| H3.S2.M21 | Cada afirmación pública con su respaldo (#1039) | `AFIRMACIONES-PUBLICAS.md` | PASS; aprobado por R3 |
| H3.S2.M10 | Kafka 8.2.5 con los 17 servicios, ida, vuelta e ida; PR preparado sin abrir (`pr-kafka.md`) | `ensayo/kafka.sh`, `ensayo/kafka-trafico.sh` | PASS, `evidencia/kafka-17-servicios.txt` |
| H3.S2.M11 | Prueba intermitente `accesibilidad-teclado` (#1024): el botón de ayuda llega tarde y la prueba no lo esperaba | navegador retrasado 1,5 s | PASS: antes 3 de 3 mal, después 5 de 5 bien; aprobado por R4 |
| H3.S2.M1 | Landing sin datos falsos y publicación a mano (#1010) | capturas en 360, 768 y 1440, dos temas | PASS; aprobado por R3 y en `dev` |
| H3.S2.M2 | Los 13 avisos contra las excepciones | `api.osv.dev` y búsqueda en el código | PASS |
| H3.S2.M3 | TEST ofrece «Simular carga» (#1014) | `probar_reconstruir.sh` | 37 bien, 0 fallos; R1 lo aprobó en a0e97c1e3 |
| H3.S2.M6 | El gateway de producción cierra pagos y cobros del ERP (#1018) | pruebas del generador y guardia con Kong real | 39 y 132 bien, 0 fallas; sin revisar |
| H3.S2.M7 | Plan de Kafka y Spring Boot, con ensayo chico de Kafka 7.7.1 → 4.2.2 y vuelta | `PLAN-ACTUALIZACIONES.md` | PASS |
| H3.S2.M5 | El ensayo entero con un comando, desde cero | `ensayo/todo.sh` | 18 sanos, corte de 214 s |
| H3.S2.M8 | Por qué se reinició PostgreSQL, y su arreglo en un PR | `evidencia/reinicio-postgresql.txt` | 5 de 5 sin el arreglo, 0 de 5 con él |
| H3.S2.M9 | El dueño del esquema no necesita superusuario, sí `BYPASSRLS` | los dos casos en servidores limpios | PASS |
| H3.S2.M4 | Condiciones nuevas y pasos del portal | — | PASS |

**Qué cambia en los datos con este `dev`:** los textos de `auditoria.definicion_reporte` se actualizan, y se agregan filas de catálogo
en 4 tablas (permisos, roles y un proveedor de mensajes). Los PR que faltan van a cambiar más: por eso se repite.

### Asientos atrasados

`consultas/asientos-atrasados.sql`, de T1 (#1172, 566c93736), sobre los esquemas de `test` y de `dev` 7dffa87c8 con cuatro avisos sintéticos: cuenta los dos publicados con asiento y deja afuera el que no tiene partidas y el que no salió; al marcar uno como atendido, queda uno. La herramienta que los reenvía no la corrí.

### Eventos sin publicar

`consultas/eventos-sin-publicar.sql` y la función `bajando` de la guía, sobre el esquema de `dev` 7dffa87c8 con eventos sintéticos: recorre los 17 servicios; iguales, `PARAR`; todos bajan, `SEGUIR`; en cero, `SEGUIR`; uno baja y otro no, `PARAR`; sin salida, `PARAR`. Los pasos de las alarmas se escribieron leyendo #1164 (16df5db8e): **no se ejecutaron**.

### Medidas sobre cuentas sin aviso

`consultas/medidas-de-cuenta-sin-aviso.sql`, de E17 (d74772dbd), corrida en PostgreSQL 16 sobre el esquema de `test` con ocho cuentas sintéticas, como administrador y como `svc_identidad`: salen las tres esperadas y ninguna de las otras cinco (avisada, desestimada, firme, personal interno, cuenta de servicio revocada). La última salía de más: se agregó una línea que la excluye. Las cuatro tablas que lee son iguales en `dev`. No se corrió contra TEST.

### Subir y bajar el nivel de registro del gateway

`nivel_gateway`, de la guía, con la imagen real de Kong y un doble de identidad: a `error` escribe las fallas, a `crit` no; la ficha sigue valiendo en los dos cambios, también con identidad caída; sin claves se niega y no cambia nada. El camino previsto por Kong (`/debug/node/log-level`) no sirve sin base de datos: lo rechaza. No se probó en el servidor.

### Ensayo con todos los servicios, `dev` 7dffa87c8, corrido por T1

La primera ida **falló** por dos errores de mis guiones, no del producto: `identidad` con menos memoria que en el despliegue real, y `aportes` sin su cuenta. Con esos dos arreglos, 18 de 18 sanos en 65 segundos, y la vuelta atrás completa en 117. Los pasé a `ensayo/stack.sh`, y T1 confirmó que anda sin su copia. También mostró que, con todo sano, el gateway tarda hasta un minuto en encontrar a un servicio recreado: la guía ahora lo espera con `gateway_ve`, probada con el Kong real y servicios simulados (todos caídos, todos arriba, uno que falta y uno que vuelve en 60 segundos). Salida en `evidencia/ensayo-pase-7dffa87c8-t1.txt`.

### `test` cambió a las 21:28 UTC

#1167 llevó a `test` el tramo 1 (`fc3963287`). No se sabe desde acá si se desplegó. La guía reconoce las dos situaciones. T1 ensayó los datos con `dev` 9c52b00de desde las dos versiones: ninguna fila perdida, sin deriva, el mayor cuadra, la vuelta atrás deja la base igual, y los dos caminos terminan en el mismo esquema y las mismas filas en 546 tablas (`evidencia/ensayo-datos-desde-fc3963287-t1.txt`). Son datos sintéticos: no dicen nada de filas raras que pueda haber en TEST. Con los servicios, T1 confirmó que `fc3963287` no levanta sin la cuenta de `aportes`: caen 14 de 17 (`evidencia/servicios-fc3963287-t1.txt`). Con las cuentas, levantan los 18. Sin `RETIRO_DESEMBOLSO_MODO`, todo retiro se rechaza sin apartar plata, y registrar la cuenta de cobro pide un código que esa app no manda: los dos hallazgos que había hecho leyendo, confirmados.

### `test` cambió otra vez a las 23:13 UTC

El 26/12 a la 01:32 UTC, #1190 llevó `test` a `a1cea2507`: 5 archivos de `grupos` y `nucleo-financiero`, ninguno de base ni de compose. Antes, #1183 lo había llevado a `3e2d52360`. Son 14 archivos: ninguno de base, de compose ni de despliegue, así que el ensayo de datos desde `fc3963287` sigue valiendo. El código del cambio es igual al de #1184, salvo seis archivos generados o de contrato, que en `dev` tienen otra versión, y `BilleteraController.java`. Al armar el pase va lo de `dev`.

### Ensayo de datos con `dev` 7dffa87c8, corrido por T1

`ensayo/datos.sh` desde la versión que tiene TEST (e0e600dbc): ninguna tabla pierde filas ni cambia su contenido, ninguna columna borrada, la segunda pasada no cambia nada, 0 líneas de deriva en 12.300 objetos, el mayor cuadra (17.000 = 17.000) y la vuelta atrás deja la base igual. Ocho tablas de catálogo ganan filas. Tardó 58 segundos. Salida en `evidencia/ensayo-datos-7dffa87c8-t1.txt`. `dev` todavía no está completo: no reemplaza el ensayo final.

### Ensayo de otra sesión, no repetido por mí

A1 aplicó el esquema de `dev` 09133123a sobre su base de trabajo, ya usada, que venía de `dev` 6bbe43ddd con #993, #1053 y #1007. Informa: 11.903 filas antes y después; 538 tablas; la segunda pasada, sin cambios; mayor cuadrado en los dos momentos; menos de un minuto por pasada, sin cronometrar; los servicios viejos siguieron andando durante la actualización, y después quedaron sanos 22 de 23 (el otro es un doble del almacén, que no tiene chequeo de salud). También corrió `consultas/devoluciones-sin-aplicar.sql` sin errores: 0 esperan y 0 mal. Su evidencia: `docs/trabajo/2026-12-25-a1-auditoria/evidencia/upgrade-09133123a.md`, en `claude/a1-auditoria-20261225`. No parte de la versión que tiene TEST: no reemplaza el ensayo final.

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M1 a M3 | BLOQUEADO (`DECISION_REQUIRED`) | La orquestadora declara `dev` completo |
| H4.S1.M4 | TODO | Este reporte se cierra con los pases |

## Evidencia
```text
[05:19:25] B. PASE. Se cierra la entrada: empieza el corte
[05:23:09]    sanos: 18 de 18 en 187s
[05:23:09]    CORTE TOTAL sin contar construccion de imagenes: 224s
[05:30:50]    CORTE TOTAL de la vuelta atras: 181s
```
- Capturas: miradas en la sesión, no publicadas como artifact.

## No cubierto
- Que `aportes` arranque con la cuenta nueva: lo encontró T2 y lo repite T2. A mí se me pasó porque en mi banco cargué las cuentas a mano.
- #1100: la versión de MinIO del servidor, y un servicio entero en producción contra el almacén.
- **El asiento contable de las entregas en el ensayo completo.** El guion del ensayo llevaba `CONSUMO_DE_ASIENTOS_HABILITADO=false` y TEST lo lleva en `true` (lo encontró E10). T2 corrige
  el guion; el ensayo final se repite con esa versión y con las variables comparadas contra las de TEST.
- El paso 7-E (#1081): no se ejercitó.
- El ensayo sobre la copia no se corrió en un servidor, y la base de prueba pesa 37 MB.
- La prueba de correo se ensayó contra un Gmail simulado, y su lectura de Coolify no se corrió contra uno real.
- El orden de #1034, #1035 y #1036 se verificó por partes. El pase entero con ese `dev` se ensaya junto con el `dev` final.
- Interruptores: los servicios arrancaron hasta el final solo en dos casos (`tarifas` y `nucleo-financiero`); en el resto se miró el control de arranque. Las suites completas las corre el CI.
- #1034: volver atrás **solo el código** funciona, pero correr el esquema viejo sobre la base nueva falla si dos cuentas ya usaron la misma clave. La guía vuelve las dos cosas, así que no aplica.
- La comprobación de cuentas de #1051 no se corrió contra un Coolify de verdad.
- El límite de tiempo de `e2e` en el CI (#1050) no sale de una medición: ese trabajo nunca corrió.
- El botón «Actualizar» de #1049 no se probó en un teléfono, y el paso cambiado de `apk-de-prueba.yml` corre recién al fusionar en `test`.
- En oscuro, los nombres de los movimientos dentro del teléfono del sitio casi no se leen. Ya estaba así; no lo toqué.
- Servidor, Coolify, Traefik, certificados, portal y datos reales de TEST; los guiones del servidor que no están en el repositorio.
- El tiempo de construcción de imágenes en el servidor, que también es corte.
- Movimientos de plata sobre el stack: se probó ingreso, perfil, desafío de retiro y billetera. Los recorridos son de T2 y A1.
- Subida de archivos. La imagen de los sitios y de la app.
- El salto desde 63f1ed691: lo ensayó #1003.
- El reproceso de la cola muerta.

## Desvíos del plan
- Se sumaron 5 microtareas y dos PR a pedido de la orquestadora.
- Las imágenes se arman con los jar compilados fuera de Docker, sin las actualizaciones de paquetes de Ubuntu del Dockerfile.

## Riesgos residuales

- **TEST construye en el servidor.** Pide memoria justo durante el corte. Lo mejor es que el CI publique las imágenes y TEST las baje; hoy no existe, y es trabajo aparte.
- **PostgreSQL puede reiniciarse por el control de salud** hasta que entre el arreglo. No sé qué configuración corre en el servidor: la guía
  la revisa en el paso 2-B.
- `test` y `main` no tienen protección de rama: #1001 se fusionó en `test` el 25/12 a las 08:09 UTC sin pasar por esta sesión.
- La actualización de Kafka está preparada, sin fecha. La de Spring Boot 4 no tiene dueño ni fecha.

## Decisiones y ambigüedades
| Qué | Supuesto | A quién confirmar |
|---|---|---|
| Dominio del portal del proveedor | `socios.aportaya.…` | El usuario |
| Cuánto se guardan las fotos de la recuperación asistida | Provisorio, 90 días | Cumplimiento |
| Una cuenta cuya revisión periódica venció | Sin decidir: ¿se limita, se bloquea o sigue igual? | Cumplimiento |
| ¿Sancionar a quien administra un grupo obliga a buscarle reemplazo? | Sin decidir (evento `grupos.sustitucion_requerida`) | El usuario |
| Plata de un negocio frenado: quién la libera | Una persona distinta de la que confirmó | Cumplimiento |
| Antes de contratar un proveedor de identidad: qué ve Cumplimiento si marca a una persona expuesta | Motivo, equipo dueño y plazo, una sola vez | Cumplimiento |
| Norma de umbrales de la UIF | Sin supuesto: desde cuándo rige y qué plazo de adecuación hay, si nos aplica tal cual, cómo se trata a los negocios, y si una carga bancaria cuenta como operación electrónica | Cumplimiento |
| Qué corre hoy en TEST | 5b391ffd8, e74ddb1b6 (#1001) o e0e600dbc (#1132): no se puede saber desde acá. La guía lo averigua al empezar y sirve para las tres. El esquema de #1132 es el de #1001 | Quien opera |

La guía reusa las de #1001 y #1003 (`docs/trabajo/2026-12-24-pase-test/`), que no se tocaron.
