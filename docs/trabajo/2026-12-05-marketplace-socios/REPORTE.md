# Reporte — Ola 1 del marketplace: orquestadora (contrato primero)

> **AVANCE: 8 / 24 — 33,3 %.** (microtareas HECHO / total del PLAN; las 14 subtareas de las Olas 2 y 3 todavía no
> están descompuestas en microtareas y `plan_status.py` las marca «sin contar»: el número no las incluye.)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Lotes: [LOTES-OLA-1.md](./LOTES-OLA-1.md) · Rama: `claude/marketplace-ola1-plan` → PR a `dev`
- Peldaño de evidencia alcanzado:
  - Esquema, semilla e invariantes de base: **VERIFIED** contra PostgreSQL 16 real (aplicar, verificaciones, humo,
    dos corridas de semilla, 23 casos de invariantes en tres niveles, EXPLAIN con el índice).
  - Contrato OpenAPI 1.3.0 y capa web de publicidad: **TESTED** (compila, clientes generados, webTest 37/0,
    test 19/0, integrationTest 81/0). Las operaciones nuevas responden **501 a propósito** hasta los lotes L1/L2:
    no hay comportamiento de negocio que verificar todavía.
  - CI del PR: ver «Evidencia · CI» (se completa al terminar la CI).

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S0.M1 | `LOTES-OLA-1.md` con L1–L4, archivos exactos, microtareas, CA, DoD y prompt completo de L1, L2 y L3; contrato de assets para L4 | verificador de disjunción del propio documento | PASS: L1 26, L2 26, L3 12, L4 4 entradas, 0 repetidas · `evidencia/h1-s0-m1-disjuncion.txt` |
| H1.S1.M1 | CU-140 en la bóveda con las 13 secciones, 5 errores correlativos, 8 flujos alternativos, 5 escenarios | `python3 -I scripts/verificar_boveda.py` | EXIT=0, 0 fallas · `evidencia/h1-gates-ci-locales.txt` |
| H1.S1.M2 | `categoria_comercial` (concepto codificado) y `publicacion_comercial.categoria_id` (FK, índice con nombre, NULL para expandir) desde el `.puml`, DDL generado | `generar_ddl.py` + `psql -f aplicar.sql` en PG16 | EXIT=0 en base vacía y en segunda aplicación · `evidencia/h1-esquema-aplicar.txt` |
| H1.S1.M3 | Semilla interna de las 14 categorías, declarada PROPUESTA (A1, D7) con procedencia | `psql -f sembrar.sql` dos veces | 1.ª `INSERT 0 14`, 2.ª `INSERT 0 0`; 0 inserts en toda la 2.ª corrida · `evidencia/h1-semilla-categorias-dos-corridas.txt` |
| H1.S2.M1 | Contrato `publicidad.yaml` 1.3.0 aditivo (12 operaciones nuevas + filtros de `listarCatalogoDeAliados`), clientes Angular/Dart y Postman regenerados | `./gradlew generateOpenApiClients --no-parallel --no-build-cache` | EXIT=0 · `evidencia/h1-clientes-generados.txt` |
| H1.S3.M1 | `socio_comercial.logo_url` y `descripcion` (públicos, NULL) | `generar_ddl.py` + `aplicar.sql` | EXIT=0 · `evidencia/h1-esquema-aplicar.txt` |
| H1.S4.M1 | CU-141 y CU-142 en la bóveda (7 y 3 errores correlativos), índice de casos en 121 y «Ver también» recíproco con CU-138/139 | `verificar_boveda.py` | EXIT=0 · `evidencia/h1-gates-ci-locales.txt` |
| H1.S4.M2 | `resena_compra` (UNIQUE por compra, FK a `compra_a_aliado`), `denuncia_resena`, `sugerencia_socio`; R-PUB-10/11 con triggers de elegibilidad en la escritura | `psql -f invariantes.sql` (transacción con ROLLBACK) | 23 PASS / 0 FAIL en tres niveles · `evidencia/h1-invariantes-resena-sugerencia.txt` |

## A medias

### H1.S0.M2 — PR a dev y CI
- Qué anda: todo el contenido del PR está escrito, verificado localmente (16 guiones de CI EXIT=0, Gradle de
  publicidad verde) y empujado.
- Qué no anda: nada conocido; falta el veredicto de la CI remota.
- Qué falta exactamente: esperar la CI del PR, corregir rojos reales si aparecen, pegar el resultado en
  `evidencia/h1-ci.txt` y el comentario final del PR.
- Dónde quedó: rama `claude/marketplace-ola1-plan`; compila.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | Lote L4 (sesión `claude/mkt-iconos-3d`, rama aún no publicada al escribir esto); contrato de assets en LOTES-OLA-1.md |
| H1.S2.M2, H1.S2.M3, H1.S3.M2, H1.S3.M3 | TODO | Lote L1 (prompt listo) |
| H1.S4.M3 – H1.S4.M6 | TODO | Lote L2 (prompt listo) |
| H1.S5.M1 – H1.S5.M5 | TODO | Lote L3 (prompt listo); contra un doble hasta que L1/L2 estén en TEST |
| H1.S5.M6 | TODO | L1–L4 mergeados por la mergeadora; despliegue en TEST y TestFlight |
| Merge de H1.S1.M3 a producción | BLOQUEADO (`DECISION_REQUIRED`) | OK de Pablo a la lista de 14 categorías (A1, D7). Es una decisión de negocio, no de ejecución |
| H2.S1 – H2.S7, H3.S1 – H3.S7 | TODO | Orquestadoras de las Olas 2 y 3 (descomponen antes de ejecutar) |

