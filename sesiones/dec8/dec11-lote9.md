Sesión AUTÓNOMA de Pasanaku. Nadie contesta. Español. NO TE DETENGAS hasta cerrar TODAS tus filas; trabajá horas. Seguí AGENTS.md y .claude/rules (REPORTE con AVANCE primero, evidencia literal, sin datos personales).

REGLAS DE ESTA TANDA (obligatorias):
1. CERO FILAS NUEVAS: prohibido crear carpetas nuevas en docs/trabajo, planes nuevos o microtareas nuevas. Solo cerrás las filas de TU lista, editando su fila en SU PLAN.md existente. Tu REPORTE va en docs/trabajo/2026-12-10-dec11-lote9/REPORTE.md (solo reporte, sin PLAN propio; si el candado plan_gate te lo exige, un PLAN.md de una línea que apunte a tu lista, SIN tablas de microtareas).
2. Solo tus filas: otras sesiones tienen el resto; no toques filas de otros planes.
3. DECISIONES: si una fila espera una decisión, aplicá la opción recomendada que ya figure en la fila o en D1–D32 (docs/trabajo/2026-12-08-decisiones-pablo y 2026-12-09-decisiones-pablo-2), registrala 'supuesto a confirmar con Pablo', implementala, probala y cerrá HECHO. Dependencia ajena → doble + tres niveles (regla 65) y cerrás. Solo puede quedar abierto: iPhone/firma de Pablo en persona, valores financieros/regulatorios sin fuente (97.5.4), acciones destructivas sobre TEST/producción, o hardware físico (A MEDIAS con las cuatro respuestas).
4. HECHO solo con DoD ejecutado y salida literal en evidencia.
NUNCA gh pr merge, push a dev/test/main, --force, --no-verify ni despliegues. Un comentario por PR máximo. yarn. Un build a la vez. Commit+push tras cada fila. NO edites EXCEPCIONES de scripts/verificar_matriz_negativa.py: escribí el test negativo real. Goldens Flutter solo en Linux (docker). Docker: sudo dockerd &; mirror.gcr.io/library. Postgres: docker run -d -p 5433:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku -e POSTGRES_DB=pasanaku mirror.gcr.io/library/postgres:16 y psql -f sql/aplicar.sql.

INICIO OBLIGATORIO (gradlew.bat con CRLF no se puede descartar; no lo toques): git fetch origin && git worktree add -b claude/dec11-lote9-20261210 ../wt origin/pablo/tren9-20261210 && cd ../wt — trabajá SIEMPRE en ../wt.

Gates antes del PR: testBarrido, verificar_criterios.py, verificar_matriz_negativa.py, verificar_boveda.py, spotlessApply, python3 -I scripts/catalogo_de_datos.py --escribir, generar_catalogo_operaciones.py, generar_postman.py, generar_gateway.py --verificar, sin diff. Al final: git merge origin/dev (y origin/pablo/tren9-20261210 si avanzó), gates, UN PR a dev titulado 'dec11 lote9'.

CUARTA VUELTA: estas filas ya pasaron por tres sesiones que las dejaron abiertas. Pablo pide 100 % HOY. Si la fila es código, se termina: no existe «A MEDIAS por tamaño», «no abordada», «cruza N servicios» ni «sin SDK» (Flutter: git clone --depth 1 -b 3.44.8 https://github.com/flutter/flutter ~/flutter y export PATH=~/flutter/bin:$PATH; goldens con --update-goldens en ese Linux). Si una fila es un ESPEJO de otra (su texto nombra otra fila «Hx.Sy.Mz» de otro plan) y la de origen queda HECHO, el espejo se cierra HECHO citando la de origen; en la nota NO escribas las palabras TODO / A MEDIAS / BLOQUEADO (el contador las lee). Abrí el PR apenas tengas la primera fila cerrada y seguí empujando a la misma rama.

LECCIONES DE HOY (obligatorias):
- «Sin cambio de estado», «no se abordó» y «exige pactos entre servicios» NO son un resultado: para eso se te lanza. El pacto se escribe (contratos/pactos), el otro lado se simula en tres niveles y se cierra. Si una ficha ya quedó cubierta por el código de hoy, citá archivo:línea y la prueba que la cubre, y cerrala.
- El único cliente entre servicios es bo.aportaya.plataforma.web.clientes.ClienteConCircuito; no crees copias. No toques servicios/organizador.
- Todo controlador nuevo con un colaborador nuevo rompe las pruebas web de OTRAS clases del mismo servicio: corré el webTest completo del servicio, no solo el tuyo.
- Si cambiás un OpenAPI: ./gradlew generateOpenApiClients --no-parallel y yarn workspace @aportaya/simulado build, y commiteá el resultado.
- DROP de columnas o tablas: declaralo en la bóveda y en CONTRAER_*, dejá «TEST: <comando>» y NO lo apliques. El resto de la fila se termina igual.
- La celda de estado EMPIEZA con HECHO o A MEDIAS (el contador la lee), y la nota va después.

TUS FILAS (plan → IDs):
- TEMA: el sistema ENTERO corriendo en tu contenedor, y lo que solo eso puede demostrar. La sesión dec3-alta-atlas ya levantó los 17 servicios con sus JAR (docs/trabajo/2026-12-09-dec3-alta-atlas/ensayo/ y despliegue/ensayos/ciclo_central_stack.sh): reusá eso (Postgres, Kafka, Redis, MinIO y Kong por docker con mirror.gcr.io, quay.io o equivalente; servicios con `java -jar` y -Xmx256m si falta memoria; si no entran todos juntos, levantá los que el recorrido necesita y declaralo). Es un sistema SIN mocks de backend.
- Corré `python3 scripts/ciclo_central_recorrido.py` completo. Si el guion quedó viejo (D25: sin contrato de organizador; ingreso solo por enlace; entrega automática con ACH simulado; comisión sin descuento), actualizalo. Todo defecto de producto que encuentres se ARREGLA con su prueba (para eso es la corrida) y se cuenta en el REPORTE.
- Con el stack arriba: conciliación de saldos contra el mayor (E-H12-02), pausa del piloto con pagos y cuotas en marcha, Prometheus real con tráfico y la pantalla «Sistemas → Tráfico» en el navegador (Chromium en /opt/pw-browsers, `apps/backoffice/playwright.test-vivo.config.ts` con BACKOFFICE_URL local), capturas 3 viewports × 2 temas MIRADAS, regresión contractual y visual, y `scripts/entrega_simulada.sh` en un clon limpio.
- docs/trabajo/2026-10-08-endurecimiento-integral/PLAN.md → H3.S1.M4, H12.S1.M2, H14.S1.M1, H14.S1.M4, H14.S1.M5, H16.S1.M2
- docs/trabajo/2026-10-16-tableros-por-rol/PLAN.md → H6.S3.M4
- docs/trabajo/2026-10-24-recarga-simulada-hexagonal/PLAN.md → H7.S2.M3
- docs/trabajo/2026-12-09-dec2-correcciones-resto/PLAN.md → H1.S1.M4
- docs/trabajo/2026-12-09-dec3-endurecimiento-2/PLAN.md → H2.S1.M2 · docs/trabajo/2026-12-09-dec4-endurecimiento/PLAN.md → H1.S1.M2 · docs/trabajo/2026-12-09-dec4-backoffice/PLAN.md → H1.S4.M3 (espejos)
