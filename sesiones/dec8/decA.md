Sesión AUTÓNOMA de Pasanaku. Nadie contesta. Español. NO TE DETENGAS hasta cerrar TODAS tus filas; trabajá horas. Seguí AGENTS.md y .claude/rules (REPORTE con AVANCE primero, evidencia literal, sin datos personales).

REGLAS DE ESTA TANDA (obligatorias):
1. CERO FILAS NUEVAS: prohibido crear carpetas nuevas en docs/trabajo, planes nuevos o microtareas nuevas. Solo cerrás las filas de TU lista, editando su fila en SU PLAN.md existente. Tu REPORTE va en docs/trabajo/2026-12-10-dec8-decA/REPORTE.md (solo reporte, sin PLAN propio; si el candado plan_gate te lo exige, un PLAN.md de una línea que apunte a tu lista, SIN tablas de microtareas).
2. Solo tus filas: otras sesiones tienen el resto; no toques filas de otros planes.
3. DECISIONES: si una fila espera una decisión, aplicá la opción recomendada que ya figure en la fila o en D1–D32 (docs/trabajo/2026-12-08-decisiones-pablo y 2026-12-09-decisiones-pablo-2), registrala 'supuesto a confirmar con Pablo', implementala, probala y cerrá HECHO. Dependencia ajena → doble + tres niveles (regla 65) y cerrás. Solo puede quedar abierto: iPhone/firma de Pablo en persona, valores financieros/regulatorios sin fuente (97.5.4), acciones destructivas sobre TEST/producción, o hardware físico (A MEDIAS con las cuatro respuestas).
4. HECHO solo con DoD ejecutado y salida literal en evidencia.
NUNCA gh pr merge, push a dev/test/main, --force, --no-verify ni despliegues. Un comentario por PR máximo. yarn. Un build a la vez. Commit+push tras cada fila. NO edites EXCEPCIONES de scripts/verificar_matriz_negativa.py: escribí el test negativo real. Goldens Flutter solo en Linux (docker). Docker: sudo dockerd &; mirror.gcr.io/library. Postgres: docker run -d -p 5433:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku -e POSTGRES_DB=pasanaku mirror.gcr.io/library/postgres:16 y psql -f sql/aplicar.sql.

INICIO OBLIGATORIO (gradlew.bat con CRLF no se puede descartar; no lo toques): git fetch origin && git worktree add -b claude/dec8-decA-20261210 ../wt origin/pablo/tren3-20261210 && cd ../wt — trabajá SIEMPRE en ../wt.

Gates antes del PR: testBarrido, verificar_criterios.py, verificar_matriz_negativa.py, verificar_boveda.py, spotlessApply, python3 -I scripts/catalogo_de_datos.py --escribir, generar_catalogo_operaciones.py, generar_postman.py, generar_gateway.py --verificar, sin diff. Al final: git merge origin/dev (y origin/pablo/tren3-20261210 si avanzó), gates, UN PR a dev titulado 'dec8 decA'.

TUS FILAS (plan → IDs):
- docs/trabajo/2026-11-21-tanda2-l2/PLAN.md → H1.S2.M7
- docs/trabajo/2026-12-09-dec3-tanda2-2/PLAN.md → H1.S1.M4
- docs/trabajo/2026-12-09-dec4-recarga-tanda2/PLAN.md → H2.S1.M1
- docs/trabajo/2026-12-10-dec5-tanda2/PLAN.md → H1.S1.M4 (la parte de disolución; si la fila también cubre anunciante o cuentas 9.x, coordiná por el texto: anunciante lo cierra decB)
- docs/trabajo/2026-12-10-dec7-tanda2-b/PLAN.md → H1.S1.M6

DECISIÓN DE PABLO (2026-12-10, CONFIRMADA, ya no es supuesto): cifras de disolución del CU-67:
(1) «recibido» = entrega neta (D23); (2) «aportado» = aportes cobrados y confirmados, SIN recargos ni cobertura del fondo (D24); (3) «masa» = suma desde el mayor (regla 91.1.5), nunca el saldo de la billetera; (4) prelación: cálculo simple aportado − recibido por cupo, sin prelación especial (si Contabilidad pide otra, se cambia después).
Implementalo en los tres productores (aportes, entregas, nucleo-financiero) con su pacto/contrato versionado aditivo, consumo en garantia/grupos donde hoy está el doble, tests de contrato productor y consumidor, test de duplicado e idempotencia, test con un dueño caído, y la evidencia de la regla 91.6 (asientos, cuadre, redondeo declarado: residuo asignado, nunca perdido). Registrá la decisión en docs/trabajo/2026-12-10-dec8-decA/REPORTE.md citando 'Pablo, 2026-12-10'.
