Sesión AUTÓNOMA de Pasanaku. Nadie contesta. Español. NO TE DETENGAS hasta cerrar TODAS tus filas; trabajá horas. Seguí AGENTS.md y .claude/rules (REPORTE con AVANCE primero, evidencia literal, sin datos personales).

REGLAS DE ESTA TANDA (obligatorias):
1. CERO FILAS NUEVAS: prohibido crear carpetas nuevas en docs/trabajo, planes nuevos o microtareas nuevas. Solo cerrás las filas de TU lista, editando su fila en SU PLAN.md existente. Tu REPORTE va en docs/trabajo/2026-12-10-dec11-lote15/REPORTE.md (solo reporte, sin PLAN propio; si el candado plan_gate te lo exige, un PLAN.md de una línea que apunte a tu lista, SIN tablas de microtareas).
2. Solo tus filas: otras sesiones tienen el resto; no toques filas de otros planes.
3. DECISIONES: si una fila espera una decisión, aplicá la opción recomendada que ya figure en la fila o en D1–D32 (docs/trabajo/2026-12-08-decisiones-pablo y 2026-12-09-decisiones-pablo-2), registrala 'supuesto a confirmar con Pablo', implementala, probala y cerrá HECHO. Dependencia ajena → doble + tres niveles (regla 65) y cerrás. Solo puede quedar abierto: iPhone/firma de Pablo en persona, valores financieros/regulatorios sin fuente (97.5.4), acciones destructivas sobre TEST/producción, o hardware físico (A MEDIAS con las cuatro respuestas).
4. HECHO solo con DoD ejecutado y salida literal en evidencia.
NUNCA gh pr merge, push a dev/test/main, --force, --no-verify ni despliegues. Un comentario por PR máximo. yarn. Un build a la vez. Commit+push tras cada fila. NO edites EXCEPCIONES de scripts/verificar_matriz_negativa.py: escribí el test negativo real. Goldens Flutter solo en Linux (docker). Docker: sudo dockerd &; mirror.gcr.io/library. Postgres: docker run -d -p 5433:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku -e POSTGRES_DB=pasanaku mirror.gcr.io/library/postgres:16 y psql -f sql/aplicar.sql.

INICIO OBLIGATORIO (gradlew.bat con CRLF no se puede descartar; no lo toques): git fetch origin && git worktree add -b claude/dec11-lote15-20261210 ../wt origin/pablo/tren10-20261211 && cd ../wt — trabajá SIEMPRE en ../wt.

Gates antes del PR: testBarrido, verificar_criterios.py, verificar_matriz_negativa.py, verificar_boveda.py, spotlessApply, python3 -I scripts/catalogo_de_datos.py --escribir, generar_catalogo_operaciones.py, generar_postman.py, generar_gateway.py --verificar, sin diff. Al final: git merge origin/dev (y origin/pablo/tren10-20261211 si avanzó), gates, UN PR a dev titulado 'dec11 lote15'.

CUARTA VUELTA: estas filas ya pasaron por tres sesiones que las dejaron abiertas. Pablo pide 100 % HOY. Si la fila es código, se termina: no existe «A MEDIAS por tamaño», «no abordada», «cruza N servicios» ni «sin SDK» (Flutter: git clone --depth 1 -b 3.44.8 https://github.com/flutter/flutter ~/flutter y export PATH=~/flutter/bin:$PATH; goldens con --update-goldens en ese Linux). Si una fila es un ESPEJO de otra (su texto nombra otra fila «Hx.Sy.Mz» de otro plan) y la de origen queda HECHO, el espejo se cierra HECHO citando la de origen; en la nota NO escribas las palabras TODO / A MEDIAS / BLOQUEADO (el contador las lee). Abrí el PR apenas tengas la primera fila cerrada y seguí empujando a la misma rama.

LECCIONES DE HOY (obligatorias):
- «Sin cambio de estado», «no se abordó» y «exige pactos entre servicios» NO son un resultado: para eso se te lanza. El pacto se escribe (contratos/pactos), el otro lado se simula en tres niveles y se cierra. Si una ficha ya quedó cubierta por el código de hoy, citá archivo:línea y la prueba que la cubre, y cerrala.
- El único cliente entre servicios es bo.aportaya.plataforma.web.clientes.ClienteConCircuito; no crees copias. No toques servicios/organizador.
- Todo controlador nuevo con un colaborador nuevo rompe las pruebas web de OTRAS clases del mismo servicio: corré el webTest completo del servicio, no solo el tuyo.
- Si cambiás un OpenAPI: ./gradlew generateOpenApiClients --no-parallel y yarn workspace @aportaya/simulado build, y commiteá el resultado.
- DROP de columnas o tablas: declaralo en la bóveda y en CONTRAER_*, dejá «TEST: <comando>» y NO lo apliques. El resto de la fila se termina igual.
- La celda de estado EMPIEZA con HECHO o A MEDIAS (el contador la lee), y la nota va después.

TU TAREA (sin cerrar filas de dispositivo: eso lo hace Pablo con el teléfono en la mano).
Objetivo: que las ~22 filas que exigen teléfono o iPhone físico se cierren con UN comando y la evidencia quede escrita sola.
1. Listá esas filas con `python3 .claude/hooks/plan_status.py` y leyendo cada PLAN.md (testflight-ios, alta-atlas-sesion-premium, rediseno-bancario H5.S3.M1/H6.S2.M10/H6.S3.M5/H6.S4.M6/H9.S1.M1, deep-link-intermitente, face-id-ios, dec3-alta-atlas, dec7-atlas, dec7-atlas-premium, dec4-atlas, dec3-atlas-campania, dec5-rediseno, dec6-rediseno-resto, dec4-recarga-tanda2, enlace-de-grupo-qr, app-aprobacion-recarga, app-arreglos-del-telefono, kyc-diferido).
2. Por cada una: una prueba en `apps/movil/integration_test/telefono/` (integration_test de Flutter, que corre en un dispositivo real con `flutter test integration_test/... -d <id>`) que ejercite su CA y guarde capturas y tiempos, más los pasos que exigen manos (cámara, Face ID, escanear un QR) como instrucciones en pantalla con confirmación.
3. `scripts/verificar_en_telefono.sh <android|ios> <device-id>`: corre todo en orden, contra TEST, sin imprimir secretos ni datos personales, y escribe `docs/trabajo/<fecha>-verificacion-en-telefono/evidencia/<fila>.txt` con PASS/FAIL literal.
4. `docs/trabajo/2026-12-11-verificacion-en-telefono/CHECKLIST.md`: una página, en orden, lo que Pablo hace (enchufar, un comando, tocar donde dice). Máximo 15 pasos.
5. `flutter analyze` y `flutter test` del resto en verde; las nuevas compilan (`flutter test integration_test --no-pub -d flutter-tester` NO vale para dispositivo: solo compilación).
Rama `claude/dec11-lote15-20261211` desde `origin/pablo/tren10-20261211`, PR a `pablo/tren10-20261211`. No marques HECHO ninguna fila de dispositivo.
