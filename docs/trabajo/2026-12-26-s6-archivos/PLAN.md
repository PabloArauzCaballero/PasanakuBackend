# Plan — Fotos sin metadatos, subidas acotadas y grupo «En curso» (111, 127 y 225)

- Fecha: 2026-12-26 · Repo: PasanakuBackend · Rama: `claude/s6-archivos-20261226`, sobre `2dd060be4`
- Predecesores: 285 (`453031e1c`) y servidor de la 225 (`7bf800bba`), los dos ya en la base
- Resultado observable: la foto queda guardada sin ubicación ni datos del teléfono; una subida sin permiso o pasada de peso se
  rechaza sin cargarla en memoria; el detalle de un grupo que empezó dice «En curso»
- Kill-test: subir un JPEG con GPS y buscar la marca en el objeto guardado · contar cuántos bytes se leen de una subida sin
  permiso · abrir el detalle de un grupo iniciado (CONFORMADO)

## Descubrimiento (en la base)
| # | Hecho | Dónde |
|---|---|---|
| D1 | El limpiador existe y se usa solo al ENTREGAR perfil, chat y soporte | `AlmacenS3Adaptador.leer` |
| D2 | Publicidad ya limpia al guardar las fotos de producto y de anuncio | `FotosDelProducto`, `ImagenesDeAnuncio`, `VistaPreviaDeCatalogo` |
| D3 | El ZIP del catálogo se guarda tal como llegó, con sus fotos | `CU144CargarCatalogo` |
| D4 | La cédula, los comprobantes y los documentos de negocio no se tocan: son evidencia | `AmbitoArchivo.quitaElRastro` |
| D5 | Las rutas leen el archivo entero antes de llamar al caso de uso, que es quien mira permiso y peso | `RespuestasDelTicket`, `RutasDeMensajes`, publicidad |
| D6 | Spring recibe el archivo antes de `@Permiso` (`resolve-lazily` apagado) y nada limita cuántos hay en memoria a la vez | `application.yml` |
| D7 | La 225 ya está completa en la base: iniciar es el único paso a `CONFORMADO`, la app lo muestra «En curso» y los indicadores lo cuentan. Solo queda verificarla | `e28d0a563`, `7bf800bba` |

## Alcance
- IN: lo de arriba, con pruebas · OUT: analítica y chats de negocios (otra sesión); limpiar lo ya guardado (la 285 lo cubre al
  entregar); cambiar el estado del grupo
- Ambigüedad: «las fotos» de la 111. Supuesto: las mismas que la 285 (las que ve otra persona). Confirmar con la coordinación

## H1 — Las fotos se guardan sin metadatos (111)
**CA:** Dada una foto con ubicación, cuando se sube, entonces el objeto guardado no la tiene y se ve derecha. **DoD:** MinIO real. **Estado:** HECHO
### H1.S1 — Guardado
**CA:** peso y huella son los del archivo guardado. **DoD:** suites de abajo. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El almacén limpia al guardar | Sin marca; con orientación; cédula intacta | `:plataforma:comun-archivos:test` | HECHO |
| H1.S1.M2 | Soporte guarda el peso limpio | Fila = objeto | `conversaciones` integración | HECHO |
| H1.S1.M3 | Chat guarda el peso limpio | Fila = objeto | `conversaciones` integración | HECHO |
| H1.S1.M4 | El ZIP del catálogo se guarda con las fotos limpias | Sin marca en el ZIP | `publicidad` integración | HECHO |

