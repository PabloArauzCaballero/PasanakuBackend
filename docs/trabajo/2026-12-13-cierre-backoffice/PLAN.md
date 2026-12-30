# Plan — Continuación del backoffice de AportaYa

- Fecha: 2026-12-13. Predecesor: checkpoint de Claude del 2026-12-12.
- Resultado observable: integrar los 15 cambios pendientes, completar triple factor y migración visual, verificar los recorridos reales en TEST.
- Kill-test: un PR bloqueado, un recorrido pendiente o una prueba roja impiden declarar el cierre completo.
- Alcance: backoffice, identidad, servicios y configuración incluidos en los carriles L1–L14; reparaciones necesarias para su integración; evidencia y documentación.
- Fuera de alcance: cambios móviles y trabajo local previo de otras sesiones.
- Recursos: un proceso pesado local a la vez, un navegador y un worker. Skills leídas: github-pull-requests, agent-resource-control, authn-identity, angular-development.
- Hechos: dev remoto e22219bd2b; PR propio abierto como #955; #941–#954 abiertos. #946 falla en formato Java y accesibilidad del shell. Codex Cloud no ofrece entornos seleccionables.
- Ambigüedades: las decisiones abiertas del checkpoint se revisarán contra CATALOGO.md y el comportamiento real antes de modificar reglas de negocio.

## H1 — Integración revisable
CA: dados los cambios de Claude, al integrarlos conservan sus requisitos y pasan los gates.
DoD: CI verde del resultado integrado, sin conflictos ni pruebas omitidas.