## Evidencia

Todo en `evidencia/` de esta carpeta:

| Archivo | Qué demuestra |
|---|---|
| `h1-esquema-aplicar.txt` | `aplicar.sql` EXIT=0 en base vacía PG16 y EXIT=0 en segunda aplicación sobre base sembrada; `categoria_id` nullable |
| `h1-verificaciones-humo.txt` | `verificaciones.sql` EXIT=0 y prueba de humo con 0 líneas FALLA |
| `h1-semilla-categorias-dos-corridas.txt` | Idempotencia de semillas: 2.ª corrida sin inserts; 14 categorías, 14 códigos distintos |
| `h1-invariantes.sql` / `h1-invariantes-resena-sugerencia.txt` | R-PUB-09/10/11 en tres niveles (correcto, límite, inválido) y el plan con `ix_pieza_creativa_busqueda` |
| `h1-publicidad-compila.txt` | `compileJava`/`compileTestJava` con jOOQ introspectando la base real: EXIT=0 |
| `h1-publicidad-webtest.txt` | Primera corrida en rojo (1 falla) y su causa; después 37/0 |
| `h1-publicidad-final.txt` | Corrida final tras el último cambio: spotlessCheck, test 19/0, webTest 37/0 |
| `h1-publicidad-test-integracion.txt` | integrationTest 81/0 contra PostgreSQL 16 real (Testcontainers), corrida final |
| `h1-clientes-generados.txt` | `generateOpenApiClients` EXIT=0 y los tres chequeos del paso 12 de la CI |
| `h1-gates-ci-locales.txt` | 16 guiones de la CI (DDL, bóveda, seguridad, carriles, maqueta, criterios, narrativas, catálogo, pruebas web, flujos, k8s, gateway, Postman, catálogo de operaciones): todos EXIT=0 |
| `h1-s0-m1-disjuncion.txt` | Los cuatro lotes no comparten archivos |

```text
$ psql -f sql/60_semillas/sembrar.sql   (corrida 1 y 2)
corrida 1: INSERT 0 14
corrida 2: INSERT 0 0
 categorias | codigos_distintos | activas
         14 |                14 |      14

$ psql -f invariantes.sql
 pass | fail
   23 |    0
   ->  Bitmap Index Scan on ix_pieza_creativa_busqueda

$ ./gradlew :servicios:publicidad:spotlessCheck :servicios:publicidad:compileJava :servicios:publicidad:test :servicios:publicidad:webTest
BUILD SUCCESSFUL · EXIT=0 · test 19/0 · webTest 37/0
$ ./gradlew :servicios:publicidad:integrationTest
BUILD SUCCESSFUL · EXIT=0 · integrationTest 81/0
```

Verificación de deriva (regla 97.2): `generar_ddl.py` regenera `sql/` sin diferencias con lo comprometido (la CI lo
repite con `git diff --exit-code -- sql/`); jOOQ introspeccionó la base aplicada y generó `CategoriaComercial`,
`ResenaCompra`, `DenunciaResena`, `SugerenciaSocio` y las columnas nuevas de `SocioComercial` y
`PublicacionComercial`; `verificar_boveda.py` confirma que las 374 tablas están en su esquema.

### Evidencia · CI
Se completa en `evidencia/h1-ci.txt` cuando termina la CI del PR.

## No cubierto

- **Ningún comportamiento de negocio nuevo está implementado**: las 12 operaciones nuevas y los filtros nuevos del
  catálogo responden 501 hasta L1/L2. Lo verificado es el contrato, el esquema y que lo existente no se rompió.
- Las invariantes R-PUB-10/11 se probaron por SQL directo, no a través de un endpoint (eso es de L2).
- El rendimiento del índice trigram con volumen real no se midió (solo que el planificador lo usa).
- La segunda aplicación de `aplicar.sql` se probó sobre una base creada con este mismo esquema, no sobre una copia
  de TEST con publicaciones previas a la Ola 1.
- Los clientes generados no se compilaron en una app (eso lo hace la CI de frontend y L3).

## Desvíos del plan

- **`generar_boveda.py` tiene su propia copia de `POR_MODULO`** (la skill dice que viven solo en `modelo.py`): se
  agregó la entrada en los dos archivos.
- **Deriva previa de la bóveda generada**: correr `generar_boveda.py` sobre la base sin tocar ya reescribe 90 notas
  de `docs/Modelos/` y crea 32 nuevas de otros módulos (no lo gatea la CI). Se comprometieron **solo** las notas del
  módulo 14 que cambia este trabajo; el resto queda como está (fuera de alcance, regla 00.3). Igual con
  `docs/Index.md` y con dos barriles Dart ya desfasados (`nucleo-financiero`, `organizador`).
