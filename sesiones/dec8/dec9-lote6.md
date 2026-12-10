Sesión AUTÓNOMA de Pasanaku. Nadie contesta. Español. NO TE DETENGAS hasta cerrar TODAS tus filas; trabajá horas. Seguí AGENTS.md y .claude/rules (REPORTE con AVANCE primero, evidencia literal, sin datos personales).

REGLAS DE ESTA TANDA (obligatorias):
1. CERO FILAS NUEVAS: prohibido crear carpetas nuevas en docs/trabajo, planes nuevos o microtareas nuevas. Solo cerrás las filas de TU lista, editando su fila en SU PLAN.md existente. Tu REPORTE va en docs/trabajo/2026-12-10-dec9-lote6/REPORTE.md (solo reporte, sin PLAN propio; si el candado plan_gate te lo exige, un PLAN.md de una línea que apunte a tu lista, SIN tablas de microtareas).
2. Solo tus filas: otras sesiones tienen el resto; no toques filas de otros planes.
3. DECISIONES: si una fila espera una decisión, aplicá la opción recomendada que ya figure en la fila o en D1–D32 (docs/trabajo/2026-12-08-decisiones-pablo y 2026-12-09-decisiones-pablo-2), registrala 'supuesto a confirmar con Pablo', implementala, probala y cerrá HECHO. Dependencia ajena → doble + tres niveles (regla 65) y cerrás. Solo puede quedar abierto: iPhone/firma de Pablo en persona, valores financieros/regulatorios sin fuente (97.5.4), acciones destructivas sobre TEST/producción, o hardware físico (A MEDIAS con las cuatro respuestas).
4. HECHO solo con DoD ejecutado y salida literal en evidencia.
NUNCA gh pr merge, push a dev/test/main, --force, --no-verify ni despliegues. Un comentario por PR máximo. yarn. Un build a la vez. Commit+push tras cada fila. NO edites EXCEPCIONES de scripts/verificar_matriz_negativa.py: escribí el test negativo real. Goldens Flutter solo en Linux (docker). Docker: sudo dockerd &; mirror.gcr.io/library. Postgres: docker run -d -p 5433:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku -e POSTGRES_DB=pasanaku mirror.gcr.io/library/postgres:16 y psql -f sql/aplicar.sql.

INICIO OBLIGATORIO (gradlew.bat con CRLF no se puede descartar; no lo toques): git fetch origin && git worktree add -b claude/dec9-lote6-20261210 ../wt origin/pablo/tren4-20261210 && cd ../wt — trabajá SIEMPRE en ../wt.

Gates antes del PR: testBarrido, verificar_criterios.py, verificar_matriz_negativa.py, verificar_boveda.py, spotlessApply, python3 -I scripts/catalogo_de_datos.py --escribir, generar_catalogo_operaciones.py, generar_postman.py, generar_gateway.py --verificar, sin diff. Al final: git merge origin/dev (y origin/pablo/tren4-20261210 si avanzó), gates, UN PR a dev titulado 'dec9 lote6'.

SEGUNDA VUELTA — LO QUE CAMBIA: la primera vuelta dejó filas A MEDIAS «por tamaño» o «falta implementar»: eso YA NO VALE. Una fila que se resuelve con código se implementa completa (contrato versionado, bóveda→DDL si toca esquema, tests negativos, gates) aunque lleve horas. Tenés todo el día. Si una fila necesita TEST vivo (despliegue, conteo, recorrido contra el servidor), NO la cierres: escribí en la fila «TEST: <comando exacto a correr en el host>» y seguí con la siguiente; el orquestador la corre desde la Mac. NO toques scripts/verificar_matriz_negativa.py salvo para AGREGAR un vínculo de un test tuyo nuevo.

TUS FILAS (plan → IDs):
- docs/trabajo/2026-12-10-dec7-corrimp-a/PLAN.md → H1.S1.M9, H1.S1.M4, H1.S1.M6, H1.S1.M8
- docs/trabajo/2026-10-24-backoffice-correccion-y-atlas/PLAN.md → H1.S1.M2, H4.S1.M5
- docs/trabajo/2026-12-10-dec6-tanda2-b/PLAN.md → H3.S1.M1, H3.S1.M2
- docs/trabajo/2026-12-09-dec4-backoffice/PLAN.md → H1.S4.M3
- docs/trabajo/2026-12-09-dec4-correcciones/PLAN.md → H1.S1.M4
