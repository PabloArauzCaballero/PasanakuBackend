> **AVANCE: 8 / 8 — 100 %.**

# Reporte — Adjuntos del chat contra MinIO real (H3.S1.M3, CU-152)

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola3-L1-adjuntos-minio` (desde `origin/dev`)
- Peldaño de evidencia alcanzado: **backend `TESTED`** (casos de uso reales contra MinIO y PostgreSQL reales, Testcontainers). `VERIFIED` no: no se arrancó el servicio por HTTP con gateway ni Kafka (ver «No cubierto»).

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `MinioDePrueba`: MinIO real por Testcontainers, un contenedor por JVM, espera por el log de la instancia definitiva | `./gradlew :servicios:conversaciones:integrationTest --tests '*CU152AdjuntosMinioReal*'` | PASS, 5 corridas seguidas verdes (6/6 cada una) tras la corrección de R1 · [cinco-corridas-minio.txt](evidencia/cinco-corridas-minio.txt) · [conteos-cu152.txt](evidencia/conteos-cu152.txt) |
| H1.S1.M2 | Imagen 10 MB−1, 10 MB y 10 MB+1: los dos primeros quedan en MinIO con tamaño, tipo y SHA-256 iguales al origen (y al registrado en la fila); +1 → 422 `AP-CU152-03` y 0 objetos nuevos | ídem | PASS (`CU152AdjuntosMinioRealTest` 6/6) |
| H1.S1.M3 | Audio 5 MB−1, 5 MB y 5 MB+1, mismo criterio | ídem | PASS |
| H1.S1.M4 | URL temporal: 200 con los bytes (SHA-256 igual), firma alterada → 403, y con vigencia de 3 s la misma URL pasa a 403 al vencer (espera por condición, sin `sleep`) | ídem | PASS |
| H1.S1.M5 | Inválidos: `.exe` como `.jpg` → 422 y MinIO sin objeto; baja lógica real no falla ni borra bytes | ídem | PASS |
| H1.S1.M6 | Defecto de producto corregido: con MinIO inalcanzable `CU152Adjuntos.guardar` respondía 422 «archivo no válido» (el adaptador envuelve la caída en `ErrorDeDominio` con causa); ahora 503 `AP-CU152-07` y sin fila. Las reglas de tipo/tamaño (sin causa) siguen en 422 | `integrationTest --tests '*CU152*'` | PASS: 6 clases, 25 pruebas, 0 fallos · [conteos-cu152.txt](evidencia/conteos-cu152.txt) |
| H1.S2.M1 | Gates | `integrationTest` del servicio completo: 132 pruebas, 0 fallos, 0 omitidas ([conteos.txt](evidencia/conteos.txt)) · `:servicios:conversaciones:check` BUILD SUCCESSFUL ([check.txt](evidencia/check.txt)) · `verificar_seguridad.py` «TODO OK · 16 aviso(s)» EXIT=0 ([seguridad.txt](evidencia/seguridad.txt)) · generadores: [generadores.txt](evidencia/generadores.txt) | PASS |
| H1.S2.M2 | `OLA-3/L1/PLAN.md` actualizado (L1-A5b y fila M3) y PR a `dev` abierto | `gh api …/pulls` | PASS (ver PR) |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Confirmar imagen en CI | TODO | Quien mantenga el CI: la imagen es un empaquetado de terceros (`bitnamilegacy`, sin actualizaciones), ahora fijada por digest `sha256:451fe685…a349c` (`docker inspect` tras `docker pull`); si `quay.io/minio/minio` está disponible allí, conviene cambiarla |

## Evidencia

Índice en `evidencia/`: `conteos-cu152.txt` (XML del runner de las 6 clases CU152: 25/0/0/0), `conteos.txt` (servicio completo: 132/0/0/0), `check.txt`, `seguridad.txt`, `generadores.txt`, `arranque-minio.txt` (log y tiempos de arranque), `cinco-corridas-minio.txt`. Tras R1: `integrationTest` completo 132/0/0/0, `check` exit 0, `verificar_seguridad.py` «TODO OK · 16 aviso(s)».

Hallazgos de la corrida (clasificados con reproducción, regla 80.4):
- `PRODUCT_BUG` (corregido, M6): caída de MinIO → 422 en vez de 503. Reproducido con el adaptador real apuntando a un puerto sin servidor (`java.net.ConnectException` envuelto en `ErrorDeDominio`).
- `TEST_BUG` (corregido): `Broken pipe` intermitente en la subida de 5 MB. Causa demostrada en el log del contenedor: la imagen arranca MinIO, crea el bucket, lo **detiene** y lo reinicia; `/minio/health/ready` ya responde en la primera instancia. Se espera además el log `Docs: https://docs.min.io`, que solo imprime la instancia definitiva. Sin timeouts subidos ni reintentos de excepciones (R1 corrigió dos restos: un `withStartupTimeout(3 min)` y un bucle que tragaba `RuntimeException`; ambos eliminados). Medición del arranque: ~5,7–6,0 s en 3 corridas (`evidencia/arranque-minio.txt`), muy dentro de los 60 s por defecto de Testcontainers; el log del contenedor muestra «Bucket created successfully» ANTES de «Starting MinIO» y de «Docs:», así que el bucket existe cuando la espera termina.
- Preexistente, no tocado: `generar_boveda.py` reescribe `docs/Modelos/**` sobre `dev` (deriva ajena); efectos revertidos.

