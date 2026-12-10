> **AVANCE: 9 / 15 — 60,0 %.**

# Reporte — dec8 lote2 (rastro de lectura D9, cuatro ojos, entrega frontend)

- Fecha: 2026-12-10 · Plan: las 15 filas viven en sus planes de origen (lista abajo); este documento es solo reporte · Rama: `claude/dec8-lote2-20261210` (desde `origin/pablo/tren3-20261210`; `origin/dev` ya estaba contenido: 0 commits por traer)
- Peldaño de evidencia alcanzado: **backend D9 = `TESTED` con ROL REAL de base** (los tests de integración corren con `SET LOCAL ROLE svc_*` contra PostgreSQL real, sin ORM mockeado); **no `VERIFIED`**: no se ejercitó el camino HTTP de punta a punta con el stack levantado ni se rompió un servicio a propósito. **Frontend = `RUNS`/`TESTED`** (16 de 17 pasos de la entrega simulada), la aceptación en navegador sigue en rojo.
- Base de datos de trabajo: PostgreSQL 16 en contenedor local (`sql/aplicar.sql` aplicado dos veces, 0 errores). Datos 100 % sintéticos; sin datos de personas en ninguna salida pegada.

Filas (15): `dec7-backoffice` H1.S1.M2, H1.S1.M3, H1.S2.M1, H1.S2.M2, H1.S2.M3, H1.S2.M4, H2.S1.M1, H4.S1.M1 · `dec7-endurecimiento` H1.S1.M1, M2, M3 · `carril-a` H7.S5.M2 · `recorrido-real-local` H2.S2.M2 · `dec4-backoffice` H1.S4.M3 · `dec7-atlas-premium` H1.S1.M6.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| dec7-backoffice H1.S1.M2 | `identidad`: filas 1 (contacto en el grupo), 2 (búsqueda por teléfono), 10 (usuarios internos), 11 (recuperaciones) y 13 (medida) escriben 1 fila de rastro por persona, misma transacción, sin importes, falla cerrado sin origen | `./gradlew :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest` | PASS · 225 / 210 / 377, 0 fallas (`evidencia/lote2-final-por-servicio.txt`, dec7-backoffice) |
| dec7-backoffice H1.S1.M3 | 5, 6, 9 con rastro (dec7); **7 y 8 DESCARTADAS**: son datos de una persona jurídica (titular = razón social + NIT) y `usuario_afectado_id` es FK de una persona | lectura de `CU149CuentaDelNegocioDeSocio` (peldaño `DISCOVERED` para el descarte) | descarte declarado, supuesto a confirmar |
| dec7-backoffice H1.S2.M1 | `garantia` fila 16: `ConsultarRestriccion` deja 1 fila `HISTORIAL_PAGOS` sobre la persona consultada | `./gradlew :servicios:garantia:test :servicios:garantia:webTest :servicios:garantia:integrationTest` | PASS · 106 / 78 / 185 |
| dec7-backoffice H1.S2.M2 | `grupos` filas 17 y 18: cola de pendientes, bandeja, escaladas e historial dejan 1 fila por postulante (`RastroDeAdmisiones`); 29 declarada servicio a servicio; 23 descartada por D25 | `./gradlew :servicios:grupos:test :servicios:grupos:webTest :servicios:grupos:integrationTest` | PASS · 155 / 206 / 399 |
| dec7-backoffice H1.S2.M3 | `cumplimiento` fila 20 (ficha del caso) y 22 (bandeja y ficha de reclamos); 19, 21 y las listas de 20 declaradas sin dato de persona (lectura de código) | `./gradlew :servicios:cumplimiento:test :servicios:cumplimiento:webTest :servicios:cumplimiento:integrationTest` | PASS · 48 / 137 / 414 |
| dec7-backoffice H1.S2.M4 | `publicidad` 24 y 25, `auditoria` 27; 26, 28 y 30 declaradas | `./gradlew :servicios:publicidad:… :servicios:auditoria:…` (test, webTest, integrationTest) | PASS · publicidad 107 / 134 / 223 · auditoria 69 / 82 / 88 |
| dec7-backoffice H2.S1.M1 | Cuatro ojos del token en la diligencia PEP: ya estaba en la base (`c13fbcb27`, contrato 2.0.0). Verificado hoy: `CU02SegundaRevisionTest` 5/5 (mismo actor → 422 `AP-CU02-05`; la base rechaza dos firmas iguales) y `CumplimientoControllerWebTest` (cuerpo con `aprobadaPor` → 400) | incluido en la corrida de `cumplimiento` de arriba | PASS · 414 integración, 0 fallas |
| dec7-endurecimiento H1.S1.M2 | Humo del simulado en tres niveles (válido 201, límite 201/422, inválido 422/422/404) | `node packages/simulado/scripts/servidor-mock.mjs` + `curl` | PASS contra el SIMULADO · `evidencia/H1.S1.M2-humo-simulado-dec8.txt` (dec7-endurecimiento) |
| carril-a H7.S5.M2 | Inventario D9 de 30 filas cerrado: 21 con rastro (1–6, 9–18, 20, 22, 24, 25, 27), 3 descartadas (7, 8, 23), 6 declaradas (19, 21, 26, 28, 29, 30) | las seis corridas de servicio + `testBarrido` | PASS (ver evidencia y "Decisiones") |
| dec7-backoffice H4.S1.M1 | Gates, `origin/dev` contenido, generados sin diff, UN PR a `dev` | ver "Evidencia" | PASS — PR: ver el mensaje de cierre |

