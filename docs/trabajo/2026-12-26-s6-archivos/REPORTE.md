> **AVANCE: 24 / 24 — 100 %.**

# Reporte — Fotos sin metadatos, subidas acotadas y grupo «En curso» (111, 127 y 225)

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s6-archivos-20261226`, sobre `2dd060be4`, con la tercera tanda (`74df444e3`) unida
- Peldaño: `TESTED` en 111, 127 y 225, con PostgreSQL, MinIO y HTTP reales en las pruebas. No se ejercitó en TEST ni en un
  teléfono. Falta la revisión de otra persona

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Perfil, chat y soporte se guardan sin ubicación ni datos del teléfono, con la orientación del JPEG y los mismos píxeles. La cédula queda intacta | `conversaciones:integrationTest`, `CU152FotosSinRastroAlSubirMinioRealTest` | PASS · [111](evidencia/111-con-el-cambio.txt) |
| H1.S1.M2, M3 | Soporte y chat registran el peso y la huella de lo guardado | ídem | PASS |
| H1.S1.M4 | El ZIP del catálogo se guarda solo con sus fotos admitidas, ya limpias | `CU144CargarCatalogoTest` | PASS |
| H2.S1.M1 | Todas las subidas juntas usan hasta un tercio de la memoria del proceso; lo que no entra espera 4 s y sale 503 `AP-CU00-05` | `CupoDeMemoriaTest`, y 40 fotos de 10 MB a la vez en `CU152PermisoAntesDeLeerTest` | PASS · [regresión](evidencia/regresion-java.txt) |
| H2.S1.M2 | El permiso se decide antes de recibir el archivo, también con clave de idempotencia | `SubidasSinPermisoPorHttpRepositorioTest`, `PermisoAntesDeRecibirTest` | PASS |
| H2.S1.M3 | Perfil y KYC miran el peso antes de leer; en KYC, además, el titular antes de recibir | `CU07PesoAntesDeLeerTest`, `CU02PesoAntesDeLeerTest`, `ArranqueSubidaAjenaTest` | PASS |
| H2.S1.M4, M5, M6 | Soporte, publicidad y chat: recurso ajeno o un byte de más, cero lecturas; justo en el límite, entra | `CU152PermisoAntesDeLeerTest`, `CU147PermisoAntesDeLeerTest`, `CU183ImagenDePiezaTest` | PASS |
| H3.S1.M1 | El detalle de un grupo iniciado dice «En curso». Ya estaba en la base (`e28d0a563`); acá solo se verificó | `flutter test`, 29 pruebas | PASS · [225](evidencia/225-verificacion.txt) |
| H3.S1.M2 | Los indicadores cuentan el grupo iniciado. Ya estaba en la base (`7bf800bba`) | `CU69CicloRolRealTest`, 4 pruebas | PASS |
| H5.S1.M1 | La orientación se conserva, sola, en JPEG, PNG y WebP. Con dos EXIF vale la del primero que la trae | `ImagenSinMetadatosOrientacionTest` | PASS · [lector independiente](evidencia/111-ajustes-lector-independiente.txt) |
| H5.S1.M2 | Un JPEG, PNG o WebP sin imagen adentro se rechaza como «no es una foto» | ídem | PASS |
| H5.S1.M3 | La foto de perfil ya no guarda el nombre que tenía el archivo en el teléfono | `CU152FotosSinRastroAlSubirMinioRealTest` | PASS |
| H5.S1.M4 | 40 fotos de 10 MB a la vez, con 512 MB de memoria y MinIO real: 142 MB ocupados sobre la base, contra un cupo de 170 | `CU152MemoriaMinioRealTest` | PASS · [medición](evidencia/127-memoria-medida.txt) |
| H4.S1.M1 | Regresión de los módulos tocados: 3478 pruebas, 0 fallas, 0 omitidas | `./gradlew` por módulo | PASS |
| H4.S1.M2 | Generados, bóveda, criterios, frontend, formato y barrido | ver archivo | PASS · [controles](evidencia/controles.txt) |

| H6.S1.M1 | Se limita cuánto se **recibe** a la vez: el que no entra recibe 503 sin que se lea su cuerpo | `FiltroDeRecepcionTest` | PASS |
| H6.S1.M2 | Espera (4 s) más guardado (5 s) quedan por debajo de la app (12 s) y de la puerta de entrada (15 s) | `PlazosDeSubidaTest` | PASS |
| H6.S1.M3 | El catálogo reserva por lo descomprimido, con tope de 60 MB, y las imágenes se procesan de a una | `CU144CupoDelCatalogoTest` | PASS |
| H6.S1.M4 | Guardar tiene tiempo límite | `AlmacenColgadoTest`, `AlmacenDelSocioPorMinioTest` | PASS |
| H6.S1.M5 | Con la imagen real y los límites del compose, 40 subidas a la vez: el proceso sigue vivo, 503 en segundos y los pedidos comunes responden. Publicidad 491 de 640 MB, conversaciones 475 y kyc 468 de 512 | [`medir_subidas.py`](evidencia/medir_subidas.py) | PASS · [medición](evidencia/127-imagen-real.txt) |
| H6.S1.M6 | `test` y `webTest` de todos los módulos; integración y cobertura de los tocados; `spotlessCheck`, `testBarrido`, `verificar_boveda`, `verificar_criterios`, `regenerar.sh` | ver archivo | PASS · [controles](evidencia/127-contenedor-controles.txt) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Sin el cambio fallan 6 pruebas de la 111 ([salida](evidencia/111-sin-el-cambio.txt)) y 13 de la 127
([salida](evidencia/127-sin-el-cambio.txt)). La de la 225 falla con el texto anterior.
La parte del contenedor, deshecha, falla ([salida](evidencia/127-contenedor-sin-el-cambio.txt)).
Sin los ajustes de la revisión de la 111 fallan 12 ([salida](evidencia/111-ajustes-sin-el-cambio.txt)).

- Artifact de capturas: ninguno: este trabajo no cambia ninguna pantalla

**Seguridad (regla 90.6).** Amenaza: agotar la memoria o el disco subiendo sin permiso, y publicar dónde se tomó una foto.
Controles: `CupoDeMemoria`, `PermisoAntesDeRecibir`, `TitularAntesDeRecibir` y `AlmacenS3Adaptador.guardar`. Pruebas: las de
arriba. Riesgo residual: el de abajo.

**Qué ve la persona con el 503 `AP-CU00-05`.** La app instalada no conoce ese código y muestra su texto general. Se leyó en el
código; no se probó en un teléfono.

| Dónde | Qué lee | Qué se conserva |
|---|---|---|
| Chat | «El chat no responde ahora. Probá de nuevo en un momento.», con «Reintentar» | La foto, mientras el aviso está a la vista. El texto escrito no se toca |
| Soporte | «El servicio no está disponible en este momento. No es tu conexión ni tus datos: probá de nuevo en unos minutos.» | El texto y la foto elegida |
| Fotos del alta | El mismo texto que soporte, con «Reintentar» | La foto |
| Corregir una foto de la verificación | El mismo texto que soporte | No: hay que sacar la foto otra vez |
| Foto de perfil | El mismo texto que soporte | La foto anterior sigue; la nueva hay que elegirla otra vez |

El portal de socios muestra también su texto general de servicio no disponible.

## No cubierto
- TEST y un teléfono real. Los archivos de prueba son sintéticos
- El permiso sobre el recurso (este ticket, este negocio) se mira antes de leer el archivo, pero después de recibirlo en disco. En
  KYC y en el permiso de rol, antes de recibirlo
- En el contenedor se midieron publicidad, conversaciones (chat) y kyc. Identidad (1 GB) y soporte no se midieron

## Desvíos del plan
- 225: el plan suponía una pantalla por escribir. Ya estaba en la base, así que no se tocó la app
- La prueba de memoria del chat ahora reintenta las subidas que reciben 503: con 4 s de espera ya no entran las 40 de una vez
- El ZIP limpio conserva el orden en que llegó, y la prueba que lo miraba se ajustó
- La imagen medida es la del Dockerfile sin su paso de `apt`, por no tener salida a esos repositorios
- Se agregó el control del titular de KYC antes de recibir, que no estaba en el plan
- Error propio, corregido: `113a109c0`, `b3b9f7bc6` y `ac3ac063e` llevan el cupo sin efecto, porque quedó la versión usada para
  demostrar la falla. Lo encontró la regresión y lo corrige `e4ee6f190`. No usar esos tres por separado

## Riesgos residuales
- Si el ZIP del catálogo trae dos fotos con el mismo nombre, queda la última y no se avisa. Ya era así
- La planilla XLSX se guarda tal como llega, con sus propiedades de autor. Ya era así
- El nombre original sigue guardándose en los demás archivos; solo se quitó en la foto de perfil
- Publicidad pasa de 512 a **640 MB**: confirmar que el servidor tiene ese lugar. Kyc y conversaciones quedan en 512 con
  otras opciones de Java; el margen medido es de unos 40 MB
- En WebP quedan dos casos anteriores a este cambio sin tratar: `VP8X` con bytes de más y trozos dentro de `ANMF`
- Con muchas subidas a la vez, la mayoría recibe un 503 reintentable y la persona tiene que volver a mandar
- Lo guardado antes de este cambio sigue con metadatos en el almacén; se limpia al entregarlo (285)

## Decisiones y ambigüedades
- «Las fotos» de la 111 son las de la 285: las que ve otra persona, más el ZIP del catálogo. `LO-QUE-FALTA.md` lo respalda. La cédula
  y los comprobantes no se tocan porque son evidencia. Confirmado por la coordinación
- Un tercio de la memoria, 4 s de espera, 5 s de guardado y el tope de 60 MB descomprimidos son valores técnicos elegidos acá,
  a confirmar en la revisión. Las cinco copias por archivo salen de la medición
- El backoffice sigue diciendo «Conformado» en su lista: la condición habla del detalle, y no se tocó
