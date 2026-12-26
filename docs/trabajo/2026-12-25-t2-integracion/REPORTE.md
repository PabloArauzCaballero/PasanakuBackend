# Reporte — T2 · Integración de todas las ramas

> **AVANCE: 48 / 57 — 84,2 %.** En la punta del paso 1 de TEST, `7db59ce4c`, el dinero entero PASA y cuadra, y las invitaciones PASAN. Falta la invitación desde la app (E4). Quedan fallas abiertas (abajo).

- Fecha: 2026-12-25 y 26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t2-integracion-20261225` (descartable: sin PR)
- Peldaño de evidencia alcanzado: `WRITTEN` como trabajo completo, porque hay fallas abiertas; por recorrido, ver las tablas.
- Lo último probado: `7db59ce4c`, los 17 servicios construidos de ahí, desde una base vacía. Qué se mostró de cada pantalla, con su commit: [MATRIZ-DE-LO-MOSTRADO.md](./MATRIZ-DE-LO-MOSTRADO.md).
- Algunos resultados se informan solo en privado a sus dueñas, hasta que su arreglo esté en `test` y `main`. Acá se dice que existen, no cuáles son sus pasos.

## Resultados de la vuelta 15 (`50c9180b7`, 17 servicios, el mayor cuadra)
| Recorrido | Resultado | Avisada |
|---|---|---|
| Alta del negocio, carga con QR, compra con entrega y segundo factor | PASA | F1 |
| Condición 270 | PASA completa | F1, E15 |
| Recargo cuando se acepta un descargo (261) | PASA: impago se anula, pagado se devuelve entre dos | F1, E6 |
| Recarga pagada que no se pudo acreditar | PASA, revisado a mano en el libro: se acredita una vez; quien propone no aprueba; cuatro aprobaciones a la vez, una sola entra. La corrida marcó FALLA por un error de la prueba, ya corregido y sin volver a correr | F1 |
| Cuota pagada que no se pudo aplicar | PASA: se aplica una vez, entre dos personas | F1 |
| Pagar a un proveedor (279) | PASA: repetido, mismo comprobante y seis a la vez, un solo pago y un asiento; de más y cero, rechazados; sin permiso, 403 | F1 |
| Pagos simulados desde la pantalla (234) | PASA: recarga con doble toque, retiro pagado y rechazado, un movimiento y un asiento cada uno; soporte no lo ve | F1 |
| Pagos simulados con perfil de producción (234) | PASA: con un interruptor puesto no arranca; con los dos apagados, 404 y sin menú | F1 |
| Cuota y otro gasto a la vez | PASA y cuadra | F1 |
| Entrega del turno, irse y volver | A medias. Irse y volver antes de iniciar: PASA. La entrega se pagó: Bs 300,00 una vez, orden acreditada, asiento 300/300 y el mayor cuadra, revisado en la base porque mi límite de tiempo cortó el recorrido antes de terminar. Lo que sigue después de la entrega no se ejercitó | F1 |
| Webs como en producción | PASA: el backoffice compila en 465,28 kB de 550 | F1 |

Para arrancar con perfil de producción, `nucleo-financiero` exige además `CUENTAS_LOGICAS_APTO_PRODUCCION=true` (con la confirmación escrita de
Contabilidad), `SOCIOS_RETIROS_HABILITADOS=false` sin dictamen L-11 y `SOCIOS_RETIRO_EXIGIR_LIGADO=true`. Sin eso se niega, y está bien que lo haga.

## Resultados de la vuelta 17 (`7db59ce4c`, punta del paso 1 de TEST)
| Recorrido | Resultado | Avisada |
|---|---|---|
| Base vacía, esquema y semillas nuevos, 17 servicios, backoffice y portal | PASA | F1 |
| El dinero entero, cada pedido dos veces | PASA y cuadra | F1 |
| Invitar por número con el rol común (302) | PASA: una sola invitación; la persona entra con el enlace; otra persona no | F1 |
| Revocar, y quien no puede invitar ni revocar | PASA | F1 |
| `notificaciones` apagado o colgado, e `identidad` colgada | PASA: 503 en 1 a 3 s sin crear nada; al volver, una sola | F1 |
| Invitar no envía ningún mensaje | PASA: 12 invitaciones por tres canales, ninguna fila nueva a los 10 s ni a los 5 min | F1 |
| Un caso límite de las invitaciones | Hallazgo anterior a la 302, informado en privado | F1 |

## Resultados de la vuelta 16 (`61372503e`)
| Recorrido | Resultado | Avisada |
|---|---|---|
| Quitarle el cargo a alguien con la sesión abierta (276) | PASA: el mismo token deja de servir en 0,3 s en `aportes`, núcleo y `erp`; al volver a entrar, 403; otra persona con el mismo cargo sigue | F1 |
| Quitarle un permiso a su rol (276) | PASA: 0,2 s; al volver a entrar ya no lo tiene | F1 |
| Invitar con `notificaciones` apagado o colgado (#1200) | PASA: 503 en 0 y 3 s, sin crear invitación ni enlace | F1 |
| Invitar otra vez cuando vuelve (#1200), con el permiso puesto a mano | PASA: tres a la vez con la misma clave y otra más, una sola invitación; con otra clave, 422 | F1 |
| Invitar a un teléfono con el rol común | Hallazgo abierto, informado en privado (condición 302) | F1 |
| Entrar por el enlace del grupo, todos con el rol común | PASA de punta a punta por HTTP: enlace, ver, pedir, aceptar y firmar. Sin probar en la app | F1 |
| Devoluciones contra el cierre del grupo | PASA y cuadra: antes, a la vez y después, una sola devolución; el aviso repetido no paga otra vez | F1 |
| El dinero entero, cada pedido dos veces | PASA y cuadra: carga, compra con entrega, retiro, aporte y entrega del turno; el aviso del banco reenviado y copiado con otro id no hace nada | F1 |

## Qué falta, en orden
1. Invitar desde la app, por número y por enlace del grupo (E4).
2. Repetir la recarga trabada con la prueba corregida, sobre la punta final.
3. La 276 por la pantalla del backoffice.
4. Del paso 2 de TEST, no antes: 224 y 286. Cuando entren: 120 (E7), 215 (E8), 208 (E2), 283 (E10).

## Cómo levantar los 17 servicios
Necesita Docker, Java 21, Node con Corepack y unos 15 GB libres. **Borra** los contenedores `aportaya-*` y `t2-*` y el volumen `aportaya-datos-pg`.
```text
# en un árbol de la punta, con la carpeta recorrido/ de esta rama copiada en el mismo lugar
yarn install --immutable
SIN_COMISION=1 bash docs/trabajo/2026-12-25-t2-integracion/recorrido/stack/levantar.sh <TMP> jars imagenes stack
./gradlew generateOpenApiClients --no-parallel      # antes de las webs
bash docs/trabajo/2026-12-25-t2-integracion/recorrido/stack/levantar.sh <TMP> webs   # backoffice :4300, portal :4301
python3 docs/trabajo/2026-12-25-t2-integracion/recorrido/recorridos_t2.py <TMP> d e     # alta del negocio y compra
python3 docs/trabajo/2026-12-25-t2-integracion/recorrido/control.py cuadre              # el mayor
```
- Al cambiar de árbol, borrar `servicios/*/build/generated*`: jOOQ lee la base viva.
- Al reiniciar `identidad`, reiniciar los demás: su clave de firma vive en memoria y sin eso contestan 401.
- Un guion por vez: comparten claves y personas de prueba.
- El tope de altas por día está subido solo en `stack/override.yml`, no en los entornos.
- Los guiones de 234, 261, 270, 276, 279 y #1200 no están publicados: se le entregaron al usuario en privado.

## Resultados de las vueltas 8 a 14
| Recorrido | Resultado | Avisada |
|---|---|---|
| La compra que nadie entrega (250), con los dos servicios reales | PASA, `evidencia/compra-que-nadie-entrega.txt`; un caso límite pasó a la condición 291 | E1, F1, R2 |
| Pagar la cuota con saldo en 1, 20 y 60 grupos (#1184) | PASA, `evidencia/muchos-grupos.txt` | F1, E1 |
| Recarga vencida, pagada tarde, repetida o con otro importe (#1186) | PASA en `32b835128`, doce casos | E6, F1 |
| Misma clave y otro código en transferir, QR y retirar | PASA sobre #1162 | E1, F1 |
| Traspaso, reemplazo y disolución apagados (185) | PASA por HTTP, y E8 por pantalla | E12, F1 |
| ERP: compra, pago, cobro y anulación con Kafka real | PASA; falta la alarma de lo que queda en espera (217) | E14 |
| Fotos y audios del chat (262) | A medias: ver abajo | E5, E7, E10 |
| Reinicio del núcleo con Kong | Sin conclusión: el corte no se reprodujo con ninguno de los dos | E10 |

- Foto de la vuelta 7: `dev` 166d34669, #1052 e50dd4fce, #1095, #1102, #1104, #1113, #1114 y E15 `-h8-union`, sobre lo de la vuelta 6. Aparte, cada una sola: #977 (bca126579), `-h14` de E11 (a4fa91f49 y 91cee974b) y la cadena de la cuota (374fce9c8 + b71a7c8da + 00b76c3d7).

## Resultados de la vuelta 7 (17 servicios reales detrás de Kong)
| Recorrido | Resultado | Avisada |
|---|---|---|
| Ciclo completo con alguien que se retira (#1048) | PASA. El cierre corre una vez por hora: el guion esperaba menos | F1, E11 |
| #977 sola: beneficiarios, compra deshecha, entregar y cancelar a la vez, sesión de otro negocio | PASA | F1, E3, orquestadora |
| Retiro con cuota vencida, libro apagado al repartir, reembolso antes, a la vez y después | PASA por plata; la clave repetida daba 403 | E11, F1 |
| Cadena del pago de una cuota, con el segundo factor encendido y apagado | PASA por plata; un mensaje equivocado | F1, E1, E2 |
| Seis toques del QR (#1104), 6 vueltas | PASA | E1 |
| Tope de tres retiros por día (#1095) | PASA: el cuarto da AP-CU40-03 | E1, A1 |
| Aviso de «cobré mi turno» (#1114) | PASA: importe y persona correctos, uno solo | E12 |
| Cuota pagada con cuenta de servicio exigida (#1099) | PASA | D1 |

## Hallazgos abiertos

**Nuevo, no mueve plata (dueña: `entregas`, a confirmar):** una entrega pagada queda en `ENTREGADA` con `fecha_entrega` vacía y
`monto_efectivamente_entregado` en 0,00: ningún código de `servicios/entregas` escribe esos dos campos al acreditarse. La app lee esa fecha en «Mi cobro»
y `TurnosEntregadosRepositorio` ordena por ella. Propuesta: escribir los dos en la misma transacción que pasa a `ENTREGADA` (`AcreditacionDePago`).
| Prioridad | Hallazgo | Avisada |
|---|---|---|
| Bloquea despliegue | El backoffice no se construye en modo de producción: la carga inicial da 566 kB y el máximo es 550 | E16, E13, F1 |
| P2 | Al negocio no le llegan los mensajes, fotos ni audios del chat: su lista de miembros está vacía | E7, condición 120 |
| P2 | Con el almacén de archivos caído, el primer pedido espera de 38 a 71 s | E10, condición 283, arreglo sin publicar |
| P2 | Ningún rol puede pagar a un proveedor desde la pantalla | E14, condición 279 |
| P2 | Con más de 50 grupos, lo comprometido saldría corto (leído, no probado) | E1, con #1191 |
| Choque | #1023 contra la última unión: resuelto por E5 en `482350fc0` | E5, E13 |

### De la vuelta 7, sin volver a comprobar
Quedan como estaban hasta repetirlos sobre la punta final. Cerró uno: repetir el retiro del grupo con la misma clave ya no da 403.

| Prioridad | Hallazgo | Avisada |
|---|---|---|
| P1 | Cobro del negocio trabado si muere `tarifas` durante la entrega: sigue en bca126579 | E3, arreglo en su `-h2`, espera permiso |
| A decidir | En TEST, con los valores por omisión, ningún negocio se puede aprobar: sin listas el control da 503. Y el nivel del representante viene en INTERMEDIO, no BASICO | D1, F1 |
| A decidir | En TEST el segundo factor de la cuota está apagado: la protección de 24 h tras recuperar la clave no actúa | F1, E1 |
| P2 | Seis toques al pagar una cuota con saldo justo: se cobra una vez, pero uno ve «no te alcanza» | E1, arreglo en `-h29` |
| P2 | Pagos y cobros del ERP trabados hasta 24 h con la misma clave si muere a mitad | E14, arreglo en `-h9`, sin repetir |
| P2 | La confirmación del retiro del negocio no queda atada al monto ni al destino | E1, `-h25`, sin repetir |
| A coordinar | La app no manda la confirmación nueva de la cuenta donde se cobra | E1, E2 |

## Destrabes de T2 vigentes
Los del ensayo están en `recorrido/stack/override.yml`, y `control.py variables` da el motivo de cada uno. Además: comisión sintética del 2 %, dos personas con alias en el grupo de demostración, y la confirmación de cuota y de cuenta apagada solo para el ciclo completo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | Todas las ramas unidas y derivados regenerados | `git diff --diff-filter=U --name-only` | PASS, vacío |
| H1.S2.M1 a M3 | Base desde cero, humo, compilación | `levantar.sh jars`, `probar_humo.py`, `./gradlew testClasses` | PASS, 174 OK y 0 FALLA |
| H2.S1.M1 a M8 | Stack y recorridos a a g | `recorridos_t2.py`, `autenticador.cjs` | PASS, `evidencia/recorridos-vuelta-6.txt` y `autenticador-por-pantalla.txt` |
| H3.S1 y H3.S2 | Roturas y caídas | `recorridos_t2.py r1` a `r13` | PASS |
| H3.S3.M5 y M6, H3.S4.M1, M2, M4 y M5 | Vuelta 7 | `retiro_vencida.py`, `cadena_cuota.py`, `recorridos_t2.py kyb desh otro r3` | PASS, `evidencia/recorridos-vuelta-7.txt` y `cadena-de-la-cuota.txt` |
| H3.S4.M3 y H3.S5.M1 a M4 | Vueltas 8 a 14 | tabla de arriba | PASS |
| H3.S3.M1 a M4 | Escenarios de dinero, adjuntos, retiro del negocio, control del ensayo | `dinero_p1.py`, `control.py` | PASS, `evidencia/dinero-p1.txt` y `variables-ensayo-contra-test.txt` |

## A medias
### H1.S2.M4, M5 y M6 — Suites de backend, webs y app
- Qué anda: con las puntas nuevas compilan las pruebas de backend, el backoffice y el portal.
- Qué no anda: en la vuelta 5 fallaban 29 de backend, casi todas por choques entre ramas, y 1 de la app (`/identidad/avisos`).
- Qué falta exactamente: correr las tres suites con las puntas nuevas.
- Dónde quedó: en la rama; compila.

### H1.S2.M7 — Guardias
- Qué anda: en la vuelta 5, carriles, maqueta y sin capturas.
- Qué no anda: bóveda y seguridad, por índices y cifras citadas.
- Qué falta exactamente: recalcularlas al fusionar.
- Dónde quedó: sin tocar, son archivos ajenos.

### H3.S5.M5 — Fotos y audios del chat
- Qué anda: foto, M4A y Ogg llegan iguales a quien los manda; nadie ajeno los baja, tampoco pidiendo el enlace.
- Qué no anda: el negocio recibe 404 (condición 120), y con el almacén caído la espera es larga (283).
- Qué falta exactamente: repetirlo cuando entren las dos.
- Dónde quedó: guion listo.

### H3.S5.M10 — Matriz
- Qué anda: versión 8, con lo de E8 y E9 por pantalla.
- Qué no anda: quedan filas de dinero e identidad sin probar.
- Qué falta exactamente: las que la matriz marca.
- Dónde quedó: `MATRIZ-DE-LO-MOSTRADO.md`.

### H3.S3.M8 — App contra el stack
- Qué anda: nada demostrado.
- Qué no anda: la compilación web se cortó con el reinicio.
- Qué falta exactamente: compilar, servirla en `localhost:4200` (el único origen que admite Kong en local) y recorrerla.
- Dónde quedó: `apps/movil`, sin cambios propios.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S5.M16 | DESCARTADO para T2 | lo hace E4: en el contenedor de T2 no hay Flutter ni disco |
| H3.S3.M7 | TODO | nada; es de T2 |

## Evidencia
- Vuelta 15, salida literal: `evidencia/vuelta-15.txt`.
- `evidencia/`: `dinero-p1.txt`, `recorridos-vuelta-6.txt`, `rama-977-unida.txt`, `autenticador-por-pantalla.txt`, `variables-ensayo-contra-test.txt` y las de vueltas anteriores.
- Guiones: `recorrido/` (`stack/levantar.sh`, `recorridos_t2.py`, `dinero_p1.py`, `control.py`, `autenticador.cjs`, `webs.cjs`).
- Artifact de capturas: ninguno, sin cambio visual propio. Miré dos de las pantallas del autenticador; las del backoffice solo por errores de red y consola.

## No cubierto
- La actualización de una base que ya tiene datos: `7db59ce4c` cambia esquema y semillas, y T2 siempre parte de una base vacía. TEST tiene datos.
- En el dinero entero, la billetera y la tienda usan una persona y el grupo usa otras: no es una sola persona de punta a punta. El banco es simulado.
- El enlace del grupo en la app, vencido o con `notificaciones` apagado; invitar siendo ajeno al grupo.
- El portal en pantalla lo recorrió E9, sin Kong; T2 no lo abrió en esta vuelta.
- La espera real de 24 h (personas) y de 72 h (negocio): se usan valores cortos.
- La devolución del banco tras avisar el cobro, la app en estos recorridos y el pago automático de la cuota.
- Lo que TEST carga en Coolify: nadie lo vio.
- El recorrido de un teléfono, otros tamaños de pantalla y el tema oscuro.
- MinIO (se usa un doble de S3) y la salida real a un banco.

## Desvíos del plan
- Se agregó H3.S3 a pedido de la orquestadora, y la prueba de #977 unida a pedido de F1.
- El paso `webs` de `levantar.sh` no se corrió: las webs se levantaron con comandos sueltos.
- El contenedor se reinició y cortó el ciclo completo y la compilación de la app.

## Riesgos residuales
Las uniones son mías y provisorias: un verde acá no aprueba la fusión de esas ramas.

## Decisiones y ambigüedades
- R-CTB-17: se tomó la versión de E14 que usa el reloj de la base; confirmada por E14.
- El control de dueño de la base: se tomó el de D1; confirmado por D1 y E13.
- Saldo máximo: se controla al recargar y no al recibir. Decisión de cumplimiento; E1 la elevó.