## H2 — Permiso y peso antes de leer, con memoria acotada (127)
**CA:** Dada una subida sin permiso o pasada de peso, entonces no se carga en memoria. **DoD:** HTTP real. **Estado:** HECHO
### H2.S1 — Lectura
**CA:** varias a la vez no pasan del cupo. **DoD:** suites de abajo. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Pieza única que lee dentro de un cupo de memoria | 40 a la vez no pasan del cupo | `:plataforma:comun-dominio:test` | HECHO |
| H2.S1.M2 | `@Permiso` se decide antes de recibir el archivo | 403 sin partes leídas | `comun-web` y HTTP real | HECHO |
| H2.S1.M3 | Perfil y KYC | Pasado de peso: cero bytes leídos | `identidad`, `kyc` | HECHO |
| H2.S1.M4 | Soporte | Ticket ajeno: cero bytes leídos | `conversaciones` | HECHO |
| H2.S1.M5 | Publicidad | Socio ajeno: cero bytes leídos | `publicidad` | HECHO |
| H2.S1.M6 | Chat | Conversación ajena: cero bytes leídos | `conversaciones` | HECHO |

## H3 — El grupo que empezó dice «En curso» (225)
**CA:** Dado un grupo iniciado, su detalle dice «En curso». **DoD:** widget y capturas. **Estado:** HECHO
### H3.S1 — Pantalla
**CA:** sin iniciar sigue igual. **DoD:** `flutter test`. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Etiqueta del detalle | Iniciado: «En curso»; el que junta gente, no | `flutter test` dirigido | HECHO |
| H3.S1.M2 | Los indicadores lo cuentan (servidor) | La prueba de la base pasa | `CU69CicloRolRealTest` | HECHO |

## H5 — Ajustes de la revisión
**CA:** Dada la revisión de la 111 y el pedido de medir la 127, cuando se sube una foto, entonces lo que se guarda conserva su orientación en los tres formatos y lo ocupado está medido.
**DoD:** las microtareas de abajo, con salida en `evidencia/`.
**Estado:** HECHO

### H5.S1 — Limpiador, nombre y memoria
**CA:** los cuatro puntos de la revisión y la medición quedan con prueba.
**DoD:** ver cada fila.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Orientación con dos EXIF, en PNG y en WebP | Vale la primera que la trae y queda sola | `ImagenSinMetadatosOrientacionTest` → verde | HECHO |
| H5.S1.M2 | Lo que no trae imagen no es una foto | JPEG, PNG o WebP sin imagen adentro: rechazado | `ImagenSinMetadatosOrientacionTest` → verde | HECHO |
| H5.S1.M3 | La foto de perfil no guarda el nombre original | El objeto del MinIO real no lo tiene | `CU152FotosSinRastroAlSubirMinioRealTest` → verde | HECHO |
| H5.S1.M4 | Memoria medida con 40 fotos de 10 MB a la vez | Lo ocupado no pasa del cupo | `CU152MemoriaMinioRealTest` → verde | HECHO |

## H6 — La 127 dentro del contenedor
**CA:** Dado un servicio con los límites del despliegue, cuando llegan 40 subidas de 10 MB a la vez, entonces el proceso sigue vivo, las que no entran reciben 503 en segundos y un pedido común se responde mientras tanto.
**DoD:** la medición con la imagen real, más la regresión.
**Estado:** HECHO

### H6.S1 — Recibir, esperar y guardar dentro de los límites
**CA:** los cuatro puntos de la segunda revisión quedan con prueba. **DoD:** ver cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Límite de lo que se recibe a la vez | El que no entra recibe 503 sin que se lea su cuerpo | `FiltroDeRecepcionTest` → verde | HECHO |
| H6.S1.M2 | Esperas por debajo de la app y de la puerta de entrada | Espera + guardado < 12 s y < 15 s, leídos de sus archivos | `PlazosDeSubidaTest` → verde | HECHO |
| H6.S1.M3 | El catálogo reserva por lo descomprimido, con un tope menor | Un ZIP chico que crece reserva lo que va a ocupar | `CU144CupoDelCatalogoTest` → verde | HECHO |
| H6.S1.M4 | Tiempo límite al guardar en el almacén | Con el almacén colgado se corta en su plazo | `AlmacenColgadoTest` y `AlmacenDelSocioPorMinioTest` → verde | HECHO |
| H6.S1.M5 | Medición con la imagen real y los límites del compose | 40 × 10 MB: vivo, 503 en segundos, pedido común respondido | `evidencia/127-imagen-real.txt` | HECHO |
| H6.S1.M6 | Regresión y controles del cambio | 0 fallas | `./gradlew` por módulo, `verificar_*` | HECHO |

