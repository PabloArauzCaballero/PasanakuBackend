# Informe — REV11 · Revisión ultra estricta de EJEC11 (orden de cobro por calificación)

> **TERCERA PASADA sobre `182ac0df` (código en `8da4cf87`), 2026-12-02: VEREDICTO PASS CON OBSERVACIONES — apto para
> fusionar en lo técnico; quedan abiertas solo decisiones de negocio y nits.** Regresión `--rerun-tasks` en verde,
> `ci_pasos.sh` «FALLOS: ninguno». Abiertos: 0 Bloqueante · 0 Alta técnica · 0 Media técnica · 0 Baja · 4 Nit
> (+ R11-01 Alta y R11-05 Media como `DECISION_REQUIRED` de Pablo, fuera del alcance técnico; + 1 preexistente).

## Tercera pasada `182ac0df`
```text
$ (worktree 182ac0df) ./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:transparencia:integrationTest :servicios:transparencia:check
BUILD SUCCESSFUL in 2m 58s · rc=0
grupos test 130 · webTest 181 · integrationTest 363 · testBarrido 2 — 0 fallos
transparencia test 27 · webTest 55 · integrationTest 150 · testBarrido 2 — 0 fallos
CU137AsignarOrdenPorCalificacionTest 6/6 · CU137AutorizacionYFotoTest 3/3 · CU137FallosYPrivacidadTest 8/8
$ (worktree 182ac0df) bash ci_pasos.sh → 15/15 exit=0 · FALLOS: ninguno · git status vacío después
$ pruebas propias (CU999RevisionR11Test + CaidaReal + Tercera, temporales) → BUILD SUCCESSFUL in 36s
R11|authz-integrante-no-organizador-preguntas|0 · R11|authz-mas-ajeno-total-preguntas|0
R11|tercera-authz-preguntas|0 · R11|tercera-authz-organizador-preguntas|1
R11|rls-integrante|1 · rls-organizador|1 · rls-ajeno|0 · rls-SOPORTE|0 · rls-AUDITORIA_LEER|0 · rls-ADMIN|0 · rls-SUPERADMIN|0 · rls-sistema|4
R11|rls-detalle-rol-real-u2|…miCalificacion=…turno=2…puntaje=62.47… integrantes=4
R11|tercera-factor-3-decimales-cliente-real|ErrorDeNegocio AP-CU137-01 · turnos=0
R11|dos-cupos-detalle|OrdenDeCobro[…miCalificacion=MiCalificacion[turno=3,…]]     (antes: TooManyRowsException)
R11|sin-foto-ordenDeCobro|OrdenDeCobro[criterio=CALIFICACION, asignadoEn=null, miCalificacion=null]   ← R11-14
R11|apagada|AP-CU137-01 en 392 ms · lenta-5s|AP-CU137-01 en 3084 ms · reintento preguntas=1 · privacidad-eventos-con-puntaje|0
```
Evidencia: `evidencia/r3-regresion-182ac0df.txt`, `r3-propias-182ac0df.txt`, `r3-contrato-semilla-rls.txt`,
`r3-ci-y-nits-182ac0df.txt`, fuente `fuentes/CU999RevisionR11TerceraTest.java.txt`.