### H1.S1 — Reunir y validar cambios
CA: cada cambio queda identificado y revisable en la rama de continuación.
DoD: diff, inventario de PR y resultados de gates registrados.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Abrir PR propio | PR de dos pasos hacia dev existente | GitHub devuelve URL #955 | HECHO |
| H1.S1.M2 | Integrar ramas según dependencias | Sin conflictos pendientes | git diff --check → sin errores; 15 ramas incorporadas | HECHO |
| H1.S1.M3 | Corregir bloqueos demostrados de CI | Gates del resultado pasan | CI del PR de integración | HECHO — S1 2026-12-25: #956 quedó contenido en #960; el HEAD c7b05dd0 de #960 dio 18 success + 2 skipped, 0 failure (run 49915618003) y #960 se mergeó en dev el 2026-12-25 (`../2026-12-25-s1-ci-filas/evidencia/960-check-runs.txt`, `../2026-12-25-s1-ci-filas/evidencia/cierre-backoffice.txt`). Los arreglos de CI están en `../2026-12-16-ci-verde-para-mergear/` |
| H1.S1.M4 | Actualizar tareas | Estados coinciden con GitHub | comparación tareas.json y PR | HECHO — S1 2026-12-25: `../2026-12-12-backoffice-aportaya/tareas.json` ya no dice «en revisión»: los 15 PR que cita (#941–#954, #956) están merged=true (15/15); las 2 filas PENDIENTE quedan con su destino (#961 a TEST, S3) (`../2026-12-25-s1-ci-filas/evidencia/cierre-backoffice.txt`) |

## H2 — Completar funcionalidades pendientes
CA: SUPER_ADMIN usa contraseña, correo y autenticador; módulos usan primitivas compartidas.
DoD: pruebas específicas y evidencia visual de recorridos.

### H2.S1 — Implementar pendientes tras integración
CA: requisitos de filas 28 y 30 cubiertos.
DoD: pruebas del backend y frontend afectado.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Completar triple factor | Tres factores exigidos por el servidor | pruebas de autenticación | HECHO — 2026-12-30: en `dev` (`TripleFactorSuperAdmin.java:39`; plan `2026-12-25-triple-factor` 6/6). TripleFactor unitarias 9 e integración 9, 0 fallas → `evidencia/H2-cierre-20261230.txt` |
| H2.S1.M2 | Migrar visuales por módulo | Primitivas compartidas en módulos del checkpoint | capturas inspeccionadas y pruebas UI | HECHO — 2026-12-30: en `dev` (#969; plan `2026-12-25-backoffice-visuales` 11/11). e2e visual 24/24 y capturas de tarifario, mensajería y catálogos miradas; contra dobles de la API → `evidencia/H2-cierre-20261230.txt` |
| H2.S1.M3 | Resolver pendientes pequeños | Guías enlazadas y código muerto retirado | regresión afectada | HECHO — 2026-12-30: entró con #969. Regresión del backoffice: `test:front` 388 archivos y `test:a11y` 59, en verde → `evidencia/H2-cierre-20261230.txt` |

## H3 — Verificar entrega real
CA: recorridos contra servicios reales y TEST demostrados.
DoD: evidencia reproducible, CI verde, PR integrados, reporte y push.

### H3.S1 — Cierre con evidencia
CA: estados de cierre reflejan verificaciones reales.
DoD: reporte versionado y resultados enlazados.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Verificar integración real | Alta y firma con correo/TOTP completadas | recorrido TEST con evidencia | BLOQUEADO — el código ya está en `test` (promociones #1233 a #1245); falta una persona con acceso: en TEST, dar de alta un SUPER_ADMIN, entrar con contraseña, código por correo y autenticador, y guardar la evidencia sin códigos. Lo hace el dueño. · SIMULACION-65: aceptado\|límite\|inválido cubiertos por `CU04TripleFactorTest` y `CU04TripleFactorRenovacionTest` contra base real (no equivale a TEST) |
| H3.S1.M2 | Entregar cambios | Commits remotos y reporte disponibles | GitHub y REPORTE.md | HECHO — commits en `dev` (#960, #969) y `REPORTE.md` versionado; filas H2 comprobadas el 2026-12-30 |

## Riesgos
- Los archivos generados se regeneran con los comandos del proyecto.
- Configuración de correo y secretos: comprobar presencia sin imprimir valores.
- Push local deshabilitado por historial reescrito: se trabajará únicamente sobre la historia actual de origin/dev, sin reactivar el remoto ni empujar ramas antiguas.

## Descubrimientos y decisiones de continuación
- PR de integración #956. Los merges son en la rama de continuación; todavía no se declaran fusionados a dev.
- Conflictos de contratos identidad: conservar las adiciones L2/L3 (2.5.0); triple factor aditivo en 2.6.0. Tarifas conserva las dos entradas y 5.2.0. Auditoría conserva plataforma y operaciones de catálogos.
- Se agregaron al alcance las correcciones de tokens CSS del resultado integrado, la aserción semántica del menú de usuario y el gate de catálogo de servicios que L7 dejó pendiente.
- Triple factor: campo opcional codigoCorreo en EntradaAutenticacion, obligatorio por servidor únicamente para una asignación vigente SUPER_ADMIN. Sin TOTP confirmado o correo verificado falla cerrado; el código de correo se consume antes de comprobar TOTP y no se emite sesión parcial. Debe verificarse con unitarios, integración real y UI.
- Build local falló por red del espejo Google de Maven, no por compilación. Configuración temporal externa al repo excluye ese espejo para esta Mac y conserva Maven Central. Un worker, heap 1536 MiB.

- Gates del CI detectaron documentación con 382 tablas frente a 384 reales, cuatro patrones de seguridad en pruebas nuevas de L3/L11/L12 y Postman desfasado. Se incorporan como reparaciones necesarias, sin desactivar comprobaciones.
- Guía: las seis explicaciones de identidad se trasladan a Ayuda (con fuentes intactas); enlaces antiguos caen en Resumen. Tutoriales obtiene un enlace configurable a la guía, solo configurado por el backoffice.
- Código muerto: se retira el step-up anterior de un solo paso; sus pruebas ahora ejercitan DesafioEnCurso conservando validaciones de atadura.
- PostgreSQL efímero propio en 127.0.0.1:5433 (puerto predeterminado del build; inicialmente 55438), 32 MiB de buffers y max_locks_per_transaction=1024 para aplicar las 384 tablas en una transacción. Se detendrá al cerrar. Docker no está iniciado.
- Regresión inicial: 1896/1921 pruebas pasan; faltaban contratos JSON y respuestas a desafíos nuevos en pruebas de cuentas de servicio. Se regeneran contratos y se atienden los desafíos esperados, sin omitir pruebas.

- Migración visual: CabeceraDeSeccion recibe idTitulo opcional para preservar aria-labelledby. Tarifario, bandeja de parámetros, grupos afectados, mensajería, reportes y guía pasan a esa primitiva; catálogos operativos ya usan CabeceraDePagina, SeccionClaveValor, Dialogo y controles compartidos. No se duplican esas piezas. Skill frontend-design-system leída.

- Tarifario: la decisión aceptada en CATALOGO.md exige duplicar la versión vigente. Se corrige el pendiente L9 copiando conceptos y reglas de precio exactamente al BORRADOR nuevo, con UUID nuevos y sin alterar cotizaciones/devengos históricos. CA: misma configuración monetaria y reglas; DoD: integración PostgreSQL que compara ambas versiones y sus identificadores.
- La matriz negativa incorpora las cuatro rutas nuevas de catálogos técnicos bajo la excepción existente de recursos comunes de empresa: CATALOGO_EDITAR y TABLERO_SISTEMAS_VER/AUDITORIA_LEER. Pruebas de 401/403 permanecen activas; no se sube ningún tope.
- FILAS_POR_VENTANA describe el límite técnico maxItems=2000 del contrato de plataforma; no es una cifra regulatoria.

- El CI detectó 12 escenarios de pruebas de L3/L9/L4 sin criterios en la bóveda: se registran en CU-136, CU-34 y CU-83, sin omitir pruebas ni desactivar el gate. verificar_criterios.py queda sin divergencias.
- Se extraen la credencial señuelo y la composición de eventos de CU-136 a piezas propias, conservando el comportamiento. Ambos organismos quedan en 291 líneas y testBarrido pasa.
- Se prepararon en Coolify TEST URL_BACKOFFICE, NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api, NOTIFICACIONES_DESPACHO_HABILITADO=true y el secreto HMAC (generado solo en servidor). Todavía no se desplegó.
- Pruebas browser: se actualizan selectores al origen explícito del código (correo/autenticador) y se agrega recorrido completo de triple factor con seis capturas.

- Se incluyen los dos pendientes de seguridad expresos del traspaso L2: tasa de `/sesion` y registro/límite de intentos en rotación TOTP. Misma política del ingreso, sin nuevos umbrales de negocio. DoD: generador 39/39; identidad 260 unitarios, 227 web y 9 integraciones PostgreSQL; incorporación al conjunto y CI final.