- **Se agregó `GET /publicidad/categorias`** (`listarCategoriasDeLaTienda`): el pedido no la nombraba, pero el
  carrusel no puede salir del contrato sin ella (si no, la app tendría las categorías escritas a mano).
- **Código Java mínimo en este PR** (el pedido era contrato, no lógica): la firma nueva de `listarCatalogoDeAliados`
  rompía la compilación, y la sábana de seguridad necesita un `@Permiso` en cada operación nueva con
  `Idempotency-Key`. Se resolvió con dos clases de rutas por lote (`RutasDeLaTienda` para L1,
  `RutasDeResenasYSugerencias` para L2, mismo patrón que `RutasDeComprasAAliados`) que responden 501, y un valor
  compartido `CalificacionAgregada` para que L1 y L2 calculen el mismo promedio sin compartir archivos.
- La primera corrida de `webTest` falló (NPE en `SeguridadWebTest.sinClaveNoHayEfecto`): clasificado `PRODUCT_BUG`
  de este cambio (rutas nuevas sin `@Permiso`), corregido sin tocar la sábana. La primera corrida de invariantes dio
  2 FAIL: `TEST_BUG` (los casos de estrellas usaban una compra no elegible y el trigger rechazaba antes que el CHECK),
  corregido sin debilitar la aserción. Una corrida de Gradle falló por formato (spotless) de archivos nuevos y por
  una cifra citada en `docs/Seguridad.md`; ambos corregidos.
- **CI de `63ef78c6b` en rojo** (`Formato, reglas propias y compilacion` → `testBarrido`): `PublicidadController.java`
  llegó a 332 líneas (tope 300) por mi override de `listarCatalogoDeAliados`. `PRODUCT_BUG` mío; corregido moviendo el
  override a `RutasDeLaTienda` (L1; el controlador vuelve a 291). Salida antes/después en `evidencia/h1-ci-fix-barrido.txt`.

## Riesgos residuales

- **Las categorías no están confirmadas** (A1): si Pablo cambia la lista, se corrige la semilla (`actualizar` la
  aplica sin cambiar ids) y los íconos de L4; los códigos ya publicados en la API deberían mantenerse estables.
- **Clientes viejos de la app** reciben campos nuevos opcionales en `PublicacionDelCatalogo` y `AliadoDelCatalogo`;
  si el deserializador Dart rechazara claves desconocidas, una app vieja fallaría. No se verificó con el build de
  TestFlight anterior.
- **`orden` es texto validado en el servidor** (no `enum` en el contrato) para devolver `AP-CU140-01`; el cliente
  generado no autocompleta los valores.
- **Autor público de las reseñas** («nombre de pila + inicial»): el nombre vive en `identidad`; publicidad no lo
  tiene. L2 debe registrar la brecha y trabajar contra un doble; hace falta un contrato (evento o API) en una
  orquestación posterior (regla 98.1.1).
- **Funciones con nombre en `publicidad`** (`normalizar_busqueda`, triggers): dependen de las extensiones
  `unaccent` y `pg_trgm` en `public`; el PostgreSQL de TEST/producción tiene que permitir crearlas (son extensiones
  «trusted» de contrib).
- La rama 501 de `listarCatalogoDeAliados` y las 12 operaciones 501 llegan a `dev` si este PR se mergea antes que
  L1/L2: la app actual no las llama, pero cualquier cliente nuevo verá «todavía no disponible».

## Decisiones y ambigüedades

| # | Decisión / ambigüedad | Supuesto tomado | Confirmar con |
|---|---|---|---|
| A1 | Lista de 14 categorías | Sembradas como PROPUESTO; sin merge a producción hasta el OK | Pablo |
| A5 | «GET /publicidad/socios/{id} público mínimo»: ¿sin sesión? | Exige sesión de participante como toda ruta de publicidad; «público» = perfil público, respuesta mínima | Pablo |
| A6 | Qué estados cuentan como «entrega confirmada» para reseñar/sugerir | `ENTREGA_CONFIRMADA` y `PAGADA`; no `PAGO_FALLIDO` | Pablo |
| A7 | Filtro automático: ¿enmascarar o rechazar? | Enmascarar (`***`) y publicar; rechazar solo si no queda texto (AP-CU141-03) | Pablo / legal |
| A8 | Respuesta del socio: ¿editable? | Una sola respuesta, no editable (AP-CU141-04) | Pablo |
| A9 | Sugerencias: ¿qué compra la habilita? | El servidor elige la entrega más reciente con ese socio; el cliente no manda `compraId` | Pablo |
| D-o1 | Ícono 3D: tamaños | 1x/2x/3x de 96/192/288 px ≤ 60 KB y maestro ≥ 1080 px (el PLAN pedía «≥ 1080 px, ≤ 60 KB» sin distinguir) | Pablo |
| D-o2 | Promedio | Un decimal, `HALF_UP` sobre la suma exacta, vacío sin reseñas (`CalificacionAgregada`) | — |