| Hallazgo | Estado en `182ac0df` |
|---|---|
| R11-00 | CERRADO (2.ª pasada) |
| R11-01 Alta (organizador primero sin historial) | FUERA DEL ALCANCE TÉCNICO: `DECISION_REQUIRED` (Pablo). Sigue reproduciéndose (`borde1b`) |
| R11-02 Alta | **CERRADO**: `aCalificar` verifica `esAdministrador`; integrante y ajeno → AP-CU69-07 con **0** consultas; el organizador, 1 |
| R11-03 Media | **CERRADO**: RLS ENABLE+FORCE `pol_calificacion_turno_titular`; titular 1 fila, ajeno/soporte/auditoría/admin 0, sistema 4; el detalle con rol real sigue dando la propia. **¿Alguien quedó sin acceso que necesite?** Ningún camino del producto lee las fotos ajenas: el inicio escribe como sistema (`WITH CHECK` pasa), el detalle lee la propia, el organizador no necesita el puntaje ajeno para operar (la regla lo prohíbe) y ninguna ruta de backoffice lee la tabla. Consecuencia a anotar: `rol_auditor` (no es miembro de `rol_aplicacion`) y los roles de backoffice ya no ven la foto; un reclamo sobre el orden se audita con proceso de sistema (ver R11-15) |
| R11-04 Media | **CERRADO**: `grupos.yaml` 2.0.0 declarado INCOMPATIBLE con las 6 operaciones, período de convivencia (rutas publicadas, deprecated, 410) y retiro en la próxima mayor coordinado con app y portal; `transparencia.yaml` 1.1.0 (solo agrega) |
| R11-05 Media (A3/A7) | FUERA DEL ALCANCE TÉCNICO: `DECISION_REQUIRED` (Pablo) |
| R11-06 Baja | **CERRADO**: con el cliente HTTP real, factor con 3 decimales → «sin dato» → AP-CU137-01, nada escrito. Residual: un puerto que no sea el cliente HTTP (el doble) todavía puede provocar `ArithmeticException` en `CU137AsignarOrdenPorCalificacion` — no alcanzable en producción |
| R11-07 Baja | **CERRADO**: dos cupos → `miCalificacion` del primer turno, sin 500 |
| R11-08 Baja | **CERRADO**: semilla SQL y `seeders/minimos/10-roles-y-permisos.json` describen la lectura de la calificación |
| R11-09 Baja | INTENCIONAL documentado (literal de la regla); se acepta |
| R11-10 Nit | ABIERTO: conflicto textual con EJEC-9 al fusionar (se resuelve conservando ambos hunks) |
| R11-11 Nit | ABIERTO: `CU20ModalidadTest:14` sigue llamándose «rechaza el sorteo como modalidad» y no rechaza nada |
| R11-12 Nit | ABIERTO: `CU69IniciarGrupo.java:31-32` sigue diciendo que la última firma conforma |
| R11-13 | PREEXISTENTE (sin moneda en `turno.monto_estimado_cobro`) |
| **R11-14 Nit (nuevo)** | Quien no es titular de una foto (p. ej. entró por traspaso) recibe `criterio=CALIFICACION` con `asignadoEn=null`: con RLS, `min(congelado_en)` solo ve filas propias. El contrato (`grupos.yaml:1922`) dice «nulo en un grupo sorteado». Corregir: leer `asignadoEn` de `turno`/`historial_estado_grupo` (no sensible) o documentar el nulo |
| **R11-15 Info (nuevo)** | Con FORCE RLS, `rol_auditor` y backoffice ya no leen la foto. Si un reclamo del orden debe auditarse desde backoffice, hace falta una ruta privilegiada auditada; hoy no existe ni se pidió |

---
## Segunda pasada y revisión original (se conservan tal cual)

> **RE-REVISIÓN sobre `c5c62944` (2026-12-02): VEREDICTO GLOBAL FAIL — cambios requeridos, sin bloqueante.**
> R11-00 **CERRADO** (regresión `--rerun-tasks` en verde). Ítems: 7 PASS (1, 2, 4, 5, 6, 8, 9) · 2 FAIL (3, 7) · 0 BLOCKED.
> Hallazgos abiertos: 0 Bloqueante · **2 Alta** (R11-01 decisión, R11-02 defecto) · 3 Media · 4 Baja · 2 Nit (+1 preexistente).
> `c5c62944` solo cambia tests y docs: `git diff ec2f89be c5c62944 -- '*/src/main/**' sql/` vacío, así que todo hallazgo
> de producto sigue igual y se re-reprodujo (`evidencia/r2-c5c62944-propias-y-ci.txt`).

## Re-revisión `c5c62944` (f7403c68 + c5c62944)
```text
$ (worktree c5c62944) ./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:transparencia:integrationTest :servicios:transparencia:check
> Task :servicios:grupos:testBarrido
BUILD SUCCESSFUL in 3m 1s · rc=0
grupos test 129 · webTest 181 · integrationTest 360 · testBarrido 2 — 0 fallos
transparencia test 27 · webTest 55 · integrationTest 150 · testBarrido 2 — 0 fallos
CU137AsignarOrdenPorCalificacionTest 6/6 · CU137FallosYPrivacidadTest 8/8 · CU20ModalidadTest 1/1
$ bash ci_pasos.sh (en c5c62944) → FALLOS: ninguno
$ pruebas propias CU999RevisionR11* (en c5c62944) → BUILD SUCCESSFUL in 34s
R11|authz-integrante-no-organizador-preguntas|1          ← R11-02 sigue
R11|authz-mas-ajeno-total-preguntas|2
R11|borde1b|[organizador primero …]                       ← R11-01 sigue (aserción de la prueba)
R11|factor-3-decimales|java.lang.ArithmeticException: Rounding necessary   ← R11-06 sigue
R11|dos-cupos-detalle-EXCEPCION|org.jooq.exception.TooManyRowsException   ← R11-07 sigue
R11|apagada|AP-CU137-01 en 383 ms; sin cambios=true · R11|lenta-5s|AP-CU137-01 en 3081 ms; sin cambios=true
R11|privacidad-eventos-con-puntaje|0
```
| Hallazgo | Estado en `c5c62944` |
|---|---|
| R11-00 Bloqueante (CU20Test 303 líneas) | **CERRADO**: test movido a `CU20ModalidadTest`; `testBarrido` en verde |
| R11-01 Alta, R11-02 Alta | ABIERTOS (sin cambios de producto) |
| R11-03, R11-04, R11-05 Media | ABIERTOS |
| R11-06, R11-07, R11-08, R11-09 Baja | ABIERTOS |
| R11-10 Nit (conflicto con EJEC-9) | ABIERTO; el dato de la orquestadora queda resuelto: en `86e6e903` `puntajeDe` YA filtra `vigente_hasta IS NULL` y entra a la fusión sin conflicto (el conflicto es el hunk vecino). La «Coordinación» del REPORTE de EJEC11 dice «cuando EJEC-9 agregue…»: ya está agregado. Sin el filtro, con `uq_puntaje_reputacion_usuario_id` retirado, `fetchOptional` lanzaría `TooManyRowsException` → 500 en transparencia → AP-CU137-01 permanente para quien tenga historia: no ocurre con la fusión correcta |
| R11-11 Nit (nombre «rechaza el sorteo…») | ABIERTO: se movió a `CU20ModalidadTest` con el mismo nombre engañoso |
| R11-12 Nit (javadoc A6) | ABIERTO |
| Ítem 1 | PASS en `c5c62944` (era FAIL en `ec2f89be`) |
| Ítem 5 | Refuerzo de EJEC11: `rechazaConTransparenciaApagada` (cliente real, puerto cerrado) y 422 sin traza en el borde (`GruposInicioYEtapaWebTest`) — cierra parte de mi «No cubierto» (422 HTTP) |
| Ítem 9 | PASS: el REPORTE nuevo cita la corrida final y es coherente con lo reproducido; sigue llamando «compatibles» a los cambios de contrato (cubierto por R11-04) |

