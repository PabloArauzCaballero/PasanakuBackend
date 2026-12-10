Sesión AUTÓNOMA de Pasanaku. Nadie contesta. Español. NO TE DETENGAS hasta cerrar TODAS tus filas; trabajá horas. Seguí AGENTS.md y .claude/rules (REPORTE con AVANCE primero, evidencia literal, sin datos personales).

REGLAS DE ESTA TANDA (obligatorias):
1. CERO FILAS NUEVAS: prohibido crear carpetas nuevas en docs/trabajo, planes nuevos o microtareas nuevas. Solo cerrás las filas de TU lista, editando su fila en SU PLAN.md existente. Tu REPORTE va en docs/trabajo/2026-12-10-dec11-lote8/REPORTE.md (solo reporte, sin PLAN propio; si el candado plan_gate te lo exige, un PLAN.md de una línea que apunte a tu lista, SIN tablas de microtareas).
2. Solo tus filas: otras sesiones tienen el resto; no toques filas de otros planes.
3. DECISIONES: si una fila espera una decisión, aplicá la opción recomendada que ya figure en la fila o en D1–D32 (docs/trabajo/2026-12-08-decisiones-pablo y 2026-12-09-decisiones-pablo-2), registrala 'supuesto a confirmar con Pablo', implementala, probala y cerrá HECHO. Dependencia ajena → doble + tres niveles (regla 65) y cerrás. Solo puede quedar abierto: iPhone/firma de Pablo en persona, valores financieros/regulatorios sin fuente (97.5.4), acciones destructivas sobre TEST/producción, o hardware físico (A MEDIAS con las cuatro respuestas).
4. HECHO solo con DoD ejecutado y salida literal en evidencia.
NUNCA gh pr merge, push a dev/test/main, --force, --no-verify ni despliegues. Un comentario por PR máximo. yarn. Un build a la vez. Commit+push tras cada fila. NO edites EXCEPCIONES de scripts/verificar_matriz_negativa.py: escribí el test negativo real. Goldens Flutter solo en Linux (docker). Docker: sudo dockerd &; mirror.gcr.io/library. Postgres: docker run -d -p 5433:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku -e POSTGRES_DB=pasanaku mirror.gcr.io/library/postgres:16 y psql -f sql/aplicar.sql.

INICIO OBLIGATORIO (gradlew.bat con CRLF no se puede descartar; no lo toques): git fetch origin && git worktree add -b claude/dec11-lote8-20261210 ../wt origin/pablo/tren8-20261210 && cd ../wt — trabajá SIEMPRE en ../wt.

Gates antes del PR: testBarrido, verificar_criterios.py, verificar_matriz_negativa.py, verificar_boveda.py, spotlessApply, python3 -I scripts/catalogo_de_datos.py --escribir, generar_catalogo_operaciones.py, generar_postman.py, generar_gateway.py --verificar, sin diff. Al final: git merge origin/dev (y origin/pablo/tren8-20261210 si avanzó), gates, UN PR a dev titulado 'dec11 lote8'.

