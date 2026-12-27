# Estado al sábado 26 de diciembre, 17:35 (hora de Bolivia)

Este bloque manda sobre lo que sigue más abajo.

- **En `dev`: 33248b721.** Primera tanda (#1204) y segunda (#1205) fusionadas, comprobadas por ascendencia.
- **Plan del pase: uno solo**, domingo 27 de 08:00 a 14:00, con lo que esté en `dev` al cerrar el código (domingo 02:00). #1203 queda de respaldo.
- **Tercera tanda:** rama `claude/f1-tanda-tres-20261226`, un solo PR. Entra solo lo aprobado por otra persona y en verde antes de las 02:00.

| Pieza | Rama | Punta | Revisión |
|---|---|---|---|
| 307 y #1147 | `claude/s3-307-y-1147-20261226` | `dbd74474b` | Aprobada; ya unida a la tanda |
| 218 y 216 | `claude/s5-negocios-20261226` | `3168c8cf1` | Aprobadas |
| 120, 277 y 116 | la misma | a entregar encima | 120 y 277 aprobadas con arreglos pedidos; 116 devuelta |
| 111 | `claude/s6-fotos-111-20261226` | a entregar | Aprobada en `6debb7cd3`; ajustes pedidos |
| 127 | `claude/s6-archivos-20261226` | `37d93caf2` | Devuelta; si no está a las 23:30 pasa a la siguiente |
| 245 | `claude/s4-dinero-app-20261226` | `e3de82e7b` | Aprobada |
| 65, 208, 284, 181 y 286 | la misma | a entregar encima | Devueltas; a las 23:00 se separa lo que no esté |
| Cuota con código | `claude/s4-dinero-app-20261226` | `811240c82` | No entra al domingo: falta decisión de la persona dueña |

**Cuidado:** la punta de `claude/s4-dinero-app-20261226` lleva la cuota (`f4ba6eaa7`). De esa rama se une solo el SHA limpio que entregue S4, nacido de `e3de82e7b`, comprobando que `f4ba6eaa7` no sea su antecesor.

- **Ensayo del pase:** `claude/s1-ensayo-pase-completo-20261226` (`bddd3442d`), ida y vuelta: SEGUIR. Se repite con el commit final.
- **Guiones del servidor:** `claude/s2-guia-pase-completo-20261226`. `ffac38806` NO está aprobado: nadie los corre hasta que otra persona apruebe la versión corregida.
- **CI del commit final:** corrida manual de `ci.yml` sobre una rama con ese commit exacto; la de `dev` por push omite lo que no cambió.
- **Falta de personas:** quién opera el servidor (hoy y domingo desde las 07:00) y dos personas de publicidad.
- **Sesiones:** S1 a S6 llevan la etiqueta `aportaya-pase-domingo`.

---

# Retomar las fusiones hacia dev y TEST

Para quien no vio nada de esto. Actualizado: 2026-12-26, 20:20 UTC.
El repositorio es público: acá no se detallan fallas abiertas. Lo reservado se pregunta a quien coordina.

## Decisiones del dueño · 27/12, 00:00

- **Servidor de TEST el domingo, de 08:00 a 16:00:** lo maneja el dueño.
- **Código al pagar la cuota con saldo y al comprar en el mercado entre personas: no se pide.** Reemplaza lo decidido antes. #1060, #1149 y la parte de la cuota de #1197 no se fusionan. #1061 deja de esperar por esto. Comprar a un negocio y transferir no cambian: ya lo piden.
- **Tope del recargo por mora:** lo fija cada grupo, en su moneda, y nunca pasa de 100. Siguen el límite de la cuota y el 3 % mensual. En curso en `claude/f1-g3-mora-20261227`.
- **Cálculo del IVA:** pendiente de Contabilidad.

## Tanda tres y siguiente

- Tanda tres: #1206. Cierre de `dev`, cerca de las 02:30. Pase a TEST, domingo de 10:00 a 16:00; se prepara de 08:00 a 10:00.
- Guiones: `claude/f1-guia-cierre-20261227`. El código final se fija con `guiones/fijar.sh`.
- Para la tanda siguiente, ramas `claude/f1-*-20261227`: `g1-banco` (#1064, #1078, #1086, #1138), `g2-tarifas` (#1059, #1121, #1131, #1134, #1148, #1158), `g3-mora` (reemplaza #1188 y #1019; #1137, #1150), `g4-avisos` (#1117, #1180, #986, #1050, #1112) y `cuentas-rechazadas`.
- Ya están en `dev` o en la tanda tres; se cierran cuando `dev` los tenga: #1156, #1147, #1115, #1079, #1107.

## Si arrancás de cero

No vas a ver los chats ni las sesiones anteriores: alcanza con este archivo y estos otros.

| Qué | Dónde |
|---|---|
| Guía del pase a TEST y pasos de la persona en el servidor | rama `claude/d1-pases-20261225`, `docs/trabajo/2026-12-25-d1-pases/` (`PLAN-B.md` y `PASOS-DE-LA-PERSONA.md`) |
| Guiones para comprobar y fusionar | esta carpeta, `controles/` |
| Reglas del proyecto | `CLAUDE.md`, `AGENTS.md` y `.claude/rules/` |
| Qué falta de cada pieza | el `REPORTE.md` de cada rama, en `docs/trabajo/` |

Las letras son sesiones de trabajo: R1 dinero · R2 app y negocios · R3 pantallas y tableros · R4 servicios · R5 permisos ·
R6 cargos reales y pantallas · R7 dinero · T1 y T2 ensayos con servicios reales · D1 pases · E1 a E18 escribieron el código.
Quien siga puede reemplazarlas; lo que no se puede saltear es que revise alguien distinto de quien escribió.

**Estado de las tandas (manda sobre lo de más abajo)**

- **Primera tanda, en `dev`:** #1204, fusionada a las 20:09 UTC en `ace97e8dca76c7ad4c543b8146b1e1056633b4fa`, con #1178, #1202, la 316,
  las pruebas de la 302 y el cierre diario. CI de `dev`: corrida 52001969585. «Release iOS» se comprueba ahí.
- **Segunda tanda, PR #1205 a `dev`:** rama `claude/f1-tanda-dos-servidor-20261226`, con 304, 305, 306, 309, 311, 312, mejora visual, #1017,
  #1030, #1044 y #1195. Se fusiona con la CI del PR en verde, `dev` sin cambios y la revisión de la unión aprobada en su punta.
- **#1203 (a `test`)** no lleva ninguna de las dos: el ensayo se hizo sin ellas. No actualizarlo antes del pase.
- **Siguen fuera:** 307 y #1147.
- **Para después:** `--rerun` en las dos tareas del paso 18b de la CI (305), y el último commit de documentos de la 306 (`6ff612cea`).

**Primeros pasos**

1. **#1196 ya está en `dev`** (fusionada a las 07:21 UTC): `2dbb9fbc1152b9a756753619075355f3a44a3049`, con todo el paso 1, #1189 y #1200.
   CI de `dev` (corrida 51914842242): todo en verde, incluidos «Punta a punta financiero» y «Release iOS» (relanzado una vez
   por falta de máquina macOS; terminó bien a las 16:47 UTC).
2. **El PR a `test` está abierto: #1203**, en borrador, rama `claude/d1-pase-test-20261227`, punta `6c73a4266`. Chocaron los 18
   archivos previstos, resueltos con `dev`; fuera de `docs` es idéntico a `dev`. «Piezas»: `SEGUIR`. Corrida completa a mano:
   51973210685 (en verde completa, con «Release iOS» relanzado una vez por falta de máquina); la del PR, 51973186096, en verde con iOS. **No abrir otro.** El ensayo de T1 y el de datos, hechos sobre `7db59ce4c`, valen: desde ahí solo cambian cinco
   archivos de prueba y una nota de pantalla del backoffice.
3. Recién ahí, #1178 y el resto del paso 2. Mientras tanto nadie fusiona a `dev` ni a `test`.

## Dónde está todo

| Rama | Commit | Qué tiene |
|---|---|---|
| `dev` | `ace97e8dc` | Hasta #1204: el paso 1 y la primera tanda |
| `test` | `2cb096d08` | Hasta #1199. Se despliega sola: no fusionar sin seguir la guía del pase |
| `main` | `38e5fe977` | Producción, sin este lote |

## Orden de lo que falta

Se fusiona de a uno, con merge commit, y se espera `dev` en verde antes del siguiente.

El dueño del producto eligió **TEST en dos pasos**. Pase del paso 1: domingo 27/12, 08:00 de Bolivia (12:00 UTC). Las
condiciones que lo frenan están en `PLAN-B.md` de la rama `claude/d1-pases-20261225`.

**Paso 1**

| # | Qué | PR | Commit | Qué falta |
|---|---|---|---|---|
| — | Corridas 8 y 9, con #1191 | #1189 | `2f73f64ad` | No se fusiona sola: entra dentro de #1196 |
| 1 | Última unión, con #1189, #1200 y la corrida chica | #1196 | `2dbb9fbc1` | FUSIONADA. `dev` en verde completa |
| 3 | Documentos del pase | #1017 | `0a852563e` | Aprobado. Entra con `dev` en verde, cuando no corte otra corrida |
| — | Corrida chica | #1196 | rama `claude/e5-soporte-20261225-h32` | No va aparte: entra dentro de #1196 |
| 5 | Pase a TEST | #1203 (borrador; reemplaza a #1198) | `6c73a4266` | CI completa, y la guía del pase con las personas |

**Paso 2**

| Qué | PR | Commit | Qué falta |
|---|---|---|---|
| Bandeja, anuncios y 224 | #1202 (borrador) | `45f757317` | R2 y R3 conformes. Va después de #1178: chocan 13 archivos, ninguno de código; unir `dev`, `scripts/regenerar.sh`, repetir publicidad y backoffice, y vistos por la diferencia |
| Negocios. Va PRIMERO | #1178 | `10923edd6` (`90d2b4a3a` más `dev`, sin conflictos: suma solo tres archivos de prueba) | R2 y R3 conformes en `90d2b4a3a`. Un revisor independiente leyó el dinero desde `9acea03e6` hasta `10923edd6` y comprobó que la unión solo suma esas tres pruebas: sin regresiones; publicidad 158 unitarias, 215 web y 520 de integración, en verde. La 206 sigue abierta y va con #1181: los retiros de negocios siguen apagados. CI del PR en verde (51977806171), pero saltea «Punta a punta financiero»: la completa, a mano, es la 51987387724 (la 51985426484 se colgó bajando el código y se canceló sin correr pruebas). Se fusiona solo con esa en verde |
| 304: al pagarse un turno, la entrega guarda la fecha y el monto entregado; las viejas se completan desde el asiento o el pago confirmado | sin PR | por escribir (E1) | R7, R1 |
| 305: el recorrido del dinero de punta a punta corre en la CI, y el control da rojo si no encuentra pruebas | sin PR | por escribir (T2) | R1 |
| 306: el aviso al equipo por un ticket vencido se dirige por el permiso `TICKET_ATENDER`, no por nombre de rol | sin PR | por escribir (E5) | R4 |
| 307: límites de las invitaciones por número | sin PR | por escribir (E12) | R5 |
| 309: al abrir una invitación que no corresponde, la app explica y ofrece una salida útil, sin «Reintentar» y sin decir de quién es | sin PR | por escribir (E4) | R2 |
| 311: al cambiar el número, la app manda un pedido de invitación nuevo; solo repite la clave al reintentar el mismo | sin PR | por escribir (E4) | R2 |
| 312: anular desde la app una invitación por número, con confirmación y solo quien administra (el servidor ya lo permite) | sin PR | por escribir (E4) | R2, R5 |
| 316: en el armador de tableros, mantener o repetir Enter no agrega el indicador de al lado | sin PR | escrita, `103fb3543`, rama `claude/e16-armador-enter-20261226` | Aprobada por un revisor independiente en `103fb3543`: 2387 unitarias, 121 de accesibilidad y 6 de 6 en navegador; sin el arreglo, la prueba nueva falla. Falta CI. A confirmar: 500 ms de freno, que ignora pulsaciones rápidas a propósito. Solo mira teclas: no cubre un lector de pantalla que active con click |
| Pruebas y pacto de la 302 | sin PR | `d20475df9` (E12) | revisión |
| Texto del cierre | sin PR | `672427062` | revisión |
| Cuota por pedido con su app | #1197 (borrador) | `f4ba6eaa7` y la app de E2, sin publicar | La app se publica ANTES que el servidor. Incluye la 286 (`0c9c8e696`; falta R1) |
| Mejora visual | sin PR | `77bd73a94` (V1) y piezas sin publicar | Cherry-pick, SIN `1e8b4b37d` ni `3e5991fe2`. Las imágenes de referencia se regeneran una vez |
| Contratos de eventos | #1147 | `5a5d9f6cb` | Actualizarla |
| Lo que espera permiso | — | ver más abajo | E2, E7, E9 y E10 |

## Última unión (#1196): qué lleva y quién lo aprobó

Definitiva: `61372503e`. Base `88e35be31`. Los vistos de una pieza no aprueban la unión: hacen falta sobre el commit final.

| Condición | Commit | Vistos | Falta |
|---|---|---|---|
| 228 con #1191 | `8c8f86192` | R4, R7; R1 leyó | R1 (corrida) |
| 234 (#1023) | `482350fc0` | R6 un punto | R1, R3 y R4 sobre la punta final |
| 250 | `59e8c56a6` | R1, R7, T2 | — |
| 258 | `4e693df23` | R4, R5, R6 | — |
| 261 (#1194) | `75a436eb2` | R1, T2 | R7 |
| 262, parte 1 | `a8bb4bfea` | R3, R4, T2 | — |
| 269 | `8ea5a0788` | R2; R1 leyó | — |
| 270 y cierre de la 238 | `ed885bb6c` | R7, T2 | R1 |
| 276 | `7f9fa697e` | R4, R5 | — |
| 279 y tareas por rol | `80cb911bc` | R5; R1 y R7 leyeron | R1 (corrida), R6, E2E completo |
| 280 | `73e5698ae` | R4, R5 | — |
| 209 (#1193) | `1ce683ec4` | R4 | — |
| Tableros | `d6a1fe868`, `045800a57` | R3, R7 | — |
| Negocios | `5502edc47` | R2; R3 hasta `6c2411594` | — |
| App | `57fd5adc1` | R2, R6 | — |
| Peso del panel | `7b9d5f368` | — | R3 |

Antes de fusionarla: que contenga cada commit de la tabla y NO contenga `f4ba6eaa7`, `0c9c8e696` ni `1e8b4b37d` (comprobado
sobre `26e19ad9f` y lo que se sumó después), los vistos de R1 a R7 sobre `61372503e` y toda la CI en verde.

**La CI de `61372503e` dio ROJO: no se fusiona así.** «E2E del backoffice (parte 2)», 8 pruebas, también al repetir: `visual-altas` y
`visual-gasto-y-cobro` en tablet, `visual-erp-360` (generar un estado) y `visual-guia-procedimientos` en móvil. Contenido más ancho
que la pantalla. Causa confirmada: el runner no tiene la fuente Inter y usa DejaVu Sans, más ancha. Probar siempre sin Inter instalada. Lo arreglan E14 (las tres primeras) y E16 (la guía), sobre
`61372503e`, sin aflojar las pruebas. Después: unir, vistos solo de esa diferencia y CI completa otra vez. El árbol esperado cambia.

**Vistos sobre `61372503e`, completos y sujetos a CI:** R1 (6.160 pruebas, 0 fallas), R2, R3, R4, R5 y R7, escritos en #1196; R6 (37 cargos,
249 pruebas de pantalla), por mensaje. La punta nueva los necesita otra vez, solo por la diferencia; R6 mira las cuatro pantallas corregidas.
«Punta a punta financiero» no corre en los PR por diseño: corre solo al entrar a `dev`, y tiene que dar verde ahí antes de
seguir. Ese verde solo prueba el envío de eventos (`OutboxE2ETest`): en el núcleo ejecuta cero pruebas. El recorrido del dinero
con servicios reales sobre la punta final de la corrida chica es obligatorio antes de TEST (T2).
T2 pasó con servicios reales sobre `50c9180b7`; le quedan 276, #1200 y devoluciones, sobre la punta final de la corrida chica.
D1 comparó las ramas y ensayó los datos: vale para `61372503e`.

**Condiciones de R7 para subirla:** publicar grupos, después aportes, después núcleo-financiero ·
`APORTAYA_RETENCION_VENCIMIENTO_CRON=-` hasta resolver las entregas sin pagar · correr
`docs/operacion/control-previo-del-libro-agregar.sql` después de subir y antes de cerrar ningún día ·
`REEMBOLSO_DE_OTROS_CANALES_HABILITADO=false`.

## Corrida chica (paso 1)

Rama `claude/e5-soporte-20261225-h32`, punta `7db59ce4cc74b78dddaef1c78cbaafaf1fe3eefd`, sobre `61372503e`, con todo en
`[skip ci]` y sin PR. Estado y pruebas en `docs/trabajo/2026-12-26-e5-corrida-chica/`. Backoffice completo en verde (2.509 pruebas). Falta: check de Java, integración
y app completa; sumar el commit de E13 que completa la 303 (prueba y bóveda: sin él `verificar_boveda` y `verificar_seguridad` dan rojo) y, si se aprueba, la 302; los vistos; abrir el PR hacia `dev` con un último commit sin `[skip ci]`.
Revisar siempre la punta: `9ac9f3ba0` y `c3f3ca864` sueltas ya no valen (se corrigieron en `b447e2152`).

| Condición | Commit | Vistos que faltan |
|---|---|---|
| 285 | `453031e1c` | R4 y R5 conformes |
| 262, partes 2 y 3 | `9ac9f3ba0` con `b447e2152` | R3 conforme; R4 lo renueva sobre la punta |
| 300, adjuntos del chat en el portal | `c3f3ca864` | R3 conforme; R4 lo renueva sobre la punta |
| 281 | `2a329924c` | R7 conforme |
| Guion del operador de TEST | `7d475afbf` | R4 lo leyó, sin objeciones |
| Extracto en la app | `7eaded9d1`, y `bfa6ea46b` con dos retoques más (E4, rama `claude/e4-app-marketplace-20261225-h28`) | Paso 2. R2 conforme en los dos. La versión vieja `89e12bcba` se sacó con `94ab544e1`: antes de sumar la nueva, revertir ese revert |
| 296 | `0b393c73a` | R4 y R5 conformes. Sin teléfono real |
| 299 (#1201) | `c5b65fb87` | R4 conforme |
| Guía que no se puede bajar (E16) | `83e57687c`, sacada con `5abea7ed5` | Paso 2 (313). Causa resuelta en `8ad7081be` (E16): un pedido en vuelo que fallaba después de navegar no se repetía. Para sumarla: revertir ese revert y encima ese commit. R6 |
| Texto de `AP-CU11-25` en la app: ya hay un retiro igual; esperar 10 minutos o cambiar el importe, sin «Volver a intentar» | `b575dc935` (E4, sobre `759e7cb77`) | R2 y R7 conformes. Obligatorio. Pendiente sin frenar: quien quiere otro retiro igual todavía no puede confirmarlo; llega con la app de E2 |
| Versión de contrato de la app, de "2" a "3": `CONTRATO_DE_LA_APP` en `scripts/generar_gateway.py` (regenerar Kong) y `versionDeContratoCompilada` en la app, juntas | `6381968a3` (E4, encima del anterior) | R4 conforme por lectura; T1 en vivo. Kong y la app nueva salen juntos. Obligatorio: sin esto la app instalada no avisa que hay que actualizar, y al comprar da un error genérico. R4; T1 en vivo |
| 303, semillas de tarifas sin repetidos | `c1d62f3a0` (E13, rama `claude/e13-semillas-sin-repetidos-20261226`, sobre `759e7cb77`) | R7 conforme (esquema y semillas; tarifas 445 pruebas, 0 fallas). R4 confirma la diferencia desde `4d2f017f0`. Obligatorio antes de subir a TEST. El control previo está en la guía de D1 |
| 302: quien crea un grupo puede invitar por número | `18e035a6c` (E12) | R5 conforme con servicios reales; R4 renueva sobre la punta. Publicar identidad y notificaciones antes que grupos |

R4 aprobó la 303 en `c1d62f3a0`. Su visto del resto, sobre `759e7cb77`, quedó sin efecto hasta que `RutasPorRolContratoTest` dé verde.
`test_listar_topicos.py` dio rojo una vez y verde once, sin causa conocida: si la CI lo muestra en rojo, investigarlo, no repetirlo.

**302, detalle.** Quien crea un grupo tiene el rol PARTICIPANTE. La consulta de supresión (notificaciones) y emitir y revocar la
invitación (identidad) piden `GRUPO_ADMINISTRAR`, que en la semilla solo tiene ORGANIZADOR, y grupos las llama con el token de
la persona. Criterio: grupos comprueba que quien invita administra ESE grupo y recién ahí llama con su identidad de servicio;
no se abre la supresión a PARTICIPANTE ni se suman permisos. Pruebas negativas: miembro que no administra, quien administra
otro grupo, sin sesión. R5 pide además: comprobarlo también al revocar; token de servicio con el alcance mínimo; registrar a la
persona que invita, no al servicio; tope por persona y la misma respuesta para cualquier número. Mientras tanto, **invitar con el enlace del grupo funciona**.

**Frenan el pase del paso 1:** 303, 275 repetida sobre la punta final, 204, 270, 261, 238, 258 con 239, 280, 285, el texto de
`AP-CU11-25`, la versión de contrato, el ensayo de T1 desde `2cb096d08` ida y vuelta, el ensayo de datos de D1 y la corrida
completa con iPhone. Avisar a quienes prueban: actualizar la app antes de entrar, invitar con el enlace del grupo, y que un
segundo retiro igual se rechaza hasta que pasen 10 minutos. En TEST no se aplican medidas sobre cuentas hasta la 293.

**El ensayo del pase está hecho, ida y vuelta, con datos** (T1, sobre `7db59ce4c`). Cómo repetirlo: rama
`claude/t1-permisos-reales-20261225-h28`, `docs/trabajo/2026-12-26-t1-ensayo-del-pase/REPORTE.md`. Sin medir: la construcción de imágenes
en el servidor. No cubierto: servidor, datos ni teléfono reales. Si se vuelve atrás, la app nueva muestra «Hay una versión nueva»:
no bloquea operar, pero hay que avisarlo.

**Al fusionar a `test`:** ni el mensaje ni el título del PR pueden decir `[skip ci]`; si lo dicen, no se construye la app y el pase
queda trabado. Si no arranca «APK de prueba (Android)», se lanza a mano sobre `test`. La app del commit exacto tiene que poder
bajarse antes de tocar el servidor (guía de D1, paso 5).

**Para el paso 2**, además: la app de E2 se publica antes que el servidor de la cuota y de la 286; `CUOTA_EXIGIR_SEGUNDO_FACTOR=true`
recién ahí; visual sin los dos commits excluidos; corrida completa forzada (`workflow_dispatch`) con iPhone.

## Trabajo hecho que NO está en GitHub

**26/12: el dueño decidió seguir sin estos archivos.** Nadie los espera: lo que haga falta se escribe de nuevo desde su condición.
Si aparecen después, sirven de referencia. Las ramas `claude/*` igual no se borran.

Cada una de estas sesiones espera el permiso del usuario en su propio chat para publicar. Mientras tanto dejó una copia
(`git bundle`) como archivo adjunto en ese chat: solo la puede bajar el dueño de la cuenta. Quien siga se la pide
y la abre con `git fetch <archivo> <rama>`.

| Sesión | Qué tiene | Commit local |
|---|---|---|
| E2 | App de la cuota, 205, 284 y 286 | `151e59329` |
| E10 | 249 y visual, 283. Publicar estas, con documentos limpios | `8536d020e` (249 sola: `fe636c76f`) y `8137c8b8e` (283) |
| E7 | Unión de negocios | `2feae1760` |
| E9 | 111 y 127, ya unidas con la 285 y la 296 | `f475dd0f2` |

**No borrar ninguna rama `claude/*` hasta recuperar esos archivos:** se apoyan en ellas, en particular en
`claude/e13-corrida-9-20261225` y `claude/e13-corrida-9-union-20261225`. Para abrirlos, en un clon completo: `git fetch origin` y después

- E7: `git fetch e7-pendiente.bundle 'refs/heads/*:refs/heads/recuperado/*'`
- E9: `git fetch e9-trabajo-sin-subir-2.bundle 'refs/heads/local/*:refs/heads/e9-recuperado/*'`
- E10: `git fetch e10-respaldo-14.bundle 'refs/heads/*:refs/heads/e10-recuperado/*'`

## Solo para PRODUCCIÓN, publicado

236 `4ab9b8286` · 230 y 240 `e59ece0c7` (reemplaza a #1188) · 253 `cb34e7f5a` · 266 `8957640a2` · 247 `8d61b2fe5` · 102 `19cf8138e` ·
92 `1ace9e0ec` (después de la 286) · 293 con la 282 `83fb8073d`.
191 `268f13c7a` · #1195 `5cbccc645` · `9df871d73` (E6) · 288 `da17241bb` (E4).
A medias, NO unir: 194 `cd479c1cb` · registros sin saldos `b649a8cc3` · movimientos sin identificadores `0c04567dd` (E1).
`e2a4d11dd` (E14, tope de compras): falta `CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE` en `infra/seeders/minimos/10-roles-y-permisos.json`.
#1181 (E1): trae por antecesores #1125 (133 y 188), la 84 y la 221. E1 la dejó unida sobre #1178 en
`ae358b3fe` (rama `claude/e1-dinero-servidor-20261225-h60`, núcleo 3.45.0): NO lista, 4 pruebas en rojo por la unión, y faltan R1 en #1125 y R7.
Va después de #1178, que funciona sin ella.
Cada una dice en su REPORTE qué falta.
268 `7d15828db` (E12, sin revisar) · 200 `ccb5d942a` (E11, sin revisar) · recuperación asistida `f80e5e554` (E17, sin revisar).
Por escribir: 308, respuestas de las invitaciones por número, y 310, supresión de las invitaciones (E12 con Cumplimiento; revisa R4).
Sin commit todavía: 292, 294, 297 y 301. 302 es de TEST. Lo de PRODUCCIÓN está en pausa; al reanudar, primero la 298.
Al unir 230/240 con la 261 chocan en `CU25DeclararIncumplimiento.java`: queda la llamada de la 261 (`aFavor.aplicar`), y
`CU25AtrasoDesestimadoTest` tiene que pasar. E6 agrega un control al unirlas.

## PR que se pueden cerrar

Se cierran con un enlace al que los reemplaza, recién cuando ese esté en `dev`. Las ramas no se borran.

- **Al entrar #1196** (dentro de #1189) (su punta está adentro; comprobado por ascendencia): #979 #983 #1008 #1012 #1013 #1026 #1041
  #1042 #1066 #1067 #1068 #1074 #1082 #1092 #1094 #1103 #1109 #1123 #1141 #1164 #1170 #1175 #1176 #1179 #1182.
- **Al entrar #1196**: #995 #1014 #1018 #1023 #1032 #1047 #1076 #1088 #1156 #1168 #1174 #1177 #1186 #1187 #1192
  #1193 #1194.
- **Al entrar #1197**: #1059 #1060.
- **Sin clasificar**: el resto de los PR `claude/*`. Su punta no es antecesora de ninguna unión, pero el contenido puede
  haber entrado por otro commit. Comparar por contenido antes de cerrar.
- **#1200**: su commit entra dentro de #1196; se cierra al entrar esa.
- **No tocar**: los de Pablo (#1003, #1011, #1020), dependabot y #972.

## Reglas para fusionar

1. El visto nombra el commit exacto. Si la punta cambia, se pide de nuevo.
2. Toda la CI en verde, al día con `dev` y sin conversaciones abiertas. Un control que no corrió no cuenta como verde.
3. Dinero, identidad y permisos llevan siempre el control completo.
4. Nadie aprueba lo que hizo. No se fuerzan ramas ni se saltean controles. No se suben topes ni tiempos para pasar.
5. `[skip ci]` en todo menos en el último commit de la corrida. Nunca en el título del PR ni en el mensaje de merge.
6. Antes de fusionar, comprobar por ascendencia que cada commit aprobado está adentro.
7. Si `dev` se pone roja, se frena todo.

## Controles

```bash
export REPO=/ruta/al/repo F1=/carpeta/de/trabajo   # hace falta un PostgreSQL 16 en PGHOST=/var/tmp/f1pg, puerto 55432
C=docs/operacion/fusion/controles
bash $C/todo.sh <commit> origin/dev origin/test    # compila, contratos, alarmas, bóveda y esquema sobre base existente
./gradlew :servicios:<x>:test :servicios:<x>:webTest :servicios:<x>:integrationTest
bash $C/fusion.sh <PR> <commit> <dev esperado> <árbol esperado> "<mensaje>"
```

- `./gradlew test` corre solo las unitarias. Las que usan base son `integrationTest`: sin ellas no hay prueba de dinero.
- El árbol esperado sale de `git merge-tree --write-tree <dev> <commit>`. `fusion.sh` no fusiona si algo no coincide.
- `esq.sh` usa el comparador del commit `722055921`; hay que tenerlo descargado.
- Las copias de `controles/` llevan las rutas como variables; con las rutas originales corrieron, estas copias no.
- Si «Release iOS» se cancela por falta de máquina, se relanza solo ese trabajo.

## Números libres

nucleo-financiero 3.46.0 · aportes 4.12.0 o 5.1.0 · grupos 3.14.0 · garantia 5.8.0 · publicidad 6.1.0 · identidad 2.40.0 · AP-CU08-25 · AP-CU06-06 · AP-CU69-21 · publicidad (sin E7) 5.4.0 ·
cumplimiento 3.8.0 · conversaciones 0.6.0 · transparencia 1.4.0 · auditoria 1.3.0 · tarifas 6.5.0 · notificaciones 1.7.0 ·
entregas 6.5.0 · erp 1.4.0 · ALR-67 · R-BIL-63 · R-UIF-26 · R-SEG-24 · R-GAR-30 · R-TAR-29 · AP-CU12-26 · AP-CU19-21 ·
AP-CU20-11 · AP-CU25-19 · AP-CU30-14 · AP-CU68-22. La última condición usada es la 316.