---
## Revisión original sobre `ec2f89be` (se conserva tal cual)

> **VEREDICTO GLOBAL: FAIL — CAMBIOS REQUERIDOS (no apto para fusionar).** La regresión `--rerun-tasks` está en ROJO en `ec2f89be` (R11-00). Ítems: 5 PASS (2, 4, 5, 6, 8) · 4 FAIL (1, 3, 7, 9) · 0 BLOCKED.
> Hallazgos: **1 Bloqueante** · 2 Alta · 3 Media · 4 Baja · 3 Nit (+1 preexistente).

- Fecha: 2026-12-02 · Rama revisada: `claude/mvp-ejec11-orden-por-calificacion` @ `ec2f89be` (base EJEC-8 `54cfb980`;
  `origin/dev` es ancestro) · Rama del informe: `claude/mvp-rev11-orden-por-calificacion` (solo `docs/`).
- No se tocó código de producto. Las dos pruebas propias de la revisión se escribieron, corrieron y **se borraron**
  del árbol; su fuente queda en `evidencia/fuentes/` (`.java.txt`) para que cualquiera las repita.
- Entorno: Postgres 16 de Testcontainers (Docker levantado en este contenedor) para `integrationTest`; base local
  `rev11` con `sql/aplicar.sql` de `ec2f89be` (rc 0) para `generateJooq` (`BD_URL_ADMIN`) y para las consultas de
  privilegios. Doble de `transparencia` = el declarado por EJEC11 (`DobleDeCalificaciones`) **y**, en mis pruebas de
  caída, el **cliente HTTP real** `CalificacionesPorHttp` con los tiempos de producción (`ConfiguracionDeClientes`)
  contra un puerto cerrado, un servidor que demora 5 s y un servidor sano.

## Regla de negocio decidida por el usuario — cumplimiento punto por punto

| Regla | Veredicto | Evidencia |
|---|---|---|
| Puntaje INTERNO | PASS | solo `transparencia` → `grupos` con identidad de servicio; ninguna respuesta pública lo trae (`i3-*`) |
| Mejor puntaje cobra primero | PASS | `borde2`, `borde4`, `borde5` (`i2-i5-pruebas-propias.txt`) |
| Orden congelado al iniciar con foto | PASS | foto en `grupos.calificacion_turno`, `UPDATE/DELETE` revocados + trigger (`i3-quien-lee-la-foto.txt`); reintento no reordena (`reintento`, `vuelve`) |
| Empate por fecha de ingreso | PASS (con R11-01) | `borde1`, `borde3`; desempate final por número de cupo (`borde1b`) |
| Sin historial al final | PASS | `borde5`: un 0.00 con historial cobra antes que quien no tiene historial (literal de la regla; ver R11-09) |
| Sorteo eliminado | PASS | 410 `AP-CU60-13` (`GruposOrdenDeCobroWebTest`, `TurnosControllerWebTest` en `i1-dirigidos.txt`) |
| Cada uno ve solo su propio puntaje y los factores | PASS a nivel API (con R11-03 en base) | `privacidad-detalle-de-u1..u4-ajenos-visibles|0` |
| Orden inamovible (sin permutas ni subastas) | PASS con hueco registrado (R11-05) | 410 `AP-CU62-06`/`AP-CU64-07`; el traspaso ordinario sigue moviendo el turno (A3) |
| Organizador sin posición especial | **FAIL de intención** (R11-01) | `borde1b`: en un grupo nuevo sin historial el organizador cobra **siempre** primero |
| Grupos ya sorteados conservan su orden | PASS | `CU137FallosYPrivacidadTest.sorteadoAntesConservaSuOrden` en verde |

