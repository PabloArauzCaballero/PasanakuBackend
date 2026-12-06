# Plan — Adjuntos del chat contra MinIO real (H3.S1.M3, CU-152)

- Fecha: 2026-12-06 · Repos afectados: PasanakuBackend (`servicios/conversaciones`, solo pruebas) · Predecesor: `docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L1/` (PR #638, L1-A5)
- Resultado observable: la subida de adjuntos del chat ejercita `AlmacenS3Adaptador` contra un MinIO real (Testcontainers): el objeto existe en el bucket con su tamaño y SHA-256, la URL temporal sirve el archivo y deja de servirlo al vencer.
- Kill-test: subir 10 MB + 1 por el servicio contra MinIO real y encontrar un objeto en el bucket (o subir en el tope y no encontrar el tamaño exacto).

## Alcance
- IN: prueba de integración nueva en `servicios/conversaciones/src/test/.../chat/` y su ayudante de contenedor; PLAN/REPORTE/evidencia de este trabajo; fila M3 y L1-A5 en `OLA-3/L1/PLAN.md`.
- OUT: código de producción, `plataforma/comun-pruebas`, planes orquestadores de las olas, el doble `AlmacenDeEnsayo` (sigue para el resto de CU-152).
- Hechos (descubrimiento): no hay patrón previo de MinIO con Testcontainers en el repo; el patrón copiado es `BaseDePrueba` (contenedor compartido por JVM, imagen fijada, timeout de arranque explícito) y `CU07FotoDePerfilTest`/`BaseDelChat` (armado a mano de las piezas).
- Imagen: `minio/minio` en Docker Hub, `quay.io` y `ghcr.io` están bloqueadas (denied/401). Se usa `mirror.gcr.io/bitnamilegacy/minio:2025.5.24-debian-12-r5` (MinIO 2025.5.24 empaquetado por Bitnami; el tag se verificó con `docker pull` antes de fijarlo).
- Ambigüedad: la imagen es un empaquetado de terceros del servidor MinIO, no la oficial. Supuesto: el protocolo S3 es el mismo. Confirmar con: quien mantenga el CI (¿quay.io disponible allí?).

## H1 — Adjuntos contra MinIO real
**CA:** Dado el servicio de conversaciones con el adaptador S3 apuntando a un MinIO real, cuando se sube un adjunto por debajo, en el tope y por encima del límite, entonces entran los dos primeros (objeto con tamaño y SHA-256 exactos) y el tercero da 422 AP-CU152-03 sin objeto; y la URL temporal sirve el archivo y vence.
**DoD:** `./gradlew :servicios:conversaciones:integrationTest --tests '*CU152AdjuntosMinioReal*'` en verde con conteos; `:servicios:conversaciones:check`; `verificar_seguridad.py`; generadores sin diff.
**Estado:** HECHO

### H1.S1 — Prueba de integración
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ayudante `MinioDePrueba` (contenedor compartido, bucket) | el contenedor arranca y acepta `putObject` | `integrationTest --tests '*CU152AdjuntosMinioReal*'` | HECHO |
| H1.S1.M2 | Imagen: 10 MB−1, 10 MB, 10 MB+1 | objeto con tamaño y SHA-256 iguales a los del origen; +1 → 422 y 0 objetos nuevos | ídem | HECHO |
| H1.S1.M3 | Audio: 5 MB−1, 5 MB, 5 MB+1 | ídem con 5 MB | ídem | HECHO |
| H1.S1.M4 | URL temporal: sirve el archivo, firma alterada → 403, vence | GET 200 con los bytes; tras vencer ≠ 200 | ídem | HECHO |
| H1.S1.M6 | PRODUCT_BUG hallado por M5 (agregada, regla 20 §6.6): `CU152Adjuntos.guardar` convertía la caída real de MinIO (`ErrorDeDominio` con causa) en 422 | MinIO inalcanzable → 503 AP-CU152-07; regla de tipo/tamaño sin causa sigue 422 | `integrationTest --tests '*CU152*'` | HECHO |
| H1.S1.M5 | Inválidos: `.exe` como `.jpg`, MinIO inalcanzable, baja lógica | 422 sin objeto; 503 AP-CU152-07 sin fila; etiqueta `baja=si` | ídem | HECHO |

### H1.S2 — Gates y entrega
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Gates | `check`, `verificar_seguridad.py`, generadores sin diff | comandos del DoD | HECHO |
| H1.S2.M2 | PLAN de OLA-3/L1, REPORTE, PR a `dev` | reporte con avance en la primera línea; PR abierto | `gh api` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Imagen de MinIO no oficial | Diferencias menores de versión | Fijar tag verificado y declararlo |
| `integrationTest` tiene 120 s por método | Subidas de 10 MB lentas | Medir; no subir el timeout sin causa demostrada |
