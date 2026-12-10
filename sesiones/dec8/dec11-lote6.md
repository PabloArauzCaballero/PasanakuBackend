Sesión AUTÓNOMA de Pasanaku. Nadie contesta. Español. NO TE DETENGAS hasta cerrar TODAS tus filas; trabajá horas. Seguí AGENTS.md y .claude/rules (REPORTE con AVANCE primero, evidencia literal, sin datos personales).

REGLAS DE ESTA TANDA (obligatorias):
1. CERO FILAS NUEVAS: prohibido crear carpetas nuevas en docs/trabajo, planes nuevos o microtareas nuevas. Solo cerrás las filas de TU lista, editando su fila en SU PLAN.md existente. Tu REPORTE va en docs/trabajo/2026-12-10-dec11-lote6/REPORTE.md (solo reporte, sin PLAN propio; si el candado plan_gate te lo exige, un PLAN.md de una línea que apunte a tu lista, SIN tablas de microtareas).
2. Solo tus filas: otras sesiones tienen el resto; no toques filas de otros planes.
3. DECISIONES: si una fila espera una decisión, aplicá la opción recomendada que ya figure en la fila o en D1–D32 (docs/trabajo/2026-12-08-decisiones-pablo y 2026-12-09-decisiones-pablo-2), registrala 'supuesto a confirmar con Pablo', implementala, probala y cerrá HECHO. Dependencia ajena → doble + tres niveles (regla 65) y cerrás. Solo puede quedar abierto: iPhone/firma de Pablo en persona, valores financieros/regulatorios sin fuente (97.5.4), acciones destructivas sobre TEST/producción, o hardware físico (A MEDIAS con las cuatro respuestas).
4. HECHO solo con DoD ejecutado y salida literal en evidencia.
NUNCA gh pr merge, push a dev/test/main, --force, --no-verify ni despliegues. Un comentario por PR máximo. yarn. Un build a la vez. Commit+push tras cada fila. NO edites EXCEPCIONES de scripts/verificar_matriz_negativa.py: escribí el test negativo real. Goldens Flutter solo en Linux (docker). Docker: sudo dockerd &; mirror.gcr.io/library. Postgres: docker run -d -p 5433:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku -e POSTGRES_DB=pasanaku mirror.gcr.io/library/postgres:16 y psql -f sql/aplicar.sql.

INICIO OBLIGATORIO (gradlew.bat con CRLF no se puede descartar; no lo toques): git fetch origin && git worktree add -b claude/dec11-lote6-20261210 ../wt origin/pablo/evidencia-test-20261210 && cd ../wt — trabajá SIEMPRE en ../wt.

Gates antes del PR: testBarrido, verificar_criterios.py, verificar_matriz_negativa.py, verificar_boveda.py, spotlessApply, python3 -I scripts/catalogo_de_datos.py --escribir, generar_catalogo_operaciones.py, generar_postman.py, generar_gateway.py --verificar, sin diff. Al final: git merge origin/dev (y origin/pablo/evidencia-test-20261210 si avanzó), gates, UN PR a dev titulado 'dec11 lote6'.

CUARTA VUELTA: estas filas ya pasaron por tres sesiones que las dejaron abiertas. Pablo pide 100 % HOY. Si la fila es código, se termina: no existe «A MEDIAS por tamaño», «no abordada», «cruza N servicios» ni «sin SDK» (Flutter: git clone --depth 1 -b 3.44.8 https://github.com/flutter/flutter ~/flutter y export PATH=~/flutter/bin:$PATH; goldens con --update-goldens en ese Linux). Si una fila es un ESPEJO de otra (su texto nombra otra fila «Hx.Sy.Mz» de otro plan) y la de origen queda HECHO, el espejo se cierra HECHO citando la de origen; en la nota NO escribas las palabras TODO / A MEDIAS / BLOQUEADO (el contador las lee). Abrí el PR apenas tengas la primera fila cerrada y seguí empujando a la misma rama.

LECCIONES DE HOY (obligatorias):
- «Sin cambio de estado», «no se abordó» y «exige pactos entre servicios» NO son un resultado: para eso se te lanza. El pacto se escribe (contratos/pactos), el otro lado se simula en tres niveles y se cierra. Si una ficha ya quedó cubierta por el código de hoy, citá archivo:línea y la prueba que la cubre, y cerrala.
- El único cliente entre servicios es bo.aportaya.plataforma.web.clientes.ClienteConCircuito; no crees copias. No toques servicios/organizador.
- Todo controlador nuevo con un colaborador nuevo rompe las pruebas web de OTRAS clases del mismo servicio: corré el webTest completo del servicio, no solo el tuyo.
- Si cambiás un OpenAPI: ./gradlew generateOpenApiClients --no-parallel y yarn workspace @aportaya/simulado build, y commiteá el resultado.
- DROP de columnas o tablas: declaralo en la bóveda y en CONTRAER_*, dejá «TEST: <comando>» y NO lo apliques. El resto de la fila se termina igual.
- La celda de estado EMPIEZA con HECHO o A MEDIAS (el contador la lee), y la nota va después.

TUS FILAS (plan → IDs):
- TEMA: las decisiones D33, D34 y D35 de Pablo (docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md, al final; leelas enteras). Implementá:
  (a) D34 destino: el recargo cobrado va al FONDO DEL GRUPO (cuenta y billetera del fondo de ESE grupo), o a quien esperó si el fondo no alcanzó; nunca a la empresa ni a la cuenta de sistema. Cambian `DestinoDelCobro` (nucleo-financiero) y `RecargoPorMora` (garantia, hoy acredita POZO_DEL_GRUPO). Evidencia 91.6 completa: asientos, idempotencia, cuadre, contra-asiento, redondeo.
  (b) D34 tope legal, en la BASE y desde la bóveda: política porcentual ≤ 3 % mensual, sin `DIARIO_COMPUESTO`, recargo total ≤ la cuota, con CHECK y prueba por cada uno; la misma cota al proponer TASA_DE_RECARGO (CU-132).
  (c) Hoy hay DOS cálculos de mora: `aportes` (RecargoDeLasVencidas/MoraPorVencimientoDiaria) y `garantia` (RecargoPorMoraAutomatico). Demostrá con una prueba que una cuota vencida no recibe dos recargos; si los recibe, dejá uno solo.
  (d) D35: `proveedor-desembolso-id`/`metodo-desembolso` = ACH_INTERBANCARIA con adaptador SIMULADO para dev y TEST (tres niveles: acreditado, demora/duplicado, rechazado), saga `entrega-automatica` encendible por configuración y encendida en TEST; con eso pasá a 410 las dos rutas manuales que quedaban y retirá el paso del backoffice. En producción sigue apagada y el proceso NO levanta sin proveedor real.
- docs/trabajo/2026-12-10-dec6-corr-h12/PLAN.md → H4.S1.M1 (las cuentas 9.x: si su retiro exige un código contable sin fuente, dejá dicho SOLO eso)
- docs/trabajo/2026-11-21-plan-correcciones/PLAN.md → H2.S1.M8