## Veredicto por ítem del encargo

### Ítem 1 — Tests dirigidos con rol real y regresión `--rerun-tasks` · FAIL (dirigidos PASS, regresión ROJA por R11-00)
```text
$ ./gradlew --no-daemon --rerun-tasks … (dirigidos; evidencia/i1-dirigidos.txt)
BUILD SUCCESSFUL in 2m 4s · rc=0
  bo.aportaya.grupos.CU137AsignarOrdenPorCalificacionTest tests=6 failures=0   (SET LOCAL ROLE svc_grupos)
  bo.aportaya.grupos.CU137FallosYPrivacidadTest tests=7 failures=0
  bo.aportaya.grupos.CU20Test tests=21 failures=0 · CU69* 0 fallos (integrationTest dirigido: 126 tests)
  OrdenPorCalificacionTest 5/5 · CalificacionesPorHttpTest 6/6 · GruposOrdenDeCobroWebTest 5/5 · TurnosControllerWebTest 2/2 · GruposSubastaWebTest 5/5
  transparencia: CalificacionesParaOrdenRepositorioTest 3/3 (rol real) · CalificacionesParaOrdenWebTest 4/4 · SeguridadWebTest 6/6 · PrivacidadDelPuntaje 10/10

$ ./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:transparencia:integrationTest :servicios:transparencia:check
> Task :servicios:grupos:testBarrido FAILED
BarridoTest > tamano-archivo: ningun archivo llega a 300 lineas FAILED
BUILD FAILED in 2m 53s · rc=1
servicios/grupos/build/test-results/test: tests=129 failures=0 errors=0
servicios/grupos/build/test-results/webTest: tests=180 failures=0 errors=0
servicios/grupos/build/test-results/integrationTest: tests=359 failures=0 errors=0   (358 del REPORTE + el CU20 agregado después)
servicios/transparencia/build/test-results/{test,webTest,integrationTest}: 27 / 55 / 150, 0 fallos (transparencia:check en verde)
Expecting empty but was: ["test/java/bo/aportaya/grupos/CU20Test.java  303 lineas (limite 300)"]
```
Archivos: `evidencia/i1-dirigidos.txt`, `evidencia/i1-regresion.txt`.

### Ítem 2 — Orden en casos borde · PASS (y R11-01 sobre la intención)
Prueba propia `CU999RevisionR11Test` (Postgres real, `SET LOCAL ROLE svc_grupos`, doble declarado de transparencia).
Todas sus aserciones pasaron (`BUILD SUCCESSFUL in 31s`). `bd946084…` es el organizador (cupo 1) en todos los casos.
```text
borde1  todos sin historial, ingresos 03/01/02/01 (org. el más tardío) → cupo2, cupo4, cupo3, organizador   ✔
borde1b todos sin historial, misma fecha                               → organizador (cupo 1) PRIMERO        ✔ (R11-01)
borde2  80.00 / "80.0" / 80 / 95.50, fechas 05/04/04/09                → 95.50, luego 80.0 y 80 (fecha 04, cupo 2<3), luego 80.00 ✔ (escala no influye)
borde3  todos 70.00, fechas 01/04/03/02                                → cupo1, cupo4, cupo3, cupo2           ✔
borde4  organizador 99.99 (ingreso más tardío)                         → organizador primero                 ✔
borde5  organizador 0.00 CON historial, uno sin historial              → 60, 40, organizador(0.00), sin historial ✔
```

### Ítem 3 — Privacidad del puntaje ajeno · PASS en API/eventos/logs · FAIL en base (R11-03)
```text
R11|privacidad-eventos-con-puntaje|0          (evento_dominio payload+metadatos sin 87.31/62.47/55.19/"puntaje"/"factores")
R11|privacidad-historial-con-puntaje|0
R11|privacidad-detalle-de-u1-ajenos-visibles|0 miCalificacion=…puntaje=87.31…   (organizador: solo el suyo)
R11|privacidad-detalle-de-u2-ajenos-visibles|0 …62.47…
R11|privacidad-detalle-de-u3-ajenos-visibles|0 …55.19…
R11|privacidad-detalle-de-u4-ajenos-visibles|0 miCalificacion=…tieneHistorial=false, puntaje=null…
```
- Logs: el único log nuevo es `BITACORA.warn("calificaciones para el orden sin credencial de servicio: sin dato")`
  (sin ids) — `evidencia/i3-logs-eventos.txt`.