## A medias

### dec7-endurecimiento H1.S1.M1 — entrega simulada frontend
- Qué anda: 16 de 17 pasos PASS (`evidencia/entrega-frontend-dec8/RESUMEN.md`). `rutas-vs-contratos` pasó de FALLA a PASS: `scripts/verificar_rutas_frontend.py` ahora resuelve la `const base` local (eran 9 rutas `/{x}/…` que sí tenían contrato), ignora los ayudantes `.pruebas.ts`, expande la variable `decision` de `crearDecidirRecuperacion` y retira 3 «conocidas» que ya tienen contrato (163 rutas, 162 con contrato, 1 conocida).
- Qué no anda: `aceptacion-mock` 8 de 19 en rojo (F2 aceptar, F3 rechazar ×2, F4 límites ×5). En F2 el formulario `Resolver solicitud` vacío no muestra los errores por campo y la consola de B registra 401/404/422 del doble. `aceptacion.sh` llama a `powershell.exe` (no existe en Linux) y un puerto quedó ocupado.
- Qué falta exactamente: reproducir F2 solo con trace (clasificación provisional TEST_BUG/ENVIRONMENT, **sin reproducir en aislamiento**), alinear el doble con los endpoints actuales de admisión y reemplazar `powershell.exe` por un equivalente portable.
- Dónde quedó: `scripts/verificar_rutas_frontend.py` modificado y verde; el resto sin tocar. Compila.

### dec7-endurecimiento H1.S1.M3 — axe en web/backoffice
- Qué anda: `backoffice-a11y` y `web-a11y` PASS (axe sobre componentes).
- Qué no anda: la aceptación con axe estricto no llega a capturar en las 8 pruebas rojas; sin lector de pantalla ni teléfono.
- Qué falta: cerrar M1 y repetir con `AXE_ESTRICTO=1`; lector de pantalla/teléfono (hardware).
- Dónde quedó: sin cambios de código.

### dec4-backoffice H1.S4.M3 — E2E «Sistemas → Tráfico»
- Qué anda: `ArranqueConPrometheusRealTest` 3/3 contra Prometheus real (`prom/prometheus:v3.5.0`), incluida la caída.
- Qué no anda: la pantalla en navegador contra Prometheus real.
- Qué falta: stack local con `auditoria`, `identidad`, gateway y Prometheus, operador sintético con `TABLERO_SISTEMAS_VER` y la captura.
- Dónde quedó: sin cambios de código.

### recorrido-real-local H2.S2.M2 — recorrido por pantalla
- Qué anda: el entorno ya instala y compila el backoffice (corepack + yarn 4.18 + `generarClienteAngular`).
- Qué no anda: el barrido de rutas con parámetro, móvil/tablet/oscuro y mutaciones.
- Qué falta: cientos de capturas revisadas en 3 viewports y la corrida en TEST (Mac, orquestador).
- Dónde quedó: sin cambios de código.

### dec7-atlas-premium H1.S1.M6 — cuatro filas con dispositivo
- Qué anda: el doble de dec5/dec6 cubre el contrato.
- Qué no anda / falta: teléfono, AVD e iPhone físicos (hardware, lo hace Pablo).
- Dónde quedó: sin cambios.

## Pendiente

Ninguna fila de mi lista quedó sin empezar. Quedan abiertos solo los cinco ítems de «A medias» (tres por hardware/stack completo o TEST; dos —M1 y M3— por una corrida de aceptación en rojo cuya causa no se reprodujo aún).

## Evidencia

Todo en `docs/trabajo/2026-12-10-dec7-backoffice/evidencia/` salvo lo marcado:

- `lote2-final-por-servicio.txt` — las seis corridas completas (test / webTest / integrationTest por servicio) y `testBarrido`.
- `lote2-testBarrido.txt` — `testBarrido` rc=0 tras partir `CU68AceptarIngreso` (339 → 292 líneas) y `CU134GestionarMedida` (307 → 296) por el límite de 300 líneas.
- `lote2-gates-python.txt` — `verificar_criterios` rc=0, `verificar_matriz_negativa` rc=0 (277 con prueba, 12 huecos), `verificar_boveda` TODO OK, `verificar_rutas_frontend` TODO OK, `catalogo_de_datos --escribir`, `generar_catalogo_operaciones`, `generar_postman`, `generar_gateway --verificar` sin diff, `extraer_sql.py` sin diff, `spotlessApply` rc=0.
- `lote2-politica-sistema.txt` — `pg_policies` con `pol_registro_acceso_datos_sistema` (INSERT, `fn_seg_es_sistema()`) y segunda aplicación de `sql/aplicar.sql` con 0 errores. `lote2-deriva.txt` — `DERIVA: 0` (esquema `comun`).
- `lote2-identidad-final.txt`, `lote2-cumplimiento-completo.txt`, `lote2-publicidad-completo.txt`, `lote2-auditoria-completo.txt`, `lote2-grupos-completo.txt`, `lote2-garantia-completo.txt` — corridas intermedias.
- `docs/trabajo/2026-12-10-dec7-endurecimiento/evidencia/entrega-frontend-dec8/` y `H1.S1.M2-humo-simulado-dec8.txt`.

