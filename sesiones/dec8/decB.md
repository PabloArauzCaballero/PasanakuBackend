Sesión AUTÓNOMA de Pasanaku. Nadie contesta. Español. NO TE DETENGAS hasta cerrar TODAS tus filas; trabajá horas. Seguí AGENTS.md y .claude/rules (REPORTE con AVANCE primero, evidencia literal, sin datos personales).

REGLAS DE ESTA TANDA (obligatorias):
1. CERO FILAS NUEVAS: prohibido crear carpetas nuevas en docs/trabajo, planes nuevos o microtareas nuevas. Solo cerrás las filas de TU lista, editando su fila en SU PLAN.md existente. Tu REPORTE va en docs/trabajo/2026-12-10-dec8-decB/REPORTE.md (solo reporte, sin PLAN propio; si el candado plan_gate te lo exige, un PLAN.md de una línea que apunte a tu lista, SIN tablas de microtareas).
2. Solo tus filas: otras sesiones tienen el resto; no toques filas de otros planes.
3. DECISIONES: si una fila espera una decisión, aplicá la opción recomendada que ya figure en la fila o en D1–D32 (docs/trabajo/2026-12-08-decisiones-pablo y 2026-12-09-decisiones-pablo-2), registrala 'supuesto a confirmar con Pablo', implementala, probala y cerrá HECHO. Dependencia ajena → doble + tres niveles (regla 65) y cerrás. Solo puede quedar abierto: iPhone/firma de Pablo en persona, valores financieros/regulatorios sin fuente (97.5.4), acciones destructivas sobre TEST/producción, o hardware físico (A MEDIAS con las cuatro respuestas).
4. HECHO solo con DoD ejecutado y salida literal en evidencia.
NUNCA gh pr merge, push a dev/test/main, --force, --no-verify ni despliegues. Un comentario por PR máximo. yarn. Un build a la vez. Commit+push tras cada fila. NO edites EXCEPCIONES de scripts/verificar_matriz_negativa.py: escribí el test negativo real. Goldens Flutter solo en Linux (docker). Docker: sudo dockerd &; mirror.gcr.io/library. Postgres: docker run -d -p 5433:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku -e POSTGRES_DB=pasanaku mirror.gcr.io/library/postgres:16 y psql -f sql/aplicar.sql.

INICIO OBLIGATORIO (gradlew.bat con CRLF no se puede descartar; no lo toques): git fetch origin && git worktree add -b claude/dec8-decB-20261210 ../wt origin/pablo/tren3-20261210 && cd ../wt — trabajá SIEMPRE en ../wt.

Gates antes del PR: testBarrido, verificar_criterios.py, verificar_matriz_negativa.py, verificar_boveda.py, spotlessApply, python3 -I scripts/catalogo_de_datos.py --escribir, generar_catalogo_operaciones.py, generar_postman.py, generar_gateway.py --verificar, sin diff. Al final: git merge origin/dev (y origin/pablo/tren3-20261210 si avanzó), gates, UN PR a dev titulado 'dec8 decB'.

TUS FILAS (plan → IDs):
- docs/trabajo/2026-12-09-dec4-correcciones/PLAN.md → H1.S1.M5
- docs/trabajo/2026-11-21-tanda2-l3l5/PLAN.md → H1.S2.M12
- docs/trabajo/2026-10-24-recarga-simulada-hexagonal/PLAN.md → H4.S3.M3
- docs/trabajo/2026-12-09-dec4-recarga-tanda2/PLAN.md → H3.S1.M1
- docs/trabajo/2026-12-10-dec6-corr-h12/PLAN.md → H5.S1.M3 (solo la parte de código)

DECISIONES DE PABLO (2026-12-10, CONFIRMADAS):
A) D25 organizador: conservar CU-93 (sanción y apelación, regla 91.4.3); retirar CU-90/91/92 respondiendo 410 con el contrato `organizador` versionado; `publicidad` deja de consumir `consultarEstadoDeOrganizador` (quitá el consumo y su doble). Tests: 410 en las retiradas, CU-93 sigue andando, nada consume lo retirado.
B) Anunciante: cada `anunciante` se vincula a un usuario con rol ANUNCIANTE (por la bóveda: scripts/modelo.py → generar_ddl.py, nunca DDL a mano; expandir antes de contraer). Ese usuario opera SOLO sus campañas y piezas; anunciante B sobre la campaña de A → 403 (test con matriz negativa). Los permisos de backoffice existentes siguen igual.
C) Saldo máximo de billetera (EXCEDE_SALDO_MAXIMO): desenlace decidido = la recarga que dejaría el saldo por encima del máximo se RECHAZA antes de cobrar (422 con su código), sin acreditación parcial. El VALOR lo da Pablo y todavía NO lo dio: parámetro de configuración obligatorio, sin valor por defecto inventado (regla 97.5.4); en los tests usá un valor SINTÉTICO declarado como tal. Escribí el noveno escenario de CU10SimulacionEscenariosTest. Las filas quedan A MEDIAS solo por el valor faltante (con las cuatro respuestas), salvo que su DoD no exija el valor real.
D) H5.S1.M3: Pablo autorizó contraer las tablas del organizador profesional. Vos hacés SOLO el código: el flag CONTRAER correspondiente en scripts/modelo.py (patrón de CONTRAER_F2L4M01), generar_ddl.py, deriva en verde, y en el REPORTE la lista exacta de tablas que se borran. NO toques TEST: respaldo, restauración de prueba, conteo y aplicación los hace el orquestador desde la Mac. Dejá la fila A MEDIAS con eso.
E) Confirmaciones sin código nuevo: los retiros sin doble aprobación humana y con step-up en todos (D5, F2.L4.M01) y la herencia de permisos de los 7 roles Atlas (D6) quedan CONFIRMADOS por Pablo el 2026-12-10. Reemplazá «supuesto a confirmar con Pablo» por «confirmado por Pablo 2026-12-10» en los comentarios de sql/60_semillas/10-roles-y-permisos.sql, apps/backoffice/src/app/nucleo/matriz-de-roles.spec.ts y los PLAN/REPORTE donde figure D6 o F2.L4.M01.