- Backoffice: `ConsultarDetalleDelGrupo` exige pertenencia (AP-CU69-14) y `calificacion_turno` solo se lee en
  `OrdenDeCobro.de` por el participante de la sesión; ninguna ruta de backoffice la lee. En transparencia,
  `SOPORTE`, `AUDITORIA_LEER`, `ORGANIZADOR`, `PARTICIPANTE`, `SERVICIO_ENTREGAS` → 403 (`CalificacionesParaOrdenWebTest`
  4/4 reproducido).
- **¿Quién puede leer `calificacion_turno`?** `svc_grupos` (SELECT, INSERT) y `rol_auditor` (SELECT). **Sin RLS**,
  mientras su fuente `transparencia.puntaje_reputacion` tiene RLS FORCE deny-by-default → R11-03.
```text
   rolname   | sel | ins | upd | del          relname            | relrowsecurity | relforcerowsecurity
 rol_auditor | t   | f   | f   | f            calificacion_turno | f              | f
 svc_grupos  | t   | t   | f   | f            puntaje_reputacion | t              | t     (transparencia)
```

### Ítem 4 — Servicio a servicio · PASS
- `@Permiso("SERVICIO_GRUPOS")` en `RutasDeCalificaciones.java:43`; la guardia (`GuardiaDePermiso`) compara contra el
  rol/permisos del token ya verificado; 401 sin token, 403 a 5 roles de persona/servicio (web 4/4 + `SeguridadWebTest`
  6/6 reproducidos). El cliente manda `Authorization: Bearer <token de servicio>` (`R11|sano-authorization|Bearer
  token-de-servicio-sintetico`), nunca el de la sesión; sin credencial falla cerrado (`CalificacionesPorHttpTest` 6/6).
- Respuesta mínima: `usuarioId, tieneHistorial, puntaje, modeloVersion, calculadoEn, factores[codigo,contribucion]` —
  exactamente lo que congela la foto. No viajan nivel, indicadores ni eventos.
- Pero: el **pedido** de esos puntajes sale **antes** de autorizar a quien inicia → R11-02.
- Catálogo del rol desactualizado (`SERVICIO_GRUPOS` «nunca el puntaje») → R11-08.

### Ítem 5 — Transparencia caída / lenta · PASS
Cliente HTTP REAL con los tiempos de producción, rol real, la MISMA clave en los tres intentos:
```text
R11|apagada|AP-CU137-01 en 327 ms; sin cambios=true          (puerto cerrado: conexión rechazada)
R11|lenta-5s|AP-CU137-01 en 3084 ms; sin cambios=true        (servidor que demora 5 s: corta el timeout de lectura de 3 s)
R11|vuelve|Iniciado[…CONFORMADO, 4, 4] == Iniciado[…CONFORMADO, 4, 4] llamadas=1 orden=[<el de 90.00> …]
```
«sin cambios» compara estado/cupos del grupo + conteos de turnos, fotos, periodos, historial y eventos. Nunca 500 en
estos caminos; `AP-CU137-01` es `ErrorDeNegocio` → 422 por `ManejadorGlobalDeErrores`. **No cubierto**: el 422 a
nivel HTTP de `/inicio` (no hay prueba web que lo ejercite) y la apertura del circuito (es la clase compartida
`ClienteConCircuito`, ya probada en su módulo). Excepción encontrada: un factor con 3 decimales da 500 → R11-06.

### Ítem 6 — ¿Lee el puntaje VIGENTE? · PASS (condicionado al orden de fusión)
En `ec2f89be` sola hay `UNIQUE (usuario_id)` en `puntaje_reputacion`: una fila por persona, `fetchOptional` no puede
traer varias. EJEC11 no agrega consulta propia: lee por `ConsultarPuntaje.puntajeVisible → puntajeDe`. Fusión de
prueba con `origin/claude/mvp-ejec9-grant-delete` (`86e6e903`): `puntajeDe` queda con `.and(vigente_hasta IS NULL)`;
**un conflicto textual** en `ReputacionRepositorio.java` (hunks vecinos `componentesDe` / `cerrarVigencia`), que se
resuelve conservando ambos (`evidencia/i6-fusion-ejec9.txt`) → R11-10 (nit de coordinación).