Cambio de esquema (regla 97.7): **qué cambió** — una política nueva `pol_registro_acceso_datos_sistema` (INSERT para `rol_aplicacion` con `fn_seg_es_sistema()`), escrita en la fuente `docs/Restricciones.md` y regenerada con `scripts/extraer_sql.py` (sin edición manual del `.sql`; una primera edición a mano se detectó y se revirtió: la salida regenerada es idéntica). Sin tablas ni columnas nuevas; sin seeds.

Seguridad (regla 90.6): *amenaza* — una lectura de datos de otra persona sin rastro, o un rastro fabricado. *Control* — `RastroDeLectura.registrar` (falla cerrado sin origen o justificación) en la misma transacción que la lectura; INSERT con contexto de sistema solo desde código de servicio (`Datos.comoSistema`, que ninguna petición puede pedir), sin SELECT/UPDATE/DELETE nuevos; sin importes ni contenido en la fila; `tipo_dato` del catálogo cerrado del CHECK. *Test* — cada fila con correcto / límite (propio, sin persona, sin representante) / inválido (sin origen: la lectura falla y no queda rastro a medias). *Resultado* — las salidas de arriba.

## No cubierto

- Camino HTTP de punta a punta con el stack levantado y un servicio caído a propósito (regla 98.8, puntos 4–5): no se ejerció. Los casos «sin origen» y el rol real se probaron a nivel de caso de uso y de base.
- `RastroDeLectura` va dentro de la transacción de la lectura, **salvo** `ExpedientesDeSocio.consultar` (fila 24), que escribe el rastro en una transacción propia ANTES de armar la vista porque `ver` llama a `nucleo` (regla 98.3). Si la vista falla después, queda una fila de más; no una de menos.
- Verificación de deriva con la herramienta de dec1 solo sobre el esquema `comun` (el cambio no toca tablas); no se corrió sobre los 17 esquemas.
- Lectura del rastro en sí: no hay pantalla ni endpoint nuevo para consultarlo en este trabajo.
- Los descartes (7, 8, 23) y las declaraciones (19, 21, 26, 28, 29, 30) se sostienen por lectura de código, no por una prueba.

## Desvíos del plan

- dec7-backoffice H2.S1.M1: la fila pedía contrato «1.x compatible»; la base ya trae el 2.0.0 **sin convivencia** (dec6). Se verificó lo que hay y se declara el desvío.
- Se tocó `scripts/verificar_rutas_frontend.py` (filas de endurecimiento M1): lo exigía el paso rojo `rutas-vs-contratos`.
- Se creó una clase de apoyo por servicio para respetar el límite de 300 líneas (`RastroDeAdmisiones`, `RastroDeMedida`) y se movió un test a `CU68LecturaDelPostulanteTest`.

## Riesgos residuales

- La política de sistema permite a cualquier código de servicio que entre en contexto de sistema insertar un rastro con cualquier consultor y afectado. Mitigación: el contexto lo fija solo el servicio; la tabla es append-only y no se puede leer ni editar con esa política. Hay que confirmarla con Pablo.
- `ConsultarRestriccion` escribe un rastro por cada consulta, también la del propio participante al postular: más volumen en `registro_acceso_datos` (la tabla es particionada por mes).
- Cada lectura de listas de varias personas escribe N filas: el costo crece con el tamaño de página (tope existente de cada listado).
- Un operador sin fila en `comun.usuario` (cuenta de servicio) que dispare estas lecturas rompería la FK del rastro y la lectura fallaría cerrado: hoy ninguna de las operaciones instrumentadas las llama así (verificado por lectura).

## Decisiones y ambigüedades

Todas **supuesto a confirmar con Pablo**:

1. Cada servicio escribe su rastro con su rol, una fila por persona listada, sin importes (opción recomendada ya vigente de dec7).
2. Política `pol_registro_acceso_datos_sistema` (INSERT con contexto de sistema) para lecturas con sesión de participante u organizador.
3. Filas 7 y 8 (socio comercial) descartadas por ser persona jurídica; si se quiere atribuir al administrador del socio, es una fila nueva.
4. Filas 19, 21, 26 sin dato de persona en la respuesta; 28, 29 y 30 corresponden al servicio llamador.
5. Fila 23 descartada por D25.
6. `tipo_dato`: se usó `FICHA_PARTICIPANTE` (o `TELEFONO` / `HISTORIAL_PAGOS`) del catálogo cerrado; ampliar el catálogo sería una decisión de modelo aparte.
