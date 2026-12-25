> **AVANCE: 4 / 9 — 44,4 %.** Actualizado por S1 el 2026-12-25: H1.S1.M3 y H1.S1.M4 HECHO (#960 verde y mergeado; tareas.json alineado); H2.S1.M1 movida a S2, H2.S1.M2–M3 a S3; H3.S1.M1 BLOQUEADA hasta la promoción a TEST. Ver [../2026-12-25-s1-ci-filas/REPORTE.md](../2026-12-25-s1-ci-filas/REPORTE.md).

# Reporte de continuación — AportaYa

## Completado
- Abierto el PR propio de Claude #955, borrador hacia dev.
- Reunidas las 15 ramas de Claude en el PR de integración #956, todavía borrador.
- Conflictos resueltos conservando contratos y regenerando catálogos, esquema y semillas desde sus fuentes.
- Corregidos tokens inexistentes del resultado integrado; `python3 scripts/verificar_frontend.py backoffice` dio `TODO OK`.
- Catálogo de servicios regenerado; ocho pruebas del generador pasan (evidencia versionada).
- Agregado el gate de catálogo de servicios requerido por L7.
- Dependencias Yarn instaladas con `--immutable` (sin modificación del lockfile).

## A medias
- Triple factor: compila y pasa 8 unitarios + 4 pruebas con PostgreSQL, persistencia de OTP y TOTP real (envío de correo con doble explícito). Falta recorrido real en TEST.
- Regresión del backoffice: 313 archivos y 1922 pruebas en verde, incluida accesibilidad. Evidencia versionada.
- Generación de clientes y formato Java: segundo intento exitoso con Maven Central y un worker; primer intento quedó bloqueado por red del espejo Google.
- CI de la integración en curso; todavía no se fusionó a dev ni se desplegó.

## Pendiente
- Compilar y probar el resultado integrado, corregir fallos y publicar evidencia.
- Completar migración visual; pendientes pequeños de guía y código muerto resueltos en código, falta regresión de estos cambios.
- Validar alta de usuario y firma por correo/TOTP contra identidad real en TEST.
- Verificar decisiones abiertas del checkpoint contra configuración y requisitos existentes.
- Actualizar estados finales y completar integración a dev respetando gates.

## Recursos y trazabilidad
- Worktree: `/private/tmp/aportaya-backoffice-continuacion`, rama `codex/backoffice-cierre-20261213`.
- No se modifica el push deshabilitado de ramas antiguas. La rama nueva parte de `origin/dev` actual y se sube por URL explícita.
- Un proceso pesado local a la vez, Gradle con un worker y heap de 1536 MiB.
- Skills leídas: github-pull-requests, agent-resource-control, authn-identity, angular-development.
- No se declara el trabajo completo mientras queden recorridos o gates sin ejecutar.

## Verificación adicional del 14 de diciembre
- Playwright: 75/75 recorridos pasan con un worker y sin reintentos (dobles de API, no TEST). Log preservado en evidencia/. Las capturas se publican como artifact backoffice-capturas del CI; la copia local permanece ignorada por Git.
- Narrativas de los dos catálogos operativos agregadas; catálogo regenerado, 448/448 tablas documentadas.
- CI detectó además CorreoPorGmailTest con 332 líneas; se separará el servidor HTTP de prueba conservando sus once escenarios. No se fusiona con gates rojos.
- Pendiente real: CI final, integración dev/test y recorrido contra servicios de TEST.

- CorreoPorGmailTest separado de su servidor HTTP sintético; los 112 unitarios de notificaciones y testBarrido pasan. Ningún Java modificado supera el límite de 300 líneas.
- Inspeccionadas las capturas de tarifario, mensajería móvil, catálogo tablet y grafo oscuro: contenido legible, controles accesibles y sin desborde horizontal de página.
- Se corrige la ubicación de las capturas: el gate sin_capturas exige artifacts de Actions, no archivos versionados.

## Gate de integración: aislamiento por columna
- El CI 49421306418 pasó formato/compilación, contratos, secretos/dependencias, base/semillas/permisos, bóveda, imagen y Trivy. Unitarios y webTest completos pasaron.
- integrationTest detectó que AislamientoEsquemaTest usaba SELECT 1 y rechazaba incluso el SELECT por columna permitido a auditoria por L13. Se cambia la aserción a SELECT * para seguir prohibiendo lectura general y se agrega un escenario explícito: id/codigo_publico permitidos, correo y escritura denegados con SQLSTATE 42501. No se omite ningún servicio ni se elimina el gate.
- TEST: scripts revisados de reconstrucción y registro instalados con copia previa del primero. Reinicio del contenedor Kafka conservando datos eliminó más de 8600 procesos zombi; identidad y HTTPS siguen respondiendo. Despliegue del cambio aún pendiente.

## Regresión del corte temporal de desembolsos
- El siguiente CI (49426726013) superó el aislamiento y encontró 23 fallos en entregas: el doble heredado reemplazaba exigir, pero las anulaciones usan exigirAtada; esa ruta quedó dependiendo del reloj real y falló al llegar el corte 2026-12-15T00:00:00Z.
- FirmaYaConfirmadaDePrueba declara y reemplaza ambas entradas únicamente para escenarios que parten de una firma ya confirmada. Las pruebas CU28AnulacionStepUpTest y demás verificaciones con JWT real conservan su validador real.
- Se añade una prueba del guard real: sin MFA admite justo antes del corte y rechaza en el instante exacto y después (AP-CU28-19). Los cuatro unitarios de TopeDeConvivenciaTest y testBarrido pasan. No se modifica el corte ni código de producción.
- integrationTest del CI usa --continue para recoger fallos de los demás módulos en una misma corrida; cualquier fallo sigue haciendo fallar el gate.

## Huecos de seguridad de L2
- `/sesion` incorpora el límite Redis por IP ya usado en rutas sensibles: protege también MFA y refresco. Tres configuraciones de Kong regeneradas; 39/39 pruebas del generador pasan.
- La rotación TOTP conserva cada intento en una transacción propia, serializa por usuario, aplica la misma ventana/política de bloqueo del ingreso y emite el evento de bloqueo en el outbox. Un rechazo exterior no borra el intento.
- La petición HTTP aporta IP y agente reales; la huella solo se registra si estaba en el contexto firmado. Las llamadas de pruebas sin HTTP usan metadatos explícitamente ausentes.
- Regresión local después de estos cambios: 260 unitarios, 227 web, 9 integraciones PostgreSQL dirigidas (rotación y triple factor), sin fallos ni omisiones. testBarrido, seguridad, criterios y catálogo de servicios pasan.
- Se publica este avance en el PR #960, que incluye todo el PR #956 y conserva sus commits, para dejar terminar la corrida completa de 36b769be59 con --continue y reunir sus resultados.

## Resultado de la corrida completa y fixtura de triple factor
- El frontend de 36b769be59 completa satisfactoriamente compilación, pruebas, accesibilidad y E2E del backoffice. La integración con --continue recorre todos los módulos y solo informa cuatro fallos, todos en la preparación de CU04TripleFactorTest.
- La base efímera crea el esquema sin semillas operativas; la prueba suponía que SUPER_ADMIN ya existía. Su preparación ahora inserta explícitamente ese rol GLOBAL de sistema si falta y reutiliza el existente si las semillas están cargadas. Se conserva el repositorio real, PostgreSQL y la comprobación de los tres factores; no cambia código de producción.
- Pendientes: validar esta corrección en CI, fusionar #960, promover a TEST y verificar los recorridos contra el despliegue real. No se declara entrega completa.