### Ítem 7 — A6 y compatibilidad del contrato · FAIL (R11-04)
- A6 no rompe a EJEC-8: `CU69*` 0 fallos y `CU69EventoDeInicioTest` 3/3 (la cuota 1 sigue naciendo solo en el inicio).
- Consumidores reales en el repo (`evidencia/i7-consumidores.txt`): la app usa `grupoConformado`
  (`apps/movil/lib/pantallas/pasanaku/dominio/detalle_del_grupo.dart:38`), `puedeSortear`
  (`seccion_del_grupo.dart:111`, `pantalla_sorteo_vista.dart:24`), manda `modalidadTurnos: SORTEO_ALEATORIO`
  (`pantalla_crear_grupo.dart:59`), y tiene pantallas de permuta/sorteo. Con `grupoConformado` siempre `false` la app
  ya no avisa «el grupo quedó completo» (degradación silenciosa, no rotura). Crear grupo con `SORTEO_ALEATORIO` sigue
  funcionando (el valor se ignora).
- Pero 6 operaciones que respondían 200/201 ahora responden **410**: eso es un cambio **incompatible** y el contrato
  sube 1.0.0 → **1.1.0** declarándose «compatible» → R11-04.

### Ítem 8 — `ci_pasos.sh` · PASS
```text
$ git rev-parse HEAD  → ec2f89be
$ bash ci_pasos.sh   (de origin/claude/mvp-ejec7-importe-con-moneda; copia en evidencia/ci_pasos.sh.txt)
… 15 pasos, los 15 con exit=0 (generar_ddl sin diff, bóveda, seguridad, carriles, maqueta, criterios, narrativas +
catálogo de datos, pruebas web, flujos, k8s, Compose, Postman, catálogo de operaciones, inventario de endpoints,
límites de contratos) — árbol sin cambios después (`git status` solo muestra esta carpeta)
FALLOS: ninguno
```

### Ítem 9 — Palabras del reporte vs evidencia · FAIL parcial
| Afirmación de EJEC11 | Realidad reproducida |
|---|---|
| «Cambios de contrato (compatibles)», 1.1.0 | 410 en 6 operaciones vivas = incompatible (R11-04) |
| «`grupos` … solo lo muestra a su dueño» | Cierto en API; en base la foto no tiene RLS (R11-03) |
| «El organizador no tiene posición especial» (ADR-059 §1, Diseño) | Falso en el caso más común (todos sin historial): cobra primero (R11-01) |
| Test «rechaza el sorteo como modalidad» (`CU20Test`) | No rechaza nada: el valor se ignora (R11-11) |
| `CU69IniciarGrupo` javadoc: «la otra forma de llegar a CONFORMADO es la ultima firma» | Falso desde A6 (R11-12) |
| 13/13 CU-137, 21/21 CU20, transparencia 3/3 + 4/4, web 5/5, 2/2, 5/5, unit 5/5 + 6/6 | Reproducido idéntico (ítem 1) |
| H6.S1.M6 «Regresión de los dos módulos … BUILD SUCCESSFUL … spotless, jacoco y barrido en verde» y AVANCE 24/24 | **Evidencia vencida** (regla 30.4): el `CU20Test` se agregó DESPUÉS de esa corrida; sobre `ec2f89be` la misma orden da `BUILD FAILED` (R11-00). El REPORTE lo menciona en «No cubierto» pero igual cuenta H6.S1.M6 como HECHO |
| Peldaño TESTED, «No cubierto»: integración real y caída real no ejercitadas | Honesto; esta revisión cubrió la caída con el cliente real (ítem 5) |

## Hallazgos

### R11-00 · BLOQUEANTE · `:servicios:grupos:check` en rojo: `CU20Test.java` llega a 303 líneas
- Dónde: `servicios/grupos/src/test/java/bo/aportaya/grupos/CU20Test.java` (293 → 303 líneas con el test
  `naceConOrdenPorCalificacion`, `:235-243`); gate `BarridoTest > tamano-archivo` (límite 300).
- Reproducción: la regresión del ítem 1 (`evidencia/i1-regresion.txt`): `> Task :servicios:grupos:testBarrido FAILED`,
  `rc=1`. Todos los tests de comportamiento pasan; falla el gate estático, que es parte de `check` y del CI.
- Por qué importa: la rama no pasa su propio gate; el REPORTE declara `100 %` con una regresión anterior al último
  cambio (regla 30.4: evidencia vieja no se hereda para código nuevo).
- Corrección: mover `naceConOrdenPorCalificacion` a una clase propia (p. ej. `CU20ModalidadTest`) o partir `CU20Test`;
  re-correr la regresión completa con `--rerun-tasks` y pegar la salida; bajar H6.S1.M6 a A MEDIAS hasta entonces.

### R11-01 · ALTA · El organizador cobra primero en todo grupo nuevo sin historial (`DECISION_REQUIRED`)
- Dónde: `servicios/grupos/src/main/java/bo/aportaya/grupos/dominio/OrdenPorCalificacion.java:74-79` (desempate por
  `fechaIngreso` y `numero`) + `CreacionRepositorio` (el organizador entra al crear el grupo, antes que nadie, y ocupa
  el cupo 1).