## H7 — Lo que pidió la revisión de la 127
**CA:** Dadas descargas y subidas de 10 MB mezcladas en el contenedor, entonces el servicio sigue vivo. **DoD:** medición y regresión. **Estado:** HECHO

### H7.S1 — Descargas y ajustes
**CA:** los seis puntos quedan con prueba o explicación. **DoD:** ver cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Lo guardado limpio se entrega de corrido; lo viejo toma cupo hasta entregarse | Descarga sin cargar el archivo | `comun-archivos`, integración de conversaciones | HECHO |
| H7.S1.M2 | Publicidad entrega de corrido | Ídem | integración de publicidad | HECHO |
| H7.S1.M3 | La prueba del almacén colgado con margen de arranque | Límite de 20 s, aserción igual | `AlmacenColgadoTest` | HECHO |
| H7.S1.M4 | Memoria del chat con el heap del contenedor | Cifra medida y margen explicado | prueba con 174 MB | HECHO |
| H7.S1.M5 | Tope de medidas en chat, soporte y perfil | Una foto gigante se rechaza | `comun-dominio`, `comun-archivos` | HECHO |
| H7.S1.M6 | El archivo se cierra ante un rechazo; los 640 MB documentados | — | `identidad`, `kyc`, `verificar_boveda` | HECHO |
| H7.S1.M7 | Medición en contenedor con descargas y subidas, y corrección del reporte | 0 cortes | `evidencia/127-descargas.txt` | HECHO |

## H4 — Regresión y controles
**CA:** ningún control en rojo por este cambio. **DoD:** los de la tabla. **Estado:** HECHO
### H4.S1 — Controles
**CA:** en verde. **DoD:** salida pegada. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Regresión de los módulos tocados | 0 fallas | `./gradlew` por módulo | HECHO |
| H4.S1.M2 | Generados y verificadores | En verde | `regenerar.sh`, `verificar_*`, `spotlessCheck`, `testBarrido` | HECHO |

## H8 — Ajustes de la segunda revisión de la 127
**CA:** Dado el servidor de TEST con sus límites, cuando llegan a la vez ingresos, descargas y subidas, entonces identidad y conversaciones conservan margen de memoria y ningún proceso muere.
**DoD:** pruebas dirigidas, regresión de los módulos tocados y medición con las imágenes reales.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Identidad: Java al 35 % | Con 20 ingresos y 10 descargas queda margen bajo 1024 MB | medición con la imagen | HECHO |
| H8.S1.M2 | Conversaciones: 640 MiB con Java en ~173 MB | 60 tandas seguidas: se ve el techo, sin muertes | medición con la imagen | HECHO |
| H8.S1.M3 | Prueba de memoria con heap propio de 180 MB y tolerancia de una foto | No depende del heap de la máquina | `conversaciones:memoriaTest` | HECHO |
| H8.S1.M4 | Quitar la excepción de GET en `FiltroDePlazo`; el rechazo por medidas dice el motivo | prueba dirigida | `conversaciones:integrationTest` | HECHO |
| H8.S1.M5 | El lugar se libera ante `Error`; la imagen se cierra si falla la cabecera | prueba dirigida | pruebas del módulo | HECHO |
| H8.S1.M6 | El 503 no dice «subiendo»; un cliente que corta no es ERROR | prueba dirigida | `comun-web:webTest` | HECHO |
| H8.S1.M7 | Memoria total del servidor de TEST anotada; limpieza por lote anotada como pendiente | está en el reporte | `verificar_boveda.py` | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Rechazar antes de recibir corta la conexión y la persona no ve el motivo | `max-swallow-size` igual al máximo del pedido, probado por HTTP real |
| Pedir cupo dentro de otro cupo se traba | El cupo se pide en un solo lugar por subida |