CUARTA VUELTA: estas filas ya pasaron por tres sesiones que las dejaron abiertas. Pablo pide 100 % HOY. Si la fila es código, se termina: no existe «A MEDIAS por tamaño», «no abordada», «cruza N servicios» ni «sin SDK» (Flutter: git clone --depth 1 -b 3.44.8 https://github.com/flutter/flutter ~/flutter y export PATH=~/flutter/bin:$PATH; goldens con --update-goldens en ese Linux). Si una fila es un ESPEJO de otra (su texto nombra otra fila «Hx.Sy.Mz» de otro plan) y la de origen queda HECHO, el espejo se cierra HECHO citando la de origen; en la nota NO escribas las palabras TODO / A MEDIAS / BLOQUEADO (el contador las lee). Abrí el PR apenas tengas la primera fila cerrada y seguí empujando a la misma rama.

LECCIONES DE HOY (obligatorias):
- «Sin cambio de estado», «no se abordó» y «exige pactos entre servicios» NO son un resultado: para eso se te lanza. El pacto se escribe (contratos/pactos), el otro lado se simula en tres niveles y se cierra. Si una ficha ya quedó cubierta por el código de hoy, citá archivo:línea y la prueba que la cubre, y cerrala.
- El único cliente entre servicios es bo.aportaya.plataforma.web.clientes.ClienteConCircuito; no crees copias. No toques servicios/organizador.
- Todo controlador nuevo con un colaborador nuevo rompe las pruebas web de OTRAS clases del mismo servicio: corré el webTest completo del servicio, no solo el tuyo.
- Si cambiás un OpenAPI: ./gradlew generateOpenApiClients --no-parallel y yarn workspace @aportaya/simulado build, y commiteá el resultado.
- DROP de columnas o tablas: declaralo en la bóveda y en CONTRAER_*, dejá «TEST: <comando>» y NO lo apliques. El resto de la fila se termina igual.
- La celda de estado EMPIEZA con HECHO o A MEDIAS (el contador la lee), y la nota va después.

TUS FILAS (plan → IDs): ninguna fila propia; es un DEFECTO de producto. Reporte en docs/trabajo/2026-12-10-dec11-lote8/REPORTE.md.

EL DEFECTO (verificado leyendo el código, demostralo vos con una prueba antes de arreglar): la app móvil manda en `factorMfa` de `POST /billetera/retiros` (apps/movil/lib/dominio/cu11_retirar_saldo.dart, pantalla_retirar.dart) el código de 6 dígitos que escribe la persona. `nucleo-financiero` (SegundoFactorStepUp) exige un JWT de step-up emitido por identidad, y desde F1.L4.M17 LIGADO al retiro (claim `ligadura`). Resultado: ningún retiro de la app pasa.

LO QUE HAY QUE HACER:
1. App: al confirmar el retiro, abrir `POST /sesiones/desafios` con proposito RETIRO y `ligadura` (cuenta, instrumento, monto con dos decimales, moneda BOB y LA MISMA Idempotency-Key con que se enviará el retiro); pedir el código después de abrirlo (SMS o TOTP según diga el desafío, con reenvío y vencimiento visibles); verificar en `POST /sesiones/desafios/{id}/verificacion`; y recién con la evidencia pedir el retiro. Si la persona cambia monto o destino, se abre otro desafío. El reintento por timeout reusa la misma clave y no pide otra evidencia si el retiro ya existe.
2. Estados: código equivocado, vencido, agotado, sin conexión a mitad, sin segundo factor inscripto (CTA para inscribirlo), doble toque. Textos en es-BO accionables. Widgets existentes (CampoOTP, Boton). Nunca el código ni la evidencia en logs.
3. Buscá TODOS los demás consumidores de step-up en apps/movil, apps/backoffice, apps/portal-socios y apps/web y comprobá que mandan evidencia y no el código crudo (cambio de cuenta destino, retiro del socio, aprobaciones): arreglá los que estén mal igual que este.
4. El simulador (packages/simulado) tiene que rechazar un código crudo en `factorMfa`, o el defecto vuelve a pasar inadvertido. Prueba de contrato app↔identidad↔nucleo con los pactos de contratos/pactos.
5. Pruebas: unidad, widget (los estados), goldens en Linux de la pantalla, y una integración del lado servidor que recorra desafío → verificación → retiro con la ligadura correcta (pasa), con otro monto (rechaza) y con el código crudo (rechaza).
6. Verificá además que `grupos` tiene declarada `GRUPOS_SERVICIO_CLAVE` en docker-compose.coolify.yml y en despliegue/TEST.md (F1.L4.M19 la exige para buscar por teléfono); si falta, agregala al generador sin valor por omisión y documentá cómo se carga.