- Reproducción: `borde1b` — 4 integrantes sin historial con la misma fecha → `[organizador, cupo2, cupo3, cupo4]`. Con
  fechas reales es igual o peor: el organizador siempre tiene la fecha de ingreso más antigua (entra al crear).
- Por qué importa: la regla dice «organizador sin posición especial» **y** «empate por fecha de ingreso». En el MVP, donde
  casi nadie tiene historial, las dos chocan y la implementación resolvió a favor del organizador. Que el organizador
  cobre el primer pozo es el patrón de fraude clásico de un pasanaku (91.5, RN-18). La ambigüedad A1 de EJEC11 registra
  el desempate pero **no** esta consecuencia (regla 00.1.7).
- Corrección: decisión de Pablo. Opciones: (a) excluir al organizador del desempate por fecha (va después de los
  integrantes con su mismo puntaje/sin historial); (b) desempatar sin historial por un valor no manipulable (p. ej. hash
  de grupo+cupo publicado); (c) confirmar explícitamente que se acepta. Agregar la prueba `borde1b` con la respuesta.

### R11-02 · ALTA · El puntaje de todos se pide a transparencia ANTES de autorizar a quien inicia
- Dónde: `CU69IniciarGrupo.java:99-102` y `aCalificar` (`:112-122`) no comprueban `esAdministrador`; la
  autorización (`:140`) recién corre dentro de la transacción, después de la llamada remota.
- Reproducción: `authzNoOrganizadorDisparaLaConsultaRemota` → `R11|authz-integrante-no-organizador-preguntas|1`,
  `R11|authz-mas-ajeno-total-preguntas|2`: un integrante y un usuario **ajeno al grupo** reciben AP-CU69-07, pero cada
  intento ya hizo que `grupos` trajera el puntaje exacto y los factores de los 4 titulares.
- Por qué importa: acceso a datos sensibles de terceros sin autorización previa (90.1.2/90.1.3, respuesta mínima
  90.1.8), amplificación (cualquiera con sesión puede martillar `transparencia` con hasta 60 ids por pedido de un grupo
  listo, y abrir su circuito para el organizador real), y contradice el patrón ya escrito en el mismo módulo
  (`IntegrantesDelGrupo.java:74-75`: «primero la pertenencia… quien no integra el grupo no llega a que se le pregunte a
  transparencia»). No hay filtración hacia quien llama.
- Corrección: en `aCalificar`, devolver `List.of()` si `!admision.esAdministrador(dsl, grupoId, ctx.usuarioId())`
  (la transacción vuelve a decidir con la fila tomada). Prueba: la de arriba con `vecesPreguntado()==0`.

### R11-03 · MEDIA · La foto con el puntaje exacto ajeno vive sin RLS (la fuente sí la tiene)
- Dónde: `sql/10_tablas/02_grupos_turnos/calificacion_turno.sql` (sin `ENABLE/FORCE ROW LEVEL SECURITY` ni política);
  `transparencia.puntaje_reputacion` tiene `pol_puntaje_reputacion_titular` FORCE.
- Reproducción: `evidencia/i3-quien-lee-la-foto.txt` (tabla de arriba).
- Por qué importa: 90.2.8 queda sostenido solo por el `WHERE participante_id = ?` de `OrdenDeCobro.java:48-54`; la
  copia baja el nivel de protección del dato respecto de su origen (defensa en profundidad perdida).
- Corrección: RLS FORCE en `calificacion_turno` con política titular-o-sistema/privilegiado como `participante`
  (y leer la foto con el contexto de la sesión, no de sistema), desde la fuente única del esquema.

### R11-04 · MEDIA · Contrato declarado «compatible 1.1.0» con 410 en operaciones vivas
- Dónde: `servicios/grupos/src/main/resources/openapi/grupos.yaml` (`version: 1.1.0`; `comprometerSorteo`,
  `revelarSorteo`, `solicitarPermuta`, 3 de subasta → `410 Retirada`); REPORTE «Cambios de contrato (compatibles)».
- Por qué importa: quitar el comportamiento de una operación es incompatible (98.1.3, 96.4.1); la app todavía tiene
  esas pantallas. La retirada es decisión de negocio (correcta), el **rótulo** no: sin fecha de retiro de las rutas ni
  versión mayor.
- Corrección: declarar el cambio como incompatible (2.0.0, o mantener 1.x con una sección «retiradas» y fecha de
  baja de las rutas), y coordinar con la app (regla 96.4.3) antes de desplegar.

