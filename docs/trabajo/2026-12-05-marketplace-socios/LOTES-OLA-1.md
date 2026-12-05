# Lotes de la Ola 1 — la tienda del celular

- Fecha: 2026-12-05 · Orquestadora: sesión del PR «MKT Ola 1: contratos, modelo y CU (orquestadora)»
- Rama base de TODOS los lotes: `origin/claude/marketplace-ola1-plan` (trae el contrato 1.4.0, el modelo, el DDL
  generado y los CU-140/141/142; la semilla mínima de categorías salió a `claude/mkt-semilla-categorias`, PR DRAFT
  hasta el OK de Pablo, D7 — R0 #613 hallazgo 1). Si ese PR ya está mergeado en `dev`, la base es `origin/dev`.
- Fuente de verdad: [PLAN.md](./PLAN.md) · [DECISIONES.md](./DECISIONES.md) · [INVENTARIO.md](./INVENTARIO.md) ·
  [[CU-140 Explorar la tienda por categorías, búsqueda y filtros]] · [[CU-141 Calificar y reseñar una compra]] ·
  [[CU-142 Sugerir al socio]] · `servicios/publicidad/src/main/resources/openapi/publicidad.yaml` 1.4.0.

## Regla de reparto

1. **Lotes disjuntos en archivos** (regla 70.4.9, `CLAUDE.md`): cada lote toca **solo** su lista. Un archivo que no
   está en tu lista es de otro lote o de la orquestadora, aunque «sea una línea».
2. **Congelado para los cuatro lotes** (solo la orquestadora lo cambia, con PR propio): `publicidad.yaml` y todo
   `clientes/`, `docs/entidades/**`, `docs/Restricciones.md`, `docs/CasosDeUso/**`, `scripts/**`, `sql/**` salvo lo
   que diga cada lista, `infra/seeders/minimos/**`, `servicios/publicidad/src/main/java/bo/aportaya/publicidad/dominio/CalificacionAgregada.java`,
   `RutasDeComprasAAliados.java`, `postman/**`, `servicios/auditoria/**`, `apps/backoffice/**`, `build.gradle.kts`
   del servicio (piso de cobertura: trinquete, no se baja).
3. **Si el contrato o el esquema no alcanzan**, no se edita fuera de la lista: se registra la brecha en el
   `REPORTE.md` del lote con el cambio exacto que haría falta y se sigue contra un doble declarado en tres niveles
   (regla 65). La orquestadora lo agrega en un PR de contrato.
4. **Plan y reporte por lote**, nunca en el `PLAN.md` compartido (lo actualiza la orquestadora o la mergeadora):
   `docs/trabajo/2026-12-05-marketplace-socios/L<n>/PLAN.md`, `REPORTE.md` y `evidencia/`.
5. Una rama y un PR a `dev` por lote, **sin merge** (lo hace la mergeadora tras la revisora ultra estricta).

## Resumen

| Lote | Qué cierra | Microtareas del PLAN | Rama sugerida | Depende de |
|---|---|---|---|---|
| L1 | Backend: búsqueda normalizada, filtros, orden por lista blanca, categorías, perfil público y catálogo del socio | H1.S2.M2, H1.S2.M3, H1.S3.M2, H1.S3.M3 | `claude/mkt-ola1-L1-tienda` | Nada (el agregado de estrellas usa `CalificacionAgregada`, ya en la base) |
| L2 | Backend: reseñas, respuesta, denuncia, sugerencias, elegibilidad, agregados de reseñas, «Mis compras» | H1.S4.M3, H1.S4.M4, H1.S4.M5, H1.S4.M6 | `claude/mkt-ola1-L2-resenas` | Nada (la elegibilidad ya la exige la base: R-PUB-10/11) |
| L3 | App Flutter: carrusel, buscador y filtros, tarjeta, página del socio, Mis compras, calificar y sugerir | H1.S5.M1 – H1.S5.M5 | `claude/mkt-ola1-L3-app` | L1 y L2 **contra un doble** (simulado/Scalar con ejemplos 1.4.0) hasta que estén en TEST |
| L4 | Íconos 3D de las 14 categorías (ya en curso en otra sesión, rama `claude/mkt-iconos-3d`) | H1.S1.M4 | `claude/mkt-iconos-3d` | Nada; L3 los muestra con respaldo si faltan |

## Archivos por lote (lista exacta; el verificador de disjunción las lee de acá)

```archivos L1
servicios/publicidad/src/main/java/bo/aportaya/publicidad/web/PublicidadController.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/web/RutasDeLaTienda.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/web/CatalogoDeAliadosWeb.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/aplicacion/CU138ConsultarCatalogoDeAliados.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/aplicacion/CU140ExplorarLaTienda.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/dominio/OrdenDelCatalogo.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/dominio/CursorDelCatalogo.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/CatalogoDeAliadosRepositorio.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/CategoriasDeLaTiendaRepositorio.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/PerfilDeSocioRepositorio.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/web/CatalogoDeAliadosWebTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/web/TiendaWebTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/CU138CatalogoDeAliadosTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/CU140TiendaTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/CU140RechazosTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/FixturaDeLaTienda.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/dominio/OrdenDelCatalogoTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/dominio/CursorDelCatalogoTest.java
infra/seeders/dev/21-catalogo-aliados-demo.json
sql/61_dev/21-catalogo-aliados-demo.sql
despliegue/ensayos/catalogo_aliados_test.sh
packages/simulado/ejemplos/publicidad/listarCatalogoDeAliados.json
packages/simulado/ejemplos/publicidad/listarCategoriasDeLaTienda.json
packages/simulado/ejemplos/publicidad/verPerfilDeSocio.json
packages/simulado/ejemplos/publicidad/listarCatalogoDelSocio.json
docs/trabajo/2026-12-05-marketplace-socios/L1/
```

```archivos L2
servicios/publicidad/src/main/java/bo/aportaya/publicidad/web/RutasDeResenasYSugerencias.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/aplicacion/CU141CalificarCompra.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/aplicacion/CU142SugerirAlSocio.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/aplicacion/ConsultarMisCompras.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/dominio/FiltroDeTexto.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/ResenaDeCompraRepositorio.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/SugerenciaAlSocioRepositorio.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/MisComprasRepositorio.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/web/ResenasYSugerenciasWebTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/web/MisComprasWebTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/CU141Test.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/CU141RechazosTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/CU142Test.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/CU142RechazosTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/FixturaDeResenas.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/dominio/FiltroDeTextoTest.java
packages/simulado/ejemplos/publicidad/listarMisCompras.json
packages/simulado/ejemplos/publicidad/calificarCompra.json
packages/simulado/ejemplos/publicidad/listarResenasDePublicacion.json
packages/simulado/ejemplos/publicidad/listarResenasDeSocio.json
packages/simulado/ejemplos/publicidad/responderResena.json
packages/simulado/ejemplos/publicidad/denunciarResena.json
packages/simulado/ejemplos/publicidad/sugerirAlSocio.json
packages/simulado/ejemplos/publicidad/listarSugerenciasDelSocio.json
packages/simulado/ejemplos/publicidad/listarMisSugerencias.json
packages/simulado/ejemplos/publicidad/marcarSugerenciasLeidas.json
docs/trabajo/2026-12-05-marketplace-socios/L2/
```

```archivos L3
apps/movil/lib/pantallas/alianzas/
apps/movil/test/alianzas/
apps/movil/test/goldens/alianzas/
packages/diseno_flutter/lib/moleculas/carrusel_de_categorias.dart
packages/diseno_flutter/lib/moleculas/estrellas.dart
packages/diseno_flutter/test/widget/carrusel_de_categorias_test.dart
packages/diseno_flutter/test/widget/estrellas_test.dart
packages/diseno_flutter/test/goldens/carrusel_de_categorias_golden_test.dart
packages/diseno_flutter/test/goldens/estrellas_golden_test.dart
packages/diseno_flutter/test/goldens/goldens/carrusel_de_categorias/
packages/diseno_flutter/test/goldens/goldens/estrellas/
docs/trabajo/2026-12-05-marketplace-socios/L3/
```

```archivos L4
packages/diseno_flutter/assets/categorias/
packages/diseno_flutter/pubspec.yaml
herramientas/iconos-3d/
docs/trabajo/2026-12-05-marketplace-socios/L4/
```

Notas de la lista: una ruta que termina en `/` es la carpeta entera (y nada fuera de ella). Las rutas de goldens de
L3 son las que fija la convención del paquete; si la convención real difiere, L3 usa la suya **dentro** de
`apps/movil/test/` y de `packages/diseno_flutter/test/` sin tocar goldens ajenos, y lo declara. `pubspec.yaml` de
`packages/diseno_flutter` es de **L4** (declara los assets); L3 no lo toca: carga los íconos con
`AssetImage('assets/categorias/<iconoClave>.webp', package: 'aportaya_diseno')` y un respaldo si el archivo no está.

## Contrato de assets de los íconos 3D (para L4 y L3)

| Qué | Valor |
|---|---|
| Carpeta | `packages/diseno_flutter/assets/categorias/` |
| Nombre | `<icono_clave>.webp`, con `icono_clave` = la columna de `categoria_comercial` (= `codigo` en minúsculas) |
| Variantes (resolución de Flutter) | `assets/categorias/<clave>.webp` (1x, 96×96 px) · `assets/categorias/2.0x/<clave>.webp` (192×192) · `assets/categorias/3.0x/<clave>.webp` (288×288) |
| Peso | cada WebP ≤ 60 KB (H1.S1.M4) |
| Maestro | render ≥ 1080×1080 por script Blender en `herramientas/iconos-3d/` (D6), con fondo transparente |
| Declaración | `flutter: assets: - assets/categorias/` (y las subcarpetas de resolución) en `packages/diseno_flutter/pubspec.yaml` |
| Procedencia | `herramientas/iconos-3d/PROCEDENCIA.md`: generados por Claude con script propio, paleta de AportaYa, licencia propia (D6) |
| Carga en la app | `AssetImage('assets/categorias/<clave>.webp', package: 'aportaya_diseno')` |

Las 14 claves (semilla `infra/seeders/minimos/27-categorias-comerciales.json`, que vive en la rama
`claude/mkt-semilla-categorias` con su PR en DRAFT, **PROPUESTA** hasta el OK de Pablo, A1/D7):

| orden | codigo | icono_clave | nombre |
|---|---|---|---|
| 10 | `ALMACEN` | `almacen` | Almacén y abarrotes |
| 20 | `TECNOLOGIA` | `tecnologia` | Tecnología |
| 30 | `HOGAR` | `hogar` | Hogar |
| 40 | `SALUD_FARMACIA` | `salud_farmacia` | Salud y farmacia |
| 50 | `BELLEZA_CUIDADO` | `belleza_cuidado` | Belleza y cuidado personal |
| 60 | `MODA_CALZADO` | `moda_calzado` | Moda y calzado |
| 70 | `EDUCACION_LIBRERIA` | `educacion_libreria` | Educación y librería |
| 80 | `BEBES_NINOS` | `bebes_ninos` | Bebés y niños |
| 90 | `MASCOTAS` | `mascotas` | Mascotas |
| 100 | `DEPORTES` | `deportes` | Deportes |
| 110 | `FERRETERIA_CONSTRUCCION` | `ferreteria_construccion` | Ferretería y construcción |
| 120 | `RESTAURANTES_COMIDA` | `restaurantes_comida` | Restaurantes y comida |
| 130 | `MOVILIDAD_REPUESTOS` | `movilidad_repuestos` | Movilidad y repuestos |
| 140 | `SERVICIOS` | `servicios` | Servicios |

---

## L1 — Backend: búsqueda, filtros y página del socio

**Microtareas:** H1.S2.M2 (búsqueda normalizada con índice), H1.S2.M3 (filtros y orden por lista blanca),
H1.S3.M2 (perfil público y estadísticas), H1.S3.M3 (catálogo por socio). Más la de categorías
(`listarCategoriasDeLaTienda`), que es parte de H1.S2 en el contrato.

**CA:**
- Dado «Café de Caranavi» publicado, cuando se pide `q=cafe`, entonces aparece; `q=CAFÉ` también.
- Dado `orden=PRECIO`, entonces 400 `AP-CU140-01` sin consultar; `precioMin=10.00&precioMax=5.00` → 400 `AP-CU140-02`;
  `categoria=NO_EXISTE` → 400 `AP-CU140-03`; `q=a` → 400 `AP-CU140-04`; cursor de otro orden → 400 `AP-CU140-05`.
- Dados 45 resultados con el mismo precio, cuando se pagina con `orden=PRECIO_ASC` y `limite=20`, entonces las tres
  páginas no repiten ni pierden filas (desempate por id).
- Dado un socio SUSPENDIDO o inexistente, `verPerfilDeSocio` y `listarCatalogoDelSocio` → 404 igual.
- El perfil no trae documento, contacto, representantes ni compradores (regla 90.1.8).
- Sin filtros nuevos, `listarCatalogoDeAliados` responde exactamente como 1.1.0 (`CU138CatalogoDeAliadosTest` verde).

**DoD:**
```bash
python3 scripts/generar_ddl.py && git diff --exit-code -- sql/      # sin deriva (no se toca el esquema)
docker run -d --rm --name pg-l1 --network host -e POSTGRES_DB=pasanaku -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku mirror.gcr.io/library/postgres:16
(cd sql && PGPASSWORD=pasanaku psql -h 127.0.0.1 -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f aplicar.sql)   # EXIT=0
export BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku TESTCONTAINERS_RYUK_DISABLED=true
docker tag mirror.gcr.io/library/postgres:16 postgres:16
./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest --no-daemon
python3 scripts/verificar_pruebas_web.py && python3 scripts/verificar_criterios.py --servicio publicidad && python3 -I scripts/verificar_boveda.py
python3 scripts/generar_semillas.py && git status --short -- sql/ despliegue/   # solo los archivos de dev 21 de tu lista
EXPLAIN de la consulta con q: tiene que usar ix_pieza_creativa_busqueda / ix_socio_comercial_busqueda (pegar el plan)
```

### Prompt L1 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L1 de la Ola 1 del marketplace de AportaYa. Repo PasanakuBackend.
Seguí AGENTS.md y TODAS las reglas de .claude/rules (00, 10, 20 plan, 30 evidencia, 40 reporte, 60, 65, 70, 80, 90, 96, 97, 98).

1. git fetch; creá la rama claude/mkt-ola1-L1-tienda desde origin/claude/marketplace-ola1-plan (o desde origin/dev si
   el PR de la orquestadora ya se mergeó). Leé primero, completos:
   docs/trabajo/2026-12-05-marketplace-socios/{DECISIONES,PLAN,LOTES-OLA-1}.md,
   docs/CasosDeUso/CU-140 Explorar la tienda por categorías, búsqueda y filtros.md, CU-138, CU-141 (solo el agregado),
   servicios/publicidad/src/main/resources/openapi/publicidad.yaml (1.4.0, CONGELADO),
   docs/Restricciones.md §R-PUB-07 y §R-PUB-09, docs/entidades/14_publicidad_campanas.md §Tienda.
2. Escribí tu plan en docs/trabajo/2026-12-05-marketplace-socios/L1/PLAN.md (hitos → subtareas → microtareas con CA
   y DoD; las microtareas del PLAN compartido que cerrás son H1.S2.M2, H1.S2.M3, H1.S3.M2, H1.S3.M3). No edites el
   PLAN.md compartido.
3. SOLO podés tocar los archivos de la lista «archivos L1» de LOTES-OLA-1.md. Todo lo demás está congelado o es de
   otro lote (L2 implementa RutasDeResenasYSugerencias; no lo toques). Si te falta algo del contrato o del esquema,
   registralo como brecha en tu REPORTE con el cambio exacto y seguí contra un doble declarado en tres niveles
   (regla 65). Nunca escribas DDL a mano.
4. Implementá CU-140 siguiendo el patrón nativo de publicidad (CU138ConsultarCatalogoDeAliados, CatalogoDeAliadosRepositorio
   con jOOQ, RutasDeComprasAAliados para el estilo de rutas con setter): 
   - listarCatalogoDeAliados (vive en RutasDeLaTienda; PublicidadController está al tope de 300 líneas del barrido): filtros q, categoria, socio, precioMin, precioMax, entregaMaxDias,
     calificacionMin, orden y cursor. Borrá la rama 501 transitoria y reemplazá la prueba
     «501: un filtro de CU-140 todavia sin implementar…» de CatalogoDeAliadosWebTest por las de CU-140.
   - q: normalizá con la MISMA expresión del índice: publicidad.normalizar_busqueda(titulo || ' ' || coalesce(texto, ''))
     LIKE '%' || publicidad.normalizar_busqueda(:q) || '%' (y normalizar_busqueda(razon_social) para el socio, y el
     nombre de categoria_comercial). Escapá % y _ del texto de la persona. Pegá el EXPLAIN que use los índices.
   - orden por LISTA BLANCA (OrdenDelCatalogo) con desempate por id; nunca interpolar la entrada. Cursor opaco
     (CursorDelCatalogo): base64url de (orden, claves), atado al orden; mal formado u otro orden → AP-CU140-05.
   - Precios: BigDecimal, nunca double; filtros de precio validados como decimal con dos cifras (AP-CU140-02).
   - Calificación de cada publicación y del socio: contá SOLO resenas con estado_moderacion = 'PUBLICADA' y armá el
     valor con bo.aportaya.publicidad.dominio.CalificacionAgregada (CONGELADO; es el que también usa L2). 
     calificacionMin y MEJOR_CALIFICADOS comparan contra promedioParaComparar().
   - RutasDeLaTienda: listarCategoriasDeLaTienda (solo activas, por orden), verPerfilDeSocio (respuesta mínima:
     nombre, logo, descripción, categoría principal, CalificacionDetallada, ventasConfirmadas = compras
     ENTREGA_CONFIRMADA o PAGADA, entregaPromedioDias = promedio entre compra.creada_en y la operación ENTREGA de
     compra_a_aliado_operacion, publicacionesActivas), listarCatalogoDelSocio (= catálogo con socio fijado; 404 si el
     socio no existe o no está ACTIVO). Inyección por setter con ObjectProvider, como RutasDeComprasAAliados.
   - Semilla de demostración (infra/seeders/dev/21-catalogo-aliados-demo.json): asigná categoria_id a las
     publicaciones de demo (referencia por código, datos SINTÉTICOS declarados) y regenerá con
     python3 scripts/generar_semillas.py; solo pueden cambiar los archivos de dev 21 de tu lista.
     OJO (R0 #613, hallazgo 1): la semilla MÍNIMA de categorías ya no está en la rama base (espera el OK de Pablo
     en `claude/mkt-semilla-categorias`). Una referencia por código a una categoría que la base no tiene rompe
     sembrar_dev: hasta ese merge, la demo y las pruebas crean sus propias categorías SINTÉTICAS declaradas.
   - Ejemplos del simulado de tus cuatro operaciones, válidos contra el esquema.
5. Pruebas (regla 80): unitarios de OrdenDelCatalogo y CursorDelCatalogo (correcto, límite, inválido); webTest
   (TiendaWebTest + CatalogoDeAliadosWebTest) con la matriz negativa: sin token 401, rol OPERADOR_PUBLICIDAD 403,
   socio ajeno/suspendido 404, cada AP-CU140-0x con su 400; integrationTest contra PostgreSQL real (Testcontainers)
   para q con acentos, cada filtro, paginación estable de 45 filas en cada orden, perfil y agregados que coinciden
   con las reseñas insertadas. Los nombres de las pruebas de aceptación = los escenarios gherkin de CU-140
   (scripts/verificar_criterios.py los compara).
6. Entorno: nohup dockerd & ; imagen mirror.gcr.io/library/postgres:16 (Docker Hub da 429) con --network host;
   docker tag mirror.gcr.io/library/postgres:16 postgres:16 para Testcontainers; TESTCONTAINERS_RYUK_DISABLED=true;
   BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku para jOOQ. Un solo build de Gradle a la vez.
7. DoD: corré los comandos de la sección «DoD» de L1 en LOTES-OLA-1.md y pegá salidas LITERALES en
   docs/trabajo/2026-12-05-marketplace-socios/L1/evidencia/. Escribí L1/REPORTE.md (regla 40, AVANCE en la primera
   línea, Completado / A medias / Pendiente, No cubierto, riesgos). Sin datos personales en nada pegado.
8. Commit (terminá el mensaje con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push a tu rama y abrí
   PR a dev «MKT Ola 1 · L1: búsqueda, filtros y página del socio». Esperá la CI y corregí los rojos reales (nunca
   skip ni debilitar aserciones). NO mergees. Comentario final en el PR con SHAs, estado de la CI y la tabla de
   microtareas con su evidencia.
```

---

## L2 — Backend: reseñas, sugerencias, elegibilidad, agregados y «Mis compras»

**Microtareas:** H1.S4.M3 (elegibilidad en la escritura), H1.S4.M4 (filtro automático y denuncia), H1.S4.M5
(agregados), H1.S4.M6 (`GET /publicidad/compras/mias`). Incluye responder la reseña y las tres operaciones de
sugerencias de CU-142.

**CA:**
- Dada una compra PAGADA de la persona, cuando califica dos veces con la misma clave, entonces hay una sola reseña
  (201 las dos veces, mismo `resenaId`).
- Compra RETENIDA propia → 409 `AP-CU141-01`; compra ajena → 404; ya calificada con otra clave → 409 `AP-CU141-02`;
  sin token → 401; rol OPERADOR_PUBLICIDAD → 403.
- Un texto con teléfono, correo o número de documento se guarda enmascarado (`***`) y `textoFiltrado = true`; si no
  queda texto → 422 `AP-CU141-03` (y para sugerencias `AP-CU142-03`). El texto original nunca se loguea.
- Denunciar dos veces → 409 `AP-CU141-05`; el autor no denuncia la propia → 422 `AP-CU141-07`; un representante
  ACTIVO del socio de la reseña no la denuncia → 422 `AP-CU141-08`; la denunciada **sigue PUBLICADA** en los
  listados y en el promedio (A11: la denuncia queda ABIERTA para moderación, no oculta en el acto).
- Responder: solo representante ACTIVO del socio (otro → 404); segunda respuesta → 409 `AP-CU141-04`.
- Sugerir sin compra entregada a ese socio → 409 `AP-CU142-01`; `listarSugerenciasDelSocio` y `marcarSugerenciasLeidas`
  para no representantes → 404; el GET no cambia estado y marcar dos veces la misma lista → 200 con `marcadas` = 0.
- `PaginaDeResenas.resumen` sale de `CalificacionAgregada` contando solo PUBLICADAS y coincide con las reseñas.
- `listarMisCompras`: solo las del actor, paginado con desempate por id, `puedeCalificar` correcto.

**DoD:**
```bash
python3 scripts/generar_ddl.py && git diff --exit-code -- sql/      # sin deriva
(cd sql && PGPASSWORD=pasanaku psql -h 127.0.0.1 -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f aplicar.sql)   # EXIT=0
export BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku TESTCONTAINERS_RYUK_DISABLED=true
./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest --no-daemon
python3 scripts/verificar_pruebas_web.py && python3 scripts/verificar_criterios.py --servicio publicidad && python3 -I scripts/verificar_boveda.py
Prueba de concurrencia: dos calificarCompra en paralelo sobre la misma compra con claves distintas → una 201 y una 409 (pegar salida)
```

### Prompt L2 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L2 de la Ola 1 del marketplace de AportaYa. Repo PasanakuBackend.
Seguí AGENTS.md y TODAS las reglas de .claude/rules (00, 10, 20 plan, 30 evidencia, 40 reporte, 60, 65, 70, 80, 90, 91, 96, 97, 98).

1. git fetch; creá la rama claude/mkt-ola1-L2-resenas desde origin/claude/marketplace-ola1-plan (o desde origin/dev si
   el PR de la orquestadora ya se mergeó). Leé primero, completos:
   docs/trabajo/2026-12-05-marketplace-socios/{DECISIONES,PLAN,LOTES-OLA-1}.md,
   docs/CasosDeUso/CU-141 Calificar y reseñar una compra.md, CU-142 Sugerir al socio.md, CU-139 (la compra),
   servicios/publicidad/src/main/resources/openapi/publicidad.yaml (1.4.0, CONGELADO),
   docs/Restricciones.md §R-PUB-08, §R-PUB-10, §R-PUB-11, docs/entidades/14_publicidad_campanas.md §Tienda.
2. Escribí tu plan en docs/trabajo/2026-12-05-marketplace-socios/L2/PLAN.md (hitos → subtareas → microtareas con CA
   y DoD; cerrás H1.S4.M3, H1.S4.M4, H1.S4.M5, H1.S4.M6). No edites el PLAN.md compartido.
3. SOLO podés tocar los archivos de la lista «archivos L2» de LOTES-OLA-1.md. PublicidadController, RutasDeLaTienda y
   el catálogo son de L1: no los toques. CalificacionAgregada está CONGELADA (la comparten L1 y L2). Si te falta algo
   del contrato o del esquema, registralo como brecha con el cambio exacto y seguí contra un doble en tres niveles
   (regla 65). Nunca DDL a mano. Si emitir los eventos publicidad.resena_publicada / resena_denunciada /
   sugerencia_recibida exige tocar un archivo fuera de tu lista, NO los emitas: dejalos como PENDIENTE declarado.
4. Implementá CU-141 y CU-142 con el patrón nativo de CU139ComprarAAliado (organismo con la transacción, repositorio
   jOOQ con la precondición en la escritura, rutas por setter como RutasDeComprasAAliados):
   - RutasDeResenasYSugerencias: reemplazá cada 501 por la implementación; @Permiso("PARTICIPANTE") en todas; la
     identidad sale del token, nunca del cuerpo.
   - Elegibilidad EN LA ESCRITURA: INSERT ... SELECT desde compra_a_aliado WHERE id = :compra AND comprada_por = :actor
     AND estado IN ('ENTREGA_CONFIRMADA','PAGADA'); producto y socio se copian de la compra. La base además lo exige
     (triggers R-PUB-10/R-PUB-11): traducí su excepción y la violación de uq_resena_compra_compra_a_aliado_id /
     uq_denuncia_resena_denunciante a los códigos del contrato, nunca a un 500. Compra que no existe o es ajena → 404.
   - Idempotencia por Idempotency-Key, guardada en la base (1.4.0): resena_compra.clave_idempotencia (calificar),
     resena_compra.clave_respuesta (responder; índice único parcial uq_resena_compra_clave_respuesta) y
     denuncia_resena.clave_idempotencia (denunciar; uq_denuncia_resena_clave_idempotencia), sugerencia_socio.
     clave_idempotencia (sugerir): misma clave → misma respuesta; clave de otra operación → AP-CU141-06 / AP-CU142-02. Prueba de dos peticiones concurrentes con claves distintas sobre la misma
     compra: una gana, la otra 409.
   - FiltroDeTexto (dominio, puro): enmascara groserías (lista interna declarada como catálogo interno, sin inventar
     que es oficial), teléfonos, correos y números de documento; dice si enmascaró; texto vacío tras filtrar →
     AP-CU141-03 / AP-CU142-03. Nunca loguees el texto (regla 90.2.1).
   - Autor público (A10, 1.4.0): `autor` = «Comprador verificado» en ResenaPublica y SalidaSugerencia. NO pidas ni
     leas el nombre (ni de identidad ni de ningún lado): no hay consentimiento registrado (regla 90.2.8).
   - Agregados (H1.S4.M5): PaginaDeResenas.resumen con bo.aportaya.publicidad.dominio.CalificacionAgregada, contando
     solo estado_moderacion = 'PUBLICADA' (estrellas_producto para la publicación, estrellas_socio para el socio).
   - Denuncia (A11): crea denuncia_resena ABIERTA con su clave y NO cambia estado_moderacion (la reseña sigue
     PUBLICADA hasta moderación). Autor → 422 AP-CU141-07; representante ACTIVO del socio de la reseña → 422
     AP-CU141-08 (sin fila).
   - Responder: solo representante ACTIVO del socio de la reseña (como confirmarEntregaDeCompra); una vez: el UPDATE
     lleva `WHERE respuesta_socio IS NULL` (regla 96.3.2) y guarda clave_respuesta; la base además rechaza editarla
     (fn_pub_resena_inmutable, R-PUB-10) — traducí ese rechazo a 409 AP-CU141-04, nunca a un 500.
   - listarMisCompras: solo comprada_por = actor, orden creada_en DESC, id DESC, cursor opaco; puedeCalificar y resenaId.
   - sugerirAlSocio elige la compra entregada más reciente de la persona con ese socio (el cliente no manda compraId);
     listarSugerenciasDelSocio es una lectura SIN efecto (1.4.0); marcarSugerenciasLeidas pasa RECIBIDA → LEIDA con
     la precondición en el UPDATE, solo del socio de la ruta, idempotente por estado (devuelve cuántas cambió);
     listarMisSugerencias solo las propias. La base rechaza cambiar compra, socio, autor o clave de una sugerencia
     (fn_pub_sugerencia_inmutable).
   - Ejemplos del simulado de tus diez operaciones, válidos contra el esquema.
5. Pruebas (regla 80, 90): unitarios de FiltroDeTexto (correcto, límite, inválido); webTest con la matriz negativa
   COMPLETA por operación (sin token 401, otro rol 403, otro usuario 404, sin Idempotency-Key 400, cada código 409/422);
   integrationTest contra PostgreSQL real (Testcontainers) de elegibilidad, idempotencia, concurrencia, denuncia,
   respuesta y agregados. Nombres de las pruebas de aceptación = escenarios gherkin de CU-141 y CU-142.
6. Entorno: nohup dockerd & ; mirror.gcr.io/library/postgres:16 (Docker Hub da 429) --network host;
   docker tag mirror.gcr.io/library/postgres:16 postgres:16; TESTCONTAINERS_RYUK_DISABLED=true;
   BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku. Un solo build de Gradle a la vez.
7. DoD: los comandos de «DoD» de L2 en LOTES-OLA-1.md con salidas LITERALES en
   docs/trabajo/2026-12-05-marketplace-socios/L2/evidencia/. Reporte de seguridad (regla 90.6: amenaza, control con
   archivo:línea, test negativo, resultado, riesgo residual). L2/REPORTE.md (regla 40, AVANCE en la primera línea).
8. Commit (terminá con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push y PR a dev
   «MKT Ola 1 · L2: reseñas, sugerencias y Mis compras». Esperá la CI y corregí los rojos reales. NO mergees.
   Comentario final en el PR con SHAs, CI y la tabla de microtareas con su evidencia.
```

---

## L3 — App Flutter: la tienda nueva

**Microtareas:** H1.S5.M1 (`CarruselDeCategorias`), H1.S5.M2 (buscador y filtros), H1.S5.M3 (tarjeta con imagen,
precio, estrellas y socio tocable), H1.S5.M4 (página del socio), H1.S5.M5 (Mis compras, calificar, sugerir).
H1.S5.M6 (TEST + TestFlight) **no** es de este lote: es de la mergeadora/despachadora tras L1–L4.

**CA:**
- El carrusel se desplaza en X, cada categoría es un botón con nombre accesible y estado «seleccionada» anunciado; el
  ícono 3D tiene respaldo si el asset falta.
- El buscador espera 300 ms, manda `q` y los filtros al cliente generado; los chips reusan `ChipsDeFiltro`.
- Cada vista (tienda, página del socio, Mis compras, hoja de calificación, hoja de sugerencia) resuelve cargando, con
  datos, vacío que orienta y error accionable (regla 95.2); un 501 del backend se muestra como «todavía no disponible».
- Sin compra entregada el botón «Calificar» no aparece; el servidor igual rechaza (409) y la app lo explica.
- Estrellas: botones accesibles 1–5, sin depender solo del color; claro y oscuro; movimiento reducido respetado.
- Los errores del servidor se muestran asociados al campo (texto) y lo escrito no se pierde; doble envío bloqueado.

**DoD:**
```bash
cd packages/diseno_flutter && flutter test test/widget/carrusel_de_categorias_test.dart test/widget/estrellas_test.dart
cd apps/movil && dart format --set-exit-if-changed lib test && dart analyze --fatal-infos && flutter test test/alianzas
goldens en Linux con docker (memoria goldens-linux-docker; el job «App — goldens (Linux)» del CI es el árbitro)
capturas 3 viewports (360×800, 768×1024, 1280×800) × 2 temas de: tienda, página del socio, Mis compras, calificar — mirarlas
```

### Prompt L3 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L3 de la Ola 1 del marketplace de AportaYa: la tienda nueva en la app Flutter. Repo
PasanakuBackend. Seguí AGENTS.md (abrí y leé completos los SKILL.md obligatorios de apps/movil: D1, D2 y D4 —
pasanaku-diseno, pasanaku-app-movil-ux, pasanaku-movimiento, pasanaku-ui-componentes— y registralos en tu
checkpoint) y TODAS las reglas de .claude/rules (00, 10, 20, 30, 40, 60, 65, 70, 80, 90, 95).

1. git fetch; creá la rama claude/mkt-ola1-L3-app desde origin/claude/marketplace-ola1-plan (o origin/dev si el PR
   de la orquestadora ya se mergeó). Leé: docs/trabajo/2026-12-05-marketplace-socios/{DECISIONES,PLAN,LOTES-OLA-1}.md,
   CU-140, CU-141, CU-142 en docs/CasosDeUso, servicios/publicidad/src/main/resources/openapi/publicidad.yaml 1.4.0
   (CONGELADO) y lo que ya existe en apps/movil/lib/pantallas/alianzas/ (pantalla_tienda, tarjeta_de_publicacion,
   pantalla_publicacion, hoja_de_compra, dominio/).
2. Plan en docs/trabajo/2026-12-05-marketplace-socios/L3/PLAN.md (cerrás H1.S5.M1–M5). No edites el PLAN compartido.
3. SOLO podés tocar los archivos de «archivos L3» de LOTES-OLA-1.md. packages/diseno_flutter/pubspec.yaml y los
   assets son de L4: cargá los íconos con AssetImage('assets/categorias/<iconoClave>.webp', package: 'aportaya_diseno')
   y un respaldo (ícono plano del sistema de diseño) cuando el archivo no esté. Reusá antes de crear (regla 95.1):
   ChipsDeFiltro, Cabecera, ImagenDeLaOferta y los tokens; nada de literales de color, espacio o tipografía.
4. Backend: L1 y L2 se implementan en paralelo. Trabajá contra el cliente Dart generado (clientes/dart/publicidad,
   ./gradlew generateOpenApiClients) y contra el simulado/Scalar con los ejemplos 1.4.0; eso es un DOBLE declarado:
   ejercitá los tres niveles (correcto, límite —página vacía, sin reseñas, 50 ítems—, inválido —400 AP-CU140-0x,
   409 AP-CU141-01/02, 404, 501, red caída—) y declaralo en el REPORTE. Nada se declara verificado contra TEST hasta
   que L1 y L2 estén desplegados.
5. Construí:
   - packages/diseno_flutter/lib/moleculas/carrusel_de_categorias.dart (molécula tonta: lista, seleccionada,
     onSeleccionar; Semantics de botón con selected) y estrellas.dart (lectura y entrada 1–5, accesible).
   - En apps/movil/lib/pantallas/alianzas/: carrusel arriba de la tienda, buscador con debounce 300 ms, chips + hoja
     de filtros (precio, entrega, calificación, orden), tarjeta con imagen, precio (cadena decimal, nunca double),
     estrellas y socio tocable; página del socio (cabecera con logo/iniciales, estadísticas, grilla); «Mis compras»;
     hoja de calificar (estrellas de producto y de socio + reseña) y hoja de sugerir. Contenedor separado de
     presentación (regla 95.1.6). Rutas nuevas en rutas_de_la_tienda.dart / rutas.dart de la carpeta.
   - Cuatro estados por vista, error accionable sin texto crudo del backend, claro/oscuro, reduce motion,
     sin desplazamiento automático, foco visible, objetivos ≥ 48 dp.
6. Pruebas: widget tests de cada vista y de las dos moléculas (incluye semántica), goldens Linux por docker en
   claro/oscuro, capturas 3 viewports × 2 temas mirándolas de verdad (regla 95.7) — tienda, página del socio, Mis
   compras, calificar — en evidencia/. dart format, dart analyze --fatal-infos y flutter test verdes.
7. DoD: comandos de «DoD» de L3 en LOTES-OLA-1.md, salidas LITERALES en L3/evidencia/; L3/REPORTE.md (regla 40,
   AVANCE en la primera línea, «No cubierto» con lo verificado solo contra el doble).
8. Commit (terminá con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push, PR a dev
   «MKT Ola 1 · L3: la tienda nueva en la app». Esperá la CI (goldens Linux y los de macOS cuando corran) y corregí los
   rojos reales; nunca regeneres un golden para tapar un cambio no buscado. NO mergees. Comentario final con SHAs, CI
   y la tabla de microtareas con evidencia.
```

---

## L4 — Íconos 3D de las categorías (ya en curso en otra sesión)

La genera otra sesión en la rama `claude/mkt-iconos-3d` (al momento de escribir esto la rama todavía no existe en el
remoto). Esta orquestadora **solo** deja el contrato: la tabla «Contrato de assets» de arriba y la lista
«archivos L4». No se escribe prompt nuevo para no duplicar el trabajo en curso.

**Microtarea:** H1.S1.M4. **CA:** los 14 íconos existen con las 14 claves exactas, en 1x/2x/3x, cada WebP ≤ 60 KB,
maestro ≥ 1080 px por script, procedencia y licencia propia declaradas. **DoD:**
```bash
for c in almacen tecnologia hogar salud_farmacia belleza_cuidado moda_calzado educacion_libreria bebes_ninos mascotas deportes ferreteria_construccion restaurantes_comida movilidad_repuestos servicios; do
  for d in "" 2.0x/ 3.0x/; do identify -format "%f %wx%h %b\n" packages/diseno_flutter/assets/categorias/${d}$c.webp; done; done
cd packages/diseno_flutter && flutter test     # el pubspec declara los assets y nada se rompe
```
Si la sesión de L4 eligió otra ruta o nombres, **gana este contrato** (lo leen la semilla y L3); la diferencia se
corrige en la rama de L4, no en la semilla.

---

## Verificación de disjunción (H1.S0.M1)

```bash
python3 - <<'EOF'
import re, pathlib, collections
t = pathlib.Path('docs/trabajo/2026-12-05-marketplace-socios/LOTES-OLA-1.md').read_text()
lotes = {m[0]: [l.strip() for l in m[1].splitlines() if l.strip()] for m in re.findall(r'```archivos (L\d)\n(.*?)```', t, re.S)}
dueno = collections.defaultdict(list)
for l, fs in lotes.items():
    for f in fs: dueno[f].append(l)
rep = {f: ls for f, ls in dueno.items() if len(ls) > 1}
pref = [(a, b) for a in dueno for b in dueno if a != b and a.endswith('/') and b.startswith(a) and dueno[a] != dueno[b]]
print({l: len(fs) for l, fs in lotes.items()}, 'repetidos:', rep, 'carpeta de un lote con archivo de otro:', pref)
EOF
```
Salida pegada en `evidencia/h1-s0-m1-disjuncion.txt`.
