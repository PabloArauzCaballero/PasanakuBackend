> **AVANCE: 9 / 17 — 52,9 %.**

# Reporte — Quinta tanda hacia `dev`

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-tanda-cinco-20261227`, sobre la cuarta (`4a458dfd2`). Sin PR abierto.
- Peldaño: `RUNS` para la unión: compila todo y no queda ningún rojo conocido, pero la integración entera corre en la CI sobre el SHA final. Nada se desplegó.

## Qué entró
| Orden | De | Qué trae |
|---|---|---|
| 1 | #1118, #1125 y #1181, por `ae358b3fe` | Los retiros de negocio se despachan, un negocio frenado no retira, y lo acumulado espera dos firmas |
| 2 | #1185 | Se marca cuándo salió el retiro hacia el banco |
| 3 | #1119, solo `9dd5dbf7e` | El aviso del proveedor apura una recarga; no la acredita |
| 4 | #1172 | Asentar hechos viejos que Kafka ya no guarda. Ampliado a `aportes` y a la entrega devuelta, que su propio contrato exigía |
| 5 | Revisión de la cuarta tanda | Prueba de la clave vieja en entrega y cobertura; el diagnóstico de billeteras ve lo mismo que el trabajo que las completa y lista los asientos repetidos; procedimiento [completar-billeteras](../../operacion/completar-billeteras.md) |

## Qué quedó afuera
| PR | Por qué |
|---|---|
| #1110, #1100 | La cuarta tanda ya trae ese trabajo terminado. Comparado por contenido |
| #985 y las cuatro ramas `f1-cierre-*` | Van en la sexta tanda, por pedido de la coordinadora. `cierre-links` contiene #985 |
| #1139 | Espera a Contabilidad |
| #1060, #1149, #1197 | El dueño decidió que no piden código |
| #1003, #1011, #1020, #972 y dependabot | Fuera del encargo |

## Choques y arreglos de la unión
| Archivo | Cómo quedó |
|---|---|
| `nucleo-financiero.yaml` | **3.50.0**, con las notas de las cuatro piezas |
| `FrenoPorHttp`, `VinculosPorHttp` | Aceptan campos que no conocen, como exige `LectoresDeOtrosServiciosTest` |
| `CU11SimulacionDeOperacionTest`, `SimulacionDeOperacionEnProduccionWebTest` | Contestan el freno. La primera comprueba además que sin dos firmas el retiro no sale (`AP-CU11-23`) |
| `PoliticaDeAcceso` | Las entradas de los dos lados |
| Esquemas de `publicidad.socio_frenado` y `socio_liberado` | Los saca el generador: nadie los publica todavía. Quedan sus pactos, y constan en `eventos-sin-oyente.json` |
| `generar_compose.py` | `RECARGA_AVISOS_SECRETO` entre los secretos declarados |
| `ConsultarCatalogoDeDatosTest` | Suma `corrida_de_atrasados` a la lista exacta de `aportes` |
| `BaseDeReenvio` | Pide la imagen de Kafka como las demás pruebas; así la CI la baja del espejo |
| `AlarmasDeDineroContratoTest` | Declara que `ConsumidorDeFrenosDeSociosKafka` no mueve plata: frena o libera a un negocio |
| `RetirosConProveedor` | El freno se mira antes de **cada** envío. Antes, con dos réplicas, podía salir un retiro con el freno ya anotado |
| `DespacharRetiros`, `ColaDeRetirosRepositorio` | Con los retiros de negocio apagados, al que quedó en camino solo se le pregunta al banco: no se lo vuelve a mandar |
| `BaseDeSocios` (pruebas) | La cuenta sintética de ingresos es `INGRESO`, no `PASIVO`: `costoEnElAsiento` dependía del orden de las clases |
| Kong, las dos rutas de avisos | Tope de 64 KB y de 30 por segundo, 900 por minuto |
| Backoffice, Retiros pendientes | Se agrega la pantalla para firmar la liberación: las dos operaciones no tenían dónde usarse |

## Orden de despliegue
Va después de la cuarta tanda, y no cambia el orden de ella.
1. **Base primero:** `sql/aplicar.sql` y `60_semillas/sembrar.sql`. Agrega siete columnas y cuatro tablas `corrida_de_atrasados`. No borra nada.
2. **Temas de Kafka, antes de los servicios:** `bash despliegue/host/crear-topicos.sh aportaya-kafka`. Saca la lista del código y se
   puede repetir. Crea los `aportaya.<tipo>.atrasados`, `aportaya.publicidad.socio_frenado`, `aportaya.publicidad.socio_liberado` y la
   cola muerta (`.DLT`) de cada uno. El broker no crea temas solo: sin este paso, el oyente que falla detiene su partición.
3. **`nucleo-financiero`**, que es quien los lee; después `aportes`, `entregas`, `garantia` y `tarifas`; al final, `auditoria`, Kong y el backoffice.
4. **Variables nuevas, las tres pueden quedar vacías:** `RECARGA_AVISOS_PROVEEDOR`, `RECARGA_AVISOS_SECRETO` y `SOCIOS_RETIROS_DESPACHO_DESDE`.
5. **Apagar `SOCIOS_RETIROS_HABILITADOS` donde esté encendido, TEST incluido**, y no encenderlo. Un comentario de `application.yml` decía
   que el compose de TEST lo encendía: no es así, lo manda en `false`, y solo queda encendido si alguien cargó la variable. Corregido. El retiro pregunta a `publicidad` si el negocio está frenado, y esa consulta solo existe en
   `claude/e7-kyp-proveedores-20261225`, que no entró. Sin respuesta, el retiro se rechaza.
6. **No encender `COMPLETAR_BILLETERAS_HABILITADO`** sin seguir [completar-billeteras](../../operacion/completar-billeteras.md): antes se listan los
   asientos `ENTREGA` y `COBERTURA` sin devolución repetidos por `origen_tipo` y `origen_id`; si sale alguno, lo mira Contabilidad.
7. Reenviar atrasados es aparte y pide el visto de Contabilidad: [asentar-atrasados](../../operacion/asentar-atrasados.md).
   Cuatro de los tipos mueven saldos, y un asiento hecho a mano se duplicaría.

## Vuelta atrás
1. **Antes de volver:** `SOCIOS_RETIROS_HABILITADOS` apagado y **ningún retiro de negocio en camino**: la versión anterior no conoce las
   dos firmas ni la fecha de despacho. Se ve en Retiros pendientes, o con `estado = 'EN_PROCESO'` en `orden_retiro`.
2. **La base no se revierte.** Las columnas y las cuatro tablas solo se agregan; la versión anterior no las usa. Los asientos y los
   movimientos tampoco se tocan: si algo quedó mal, va un contra-asiento.
3. **Orden:** primero Kong y el backoffice; después los que emiten (`aportes`, `entregas`, `garantia`, `tarifas`) y `auditoria`; **`nucleo-financiero` al
   final**. Si volviera antes, los `.atrasados` quedarían sin nadie que los lea y la ruta nueva del aviso daría 404.
4. **Avisos `.atrasados` pendientes:** no arrancar corridas nuevas y esperar a que los oyentes terminen antes de volver
   `nucleo-financiero`. Los que queden vencen solos en Kafka: no se pierden, siguen en `evento_dominio`, pero hay que reenviarlos.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los PR abiertos clasificados por contenido, y la lista de los que se pueden cerrar, enviada a la coordinadora | tablas de arriba | HECHO |
| H1.S1.M2, M3 y M4 | #1118, #1125, #1181, #1185 y el aviso de #1119, unidos | `nucleo-financiero` completo | PASS: 1447 de integración, 317 unitarias, 247 web y 47 de contrato, sin fallas ni salteadas · [segunda revisión](./evidencia/segunda-revision.txt) |
| H1.S1.M10 | Una entrega o cobertura guardada con la clave vieja no mueve la plata otra vez, y el diagnóstico ve lo mismo que el trabajo | las tres clases `CU24…Billetera…` | PASS; con el sabotaje fallan 3 de 4 · [pruebas](./evidencia/pruebas.txt) |
| H1.S1.M11 | Los seis arreglos de la primera revisión | `test_generar_gateway.py`; Kong 3.9.1 con perfil `production` | PASS: 65536 bytes → 204, 65537 → 413; 80 a la vez → 30 pasan y 50 dan 429 · [segunda revisión](./evidencia/segunda-revision.txt) |
| H1.S1.M12 | Los arreglos de la segunda revisión | `*CU149NegocioFrenado*`, `*CU149DespachoDeNegocio*`, `*CU11DespachoDeRetiros*` | PASS; sin los arreglos fallan las cuatro pruebas nuevas · la misma evidencia |
| H1.S1.M13 | La pantalla para firmar la liberación | `test:front`, a11y y E2E visual | PASS: 2484, 121 y 36; capturas miradas en 3 tamaños y 2 temas · la misma evidencia |
| H1.S2.M1 | Generados al día y los 18 verificadores en 0 | `regenerar.sh --rapido`, `generateOpenApiClients`, `@aportaya/simulado build`, `verificar_*.py` | PASS · [verificadores](./evidencia/verificadores.txt) |

## A medias
### H1.S1.M5 — #1172, asentar atrasados
- Qué anda: compila; unitarias, web y contratos en verde, y la integración de `comun-mensajeria` y `nucleo-financiero`.
- Qué no anda: nada conocido.
- Qué falta exactamente: que termine, en la CI sobre el SHA final, la integración de `aportes`, `entregas`, `garantia` y `tarifas`.
- Dónde quedó: en esta rama, que compila.

### H1.S2.M2 — Pruebas de los módulos tocados
- Qué anda: lo de arriba, y los rojos que aparecieron, corregidos.
- Qué no anda: nada conocido.
- Qué falta exactamente: la misma integración, y la app Flutter.
- Dónde quedó: las corre la CI sobre el SHA final.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M6, M7 | DESCARTADO | La cuarta tanda ya lo trae |
| H1.S1.M8, M9 | DESCARTADO | Van en la sexta tanda |
| H1.S2.M3 | TODO | Que termine la CI sobre el SHA final |
| H1.S2.M4 | TODO | Que #1208 esté en `dev`, la CI en verde y el visto de la revisión sobre ese SHA |

## Evidencia
- [Pruebas](./evidencia/pruebas.txt) y [verificadores](./evidencia/verificadores.txt).
- [Base](./evidencia/base.txt): actualizar dos veces una base con datos no pierde filas y deja el mismo esquema que una nueva; humo 197 de 197.
- [Segunda revisión](./evidencia/segunda-revision.txt): pruebas nuevas, con y sin su arreglo; topes de Kong; pantalla de liberación.
- Artifact de capturas: las de Retiros pendientes las publica el E2E visual de la CI sobre el SHA final.

## No cubierto
- El freno contra `publicidad` de verdad: se probó con dobles (deja pasar, frena y no contesta).
- `COMPLETAR_BILLETERAS_HABILITADO` sobre datos de producción.
- El aviso de recarga contra el proveedor real, y el reenvío de atrasados con datos de producción.

## Desvíos del plan
- #1110 y #1100 no se sumaron: ya estaban en la cuarta.
- #1172 se amplió a tres hechos más, porque la cuarta suma asientos que su prueba de contrato obliga a cubrir.

## Riesgos residuales
- **Para Tesorería:** un retiro de un negocio frenado no se cancela. Queda en la lista, con el importe retenido, hasta que se libere al negocio; entonces sale solo.
- **Antes de contratar un banco real:** un rechazo que el banco no explica hoy se aplica solo, como cualquier otro: se libera lo retenido y se puede
  volver a pedir. Lo tiene que decidir una persona. Queda escrito en `BancoPagador`. Con los proveedores de prueba no mueve plata real.
- Encender los retiros de negocio antes de que exista la consulta de `publicidad` rechaza todos los retiros de negocio.

## Decisiones y ambigüedades
- Un asiento reenviado lleva la fecha del día en que se asienta: a confirmar con Contabilidad antes del primer reenvío.