### R11-05 · MEDIA · El traspaso ordinario mantiene el turno: el orden por calificación se puede comprar (A3 abierto)
- Dónde: CU-64 ordinario sigue vigente; registrado por EJEC11 como `DECISION_REQUIRED` (A3) — correcto registrarlo.
- Por qué se lista: hasta que se decida, quien sale con el turno 1 puede cederlo a alguien sin historial; contradice
  «mejor puntaje cobra primero» y «orden inamovible». Junto con A7 (grupos `CONFORMADO` sin sorteo **sin camino**:
  no pueden sortear —410— ni iniciar —no están ABIERTO—) son las dos decisiones que bloquean llamar «cerrado» al hito.
- Corrección: decisión de Pablo; mientras tanto, no desplegar en un entorno con grupos A7.

### R11-06 · BAJA · Un factor con más de 2 decimales da 500 dentro de la transacción (no AP-CU137-01)
- Dónde: `CalificacionesPorHttp.java:105-108` valida la escala del puntaje (`:111`) pero no la de cada `contribucion`;
  `CU137AsignarOrdenPorCalificacion.java:150` hace `setScale(2, UNNECESSARY)`.
- Reproducción: `factorConTresDecimalesDentroDeLaTransaccion` → `java.lang.ArithmeticException: Rounding necessary`,
  turnos 0 (se revierte, nada queda escrito, pero sale 500).
- Corrección: en el cliente, `contribucion.scale() > 2` → `Optional.empty()` (nivel inválido del contrato), con su prueba.

### R11-07 · BAJA · Participante con dos cupos: el detalle del grupo da 500
- Dónde: `OrdenDeCobro.java:48` (`fetchOne` por `participante_id`); la base no impide dos cupos por participante
  (no hay índice único en `cupo.participante_id`).
- Reproducción: `limiteParticipanteConDosCuposDetalle` → el inicio asigna 4 turnos (2 al mismo participante) y el
  detalle lanza `org.jooq.exception.TooManyRowsException`.
- Corrección: si el modelo admite varios cupos, `miCalificacion` por cupo (o la del menor turno); si no, índice único
  y regla en la fuente del esquema. Ningún flujo actual lo produce (por eso Baja).

### R11-08 · BAJA · El catálogo del rol dice lo contrario de lo que ahora hace
- Dónde: `sql/60_semillas/10-roles-y-permisos.sql:15` y `seeders/minimos/10-roles-y-permisos.json`: `SERVICIO_GRUPOS`
  «lee etapas de reputación … **nunca el puntaje**». Desde EJEC11 lee el puntaje exacto.
- Corrección: actualizar la descripción en la fuente del seed (97.4) y regenerar.

### R11-09 · BAJA (informativa, negocio) · Un 0.00 con historial cobra antes que alguien sin historial
- Reproducción: `borde5`. Es el literal de la regla («sin historial al final»), por eso no es defecto; se deja para
  que Pablo lo confirme sabiendo que la peor reputación conocida cobra antes que un recién llegado.

### R11-10 · NIT · Conflicto de fusión con EJEC-9 en `ReputacionRepositorio.java`
- Resolver conservando `componentesDe` (EJEC11) y `cerrarVigencia` (EJEC9); tras fusionar, correr
  `CalificacionesParaOrdenRepositorioTest` contra el esquema con `vigente_hasta` (sus semillas insertan puntajes).

### R11-11 · NIT · `CU20Test` «rechaza el sorteo como modalidad» no rechaza nada
- `servicios/grupos/src/test/java/bo/aportaya/grupos/CU20Test.java:236`: verifica que nace `POR_REPUTACION`; el
  contrato dice que el valor se ignora. Renombrar («ignora la modalidad pedida…») o probar con `SORTEO_ALEATORIO` en la
  entrada.

### R11-12 · NIT · Javadoc desactualizado tras A6
- `CU69IniciarGrupo.java:31-32` sigue diciendo que la última firma conforma el grupo.

### R11-13 · PREEXISTENTE · `turno.monto_estimado_cobro` sin moneda al lado
- 91.1.2. EJEC11 lo sigue escribiendo como lo hacía el sorteo; no lo introduce. Anotado para el trabajo de importe con
  moneda (EJEC7).

## No cubierto por esta revisión
- Stack completo (gateway, identidad emitiendo el token de servicio real, Kafka) y traza con `correlationId` cruzando
  `grupos`→`transparencia` (98.8.5): no levantado.
- 422 de `/inicio` a nivel HTTP con transparencia caída (solo nivel caso de uso + mapeo del manejador global).
- Apertura y cierre del circuito de `transparencia-calificaciones`.
- App y portal (otra sesión): no se compiló `apps/movil` contra el cliente Dart regenerado.
- Bitácora de LECTURA del puntaje ajeno en transparencia (90.2.7): no existe mecanismo de lectura auditada en la
  plataforma; no es regresión de EJEC11, pero esta es la primera ruta que entrega el puntaje exacto de terceros.