Declaración de doble: este trabajo **no** usa doble para el almacén en la prueba nueva; `AlmacenDeEnsayo` sigue en el resto de CU-152 y no se modificó.

## No cubierto

- Servicio arrancado por HTTP (multipart real 10/11 MB contra Tomcat) con MinIO real: el multipart sigue cubierto por `CU152AdjuntoGrandePorHttpTest` con el doble.
- Etiquetas de baja (`baja=si`): la prueba ejercita `marcarDeBaja` contra MinIO real pero no lee las etiquetas (agregar `io.minio` al classpath de test exige reescribir el lock de dependencias del troncal; se dejó fuera).
- Bucket con versionado (el adaptador lo documenta; el bucket de prueba no lo tiene).
- Imagen oficial `minio/minio`.
- CI: no se corrió tras R1; la prueba necesita Docker y el pull de `mirror.gcr.io/bitnamilegacy/minio`.

## Desvíos del plan

- H1.S1.M6 agregada durante la ejecución (regla 20 §6.6) por el defecto 503/422.
- Se levantó un PostgreSQL desechable en el puerto 5433 solo para `generateJooq` (lo exige el build); no es parte del cambio.

- CI del PR (job «La boveda y el esquema no divergen»): `verificar_criterios.py` rechazó los 6 `@DisplayName` nuevos (cada prueba de un CU debe corresponder a un criterio de la bóveda o empezar por `rechaza`/`compensa`/…). Nombres reescritos con esos prefijos; `verificar_criterios.py` → «Sin divergencias» y la clase sigue 6/6 verde. No lo detecté antes porque no corrí ese verificador local.

## Riesgos residuales

- La prueba depende de la imagen `bitnamilegacy` (Bitnami retiró sus imágenes del catálogo principal; el repositorio `bitnamilegacy` no recibe actualizaciones). Fijar tag evita sorpresas, pero conviene migrar a la oficial.
- Descarga de ~400 MB la primera vez.

## Decisiones y ambigüedades

- Imagen: `mirror.gcr.io/bitnamilegacy/minio:2025.5.24-debian-12-r5` (tag verificado con `docker pull`; las rutas oficiales dieron `not found`/401/denied). Supuesto: mismo protocolo S3 que MinIO oficial. A confirmar con quien mantenga el CI.
- Criterio 503 vs 422 en `guardar`: se distingue por la presencia de causa en el `ErrorDeDominio` del adaptador. Supuesto: las reglas de dominio del ámbito nunca llevan causa. Confirmar con el dueño de `comun-archivos`; una solución más robusta sería una excepción propia del puerto, fuera del alcance de este cambio.

## Corrección de R1 (head 9bed3a3c5)

- Bloqueante 1: quitado `withStartupTimeout(3 min)`; arranque medido ~6 s.
- Bloqueante 2: eliminado el bucle de `adaptador()`; sin reintentos, el bucket lo garantiza la condición de espera (log `Docs:` + `/minio/health/ready`).
- 3: `bajaLogicaEtiquetaElObjeto` → `bajaLogicaNoFallaYConservaLosBytes` (las etiquetas siguen sin leerse; en «No cubierto»).
- 4: vencimiento por espera acotada: cada 500 ms, máximo 20 intentos (10 s), en vez de bucle apretado de 30 s.
- 5: imagen fijada por digest.
- Residuo declarado: el sondeo del vencimiento es una espera por condición con intervalo, no un reintento sobre errores.
