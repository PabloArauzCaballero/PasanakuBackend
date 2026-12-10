Sesión AUTÓNOMA de Pasanaku. Nadie contesta. Español. NO TE DETENGAS hasta cerrar TODAS tus filas; trabajá horas. Seguí AGENTS.md y .claude/rules (REPORTE con AVANCE primero, evidencia literal, sin datos personales).

REGLAS DE ESTA TANDA (obligatorias):
1. CERO FILAS NUEVAS: prohibido crear carpetas nuevas en docs/trabajo, planes nuevos o microtareas nuevas. Solo cerrás las filas de TU lista, editando su fila en SU PLAN.md existente. Tu REPORTE va en docs/trabajo/2026-12-10-dec10-lote4/REPORTE.md (solo reporte, sin PLAN propio; si el candado plan_gate te lo exige, un PLAN.md de una línea que apunte a tu lista, SIN tablas de microtareas).
2. Solo tus filas: otras sesiones tienen el resto; no toques filas de otros planes.
3. DECISIONES: si una fila espera una decisión, aplicá la opción recomendada que ya figure en la fila o en D1–D32 (docs/trabajo/2026-12-08-decisiones-pablo y 2026-12-09-decisiones-pablo-2), registrala 'supuesto a confirmar con Pablo', implementala, probala y cerrá HECHO. Dependencia ajena → doble + tres niveles (regla 65) y cerrás. Solo puede quedar abierto: iPhone/firma de Pablo en persona, valores financieros/regulatorios sin fuente (97.5.4), acciones destructivas sobre TEST/producción, o hardware físico (A MEDIAS con las cuatro respuestas).
4. HECHO solo con DoD ejecutado y salida literal en evidencia.
NUNCA gh pr merge, push a dev/test/main, --force, --no-verify ni despliegues. Un comentario por PR máximo. yarn. Un build a la vez. Commit+push tras cada fila. NO edites EXCEPCIONES de scripts/verificar_matriz_negativa.py: escribí el test negativo real. Goldens Flutter solo en Linux (docker). Docker: sudo dockerd &; mirror.gcr.io/library. Postgres: docker run -d -p 5433:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku -e POSTGRES_DB=pasanaku mirror.gcr.io/library/postgres:16 y psql -f sql/aplicar.sql.

INICIO OBLIGATORIO (gradlew.bat con CRLF no se puede descartar; no lo toques): git fetch origin && git worktree add -b claude/dec10-lote4-20261210 ../wt origin/pablo/tren5-20261210 && cd ../wt — trabajá SIEMPRE en ../wt.

Gates antes del PR: testBarrido, verificar_criterios.py, verificar_matriz_negativa.py, verificar_boveda.py, spotlessApply, python3 -I scripts/catalogo_de_datos.py --escribir, generar_catalogo_operaciones.py, generar_postman.py, generar_gateway.py --verificar, sin diff. Al final: git merge origin/dev (y origin/pablo/tren5-20261210 si avanzó), gates, UN PR a dev titulado 'dec10 lote4'.

TERCERA VUELTA — ÚLTIMA: estas filas ya pasaron por dos sesiones que las dejaron abiertas. Pablo pide 100 % HOY. Si la fila es código, se termina: no existe «A MEDIAS por tamaño», «no abordada», «cruza N servicios» ni «sin SDK» (Flutter: git clone --depth 1 -b 3.44.8 https://github.com/flutter/flutter ~/flutter y export PATH=~/flutter/bin:$PATH; goldens con --update-goldens en ese Linux). Si una fila es un ESPEJO de otra (su texto nombra otra fila «Hx.Sy.Mz» de otro plan) y la de origen queda HECHO, el espejo se cierra HECHO citando la de origen; en la nota NO escribas las palabras TODO / A MEDIAS / BLOQUEADO (el contador las lee). Abrí el PR apenas tengas la primera fila cerrada y seguí empujando a la misma rama.

TUS FILAS (plan → IDs):
- TEMA: eliminaciones decididas. D25 (Pablo 2026-12-10, CONFIRMADO): se retira el organizador profesional y CU-90/91/92 (410), se conserva CU-93; el creador con KYC administra. D5/F2: se eliminan las aprobaciones ELIMINABLES y la cobertura vieja del fondo. La CONTRACCIÓN de tablas se declara en la fuente de verdad (bóveda → DDL, CONTRAER_*), con migración reversible y plan de backup; NO la apliques en TEST (eso lo hace el orquestador con backup ya verificado): dejá en la fila «TEST: <comando>». Retirar CU-90/91/92 de docs/CasosDeUso (D25). Contradicción D7 vs F2.L3.M10 (l3l5 H2.S1.M2): aplicá D7 (manda la decisión de Pablo) como supuesto registrado.
- docs/trabajo/2026-11-21-plan-correcciones/PLAN.md → H2.S1.M3, H2.S1.M5, H2.S1.M6, H2.S1.M8, H2.S1.M9
- docs/trabajo/2026-11-21-tanda2-l3l5/PLAN.md → H2.S1.M1, H2.S1.M2
- docs/trabajo/2026-12-09-dec2-organizador/PLAN.md → H2.S1.M2
- docs/trabajo/2026-12-10-dec6-corr-h12/PLAN.md → H1.S1.M2, H4.S1.M1
- docs/trabajo/2026-12-10-dec6-tanda2-a/PLAN.md → H1.S1.M9, H1.S1.M10
- docs/trabajo/2026-12-10-dec5-tanda2/PLAN.md → H1.S1.M5
- docs/trabajo/2026-12-09-dec3-correcciones-c/PLAN.md → H1.S1.M5
