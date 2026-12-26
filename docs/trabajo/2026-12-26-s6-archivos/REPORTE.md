> **AVANCE: 14 / 14 — 100 %.**

# Reporte — Fotos sin metadatos, subidas acotadas y grupo «En curso» (111, 127 y 225)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s6-archivos-20261226`, sobre `2dd060be4`
- Peldaño: `TESTED` en 111, 127 y 225, con PostgreSQL, MinIO y HTTP reales en las pruebas. No se ejercitó en TEST ni en un
  teléfono. Falta la revisión de otra persona

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Perfil, chat y soporte se guardan sin ubicación ni datos del teléfono, con la orientación del JPEG y los mismos píxeles. La cédula queda intacta | `conversaciones:integrationTest`, `CU152FotosSinRastroAlSubirMinioRealTest` | PASS · [111](evidencia/111-con-el-cambio.txt) |
| H1.S1.M2, M3 | Soporte y chat registran el peso y la huella de lo guardado | ídem | PASS |
| H1.S1.M4 | El ZIP del catálogo se guarda solo con sus fotos admitidas, ya limpias | `CU144CargarCatalogoTest` | PASS |
| H2.S1.M1 | Todas las subidas juntas usan hasta un tercio de la memoria del proceso; lo que no entra espera 15 s y sale 503 `AP-CU00-05` | `CupoDeMemoriaTest`, y 40 fotos de 10 MB a la vez en `CU152PermisoAntesDeLeerTest` | PASS · [regresión](evidencia/regresion-java.txt) |
| H2.S1.M2 | El permiso se decide antes de recibir el archivo, también con clave de idempotencia | `SubidasSinPermisoPorHttpRepositorioTest`, `PermisoAntesDeRecibirTest` | PASS |
| H2.S1.M3 | Perfil y KYC miran el peso antes de leer; en KYC, además, el titular antes de recibir | `CU07PesoAntesDeLeerTest`, `CU02PesoAntesDeLeerTest`, `ArranqueSubidaAjenaTest` | PASS |
| H2.S1.M4, M5, M6 | Soporte, publicidad y chat: recurso ajeno o un byte de más, cero lecturas; justo en el límite, entra | `CU152PermisoAntesDeLeerTest`, `CU147PermisoAntesDeLeerTest`, `CU183ImagenDePiezaTest` | PASS |
| H3.S1.M1 | El detalle de un grupo iniciado dice «En curso». Ya estaba en la base (`e28d0a563`); acá solo se verificó | `flutter test`, 29 pruebas | PASS · [225](evidencia/225-verificacion.txt) |
| H3.S1.M2 | Los indicadores cuentan el grupo iniciado. Ya estaba en la base (`7bf800bba`) | `CU69CicloRolRealTest`, 4 pruebas | PASS |
| H4.S1.M1 | Regresión de los módulos tocados: 3462 pruebas, 0 fallas, 0 omitidas | `./gradlew` por módulo | PASS |
| H4.S1.M2 | Generados, bóveda, criterios, frontend, formato y barrido | ver archivo | PASS · [controles](evidencia/controles.txt) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Sin el cambio fallan 6 pruebas de la 111 ([salida](evidencia/111-sin-el-cambio.txt)) y 13 de la 127
([salida](evidencia/127-sin-el-cambio.txt)). La de la 225 falla con el texto anterior.

- Artifact de capturas: ninguno: este trabajo no cambia ninguna pantalla

**Seguridad (regla 90.6).** Amenaza: agotar la memoria o el disco subiendo sin permiso, y publicar dónde se tomó una foto.
Controles: `CupoDeMemoria`, `PermisoAntesDeRecibir`, `TitularAntesDeRecibir` y `AlmacenS3Adaptador.guardar`. Pruebas: las de
arriba. Riesgo residual: el de abajo.

## No cubierto
- TEST y un teléfono real. Los archivos de prueba son sintéticos
- El permiso sobre el recurso (este ticket, este negocio) se mira antes de leer el archivo, pero después de recibirlo en disco. En
  KYC y en el permiso de rol, antes de recibirlo
- La memoria se midió contando los bytes de los archivos en curso, no el uso total del proceso

## Desvíos del plan
- 225: el plan suponía una pantalla por escribir. Ya estaba en la base, así que no se tocó la app
- Se agregó el control del titular de KYC antes de recibir, que no estaba en el plan
- Error propio, corregido: `113a109c0`, `b3b9f7bc6` y `ac3ac063e` llevan el cupo sin efecto, porque quedó la versión usada para
  demostrar la falla. Lo encontró la regresión y lo corrige `e4ee6f190`. No usar esos tres por separado

## Riesgos residuales
- Un PNG o WebP cuya orientación venga solo en los metadatos la pierde; en JPEG se conserva
- El ZIP del catálogo puede ocupar más al descomprimirse que lo que reserva el cupo. Su tope es el de antes
- Con muchas subidas a la vez, alguna espera hasta 15 s o recibe un 503 reintentable
- Lo guardado antes de este cambio sigue con metadatos en el almacén; se limpia al entregarlo (285)

## Decisiones y ambigüedades
- «Las fotos» de la 111 son las de la 285: las que ve otra persona, más el ZIP del catálogo. `LO-QUE-FALTA.md` lo respalda. La cédula
  y los comprobantes no se tocan porque son evidencia. A confirmar con la coordinación
- Un tercio de la memoria, cuatro copias por archivo y 15 s de espera son valores técnicos elegidos acá. A confirmar en la revisión
- El backoffice sigue diciendo «Conformado» en su lista: la condición habla del detalle, y no se tocó
