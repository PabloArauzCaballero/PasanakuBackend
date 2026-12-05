# Lotes de la Ola 2 — socios (KYB, portal, billetera, retiros, analítica)

- Fecha: 2026-12-05 · Orquestadora: sesión del PR «MKT Ola 2: contratos, modelo y CU (orquestadora)», rama
  `claude/marketplace-ola2-plan`.
- **Rama base de TODOS los lotes: `origin/claude/marketplace-ola2-plan`** (trae la Ola 1 orquestadora + el contrato de la
  Ola 2). Si ese PR ya está mergeado en `dev`, la base es `origin/dev`.
- Fuente de verdad: [PLAN.md](./PLAN.md) (H2 en microtareas) · [../DECISIONES.md](../DECISIONES.md) (D1–D16) ·
  [[ADR-065 Socios · saldo por socio, roles y portal]] · CU-143 … CU-150 en `docs/CasosDeUso/` · contratos:
  `publicidad.yaml` 1.4.0 (prefijo `/socios`), `nucleo-financiero.yaml` 1.10.0 (`/billeteras-de-socio`),
  `identidad.yaml` 1.3.0 (`/usuarios-de-socio`), `cumplimiento.yaml` 1.2.0 (`/cribados`).
- Hoy las 44 operaciones nuevas responden **501** con su `@Permiso` ya declarado (controladores transitorios
  `SociosController` + `RutasDelExpedienteDeSocio`, `BilleterasDeSocioController`, `UsuariosDeSocioController`,
  `CribadosController`) y una matriz web mínima (`*ControllerWebTest`) que cada lote **reemplaza** por la de su CU.

## Regla de reparto

1. **Lotes disjuntos en archivos** (regla 70.4.9, `CLAUDE.md`): cada lote toca **solo** su lista. Una ruta que termina
   en `/` es la carpeta entera y nada fuera de ella. Un archivo que no está en tu lista es de otro lote, de la Ola 1
   (`../LOTES-OLA-1.md`), de la Ola 3 (`../OLA-3/`) o de la orquestadora, aunque «sea una línea».
2. **Congelado para los cuatro lotes** (solo la orquestadora lo cambia, con PR propio): los cuatro `*.yaml` de
   contrato y todo `clientes/`, `docs/entidades/**`, `docs/Restricciones.md`, `docs/CasosDeUso/**`, `docs/Arquitectura/**`,
   `scripts/**` (salvo lo que diga la lista de L4), `sql/**` (salvo los de dev que diga la lista de L1),
   `infra/seeders/minimos/**`, `postman/**`, `despliegue/**`, `docker-compose.coolify.yml`, los `build.gradle.kts` de
   los servicios (salvo publicidad para L1), `servicios/auditoria/**`, `apps/backoffice/src/app/rutas/sistemas/**`
   (catálogo de operaciones generado), y **todos** los archivos de `../LOTES-OLA-1.md`.
3. **Si el contrato o el esquema no alcanzan**, no se edita fuera de la lista: se registra la brecha en el
   `REPORTE.md` del lote con el cambio exacto que haría falta y se sigue contra un **doble declarado en tres niveles**
   (correcto, límite, inválido; regla 65). La orquestadora lo agrega en un PR de contrato. Nunca DDL a mano.
4. **Dependencias entre lotes por contrato, no por código**: L1 llama a identidad, cumplimiento y nucleo-financiero;
   L2 llama a publicidad (`consultarRepresentacion`); L4 llama a todo. Cada uno programa contra el contrato con un doble
   en tres niveles hasta que el otro lote esté en TEST, y lo declara («verificado contra un doble», regla 65.4.1).
5. **Plan y reporte por lote**, nunca en el `PLAN.md` compartido ni en el de la Ola 2:
   `docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L<n>/PLAN.md`, `REPORTE.md` (AVANCE en la primera línea) y `evidencia/`.
6. Una rama y un PR a `dev` por lote, **sin merge** (lo hace la mergeadora tras la revisora ultra estricta).
7. **Numeración**: esta ola reservó CU-143…CU-150 y ADR-065. Si un lote necesita un ADR más, lo pide a la orquestadora.

## Resumen

| Lote | Qué cierra | Microtareas del PLAN de la Ola 2 | Rama sugerida | Depende de |
|---|---|---|---|---|
| L1 | publicidad: expediente KYB, documentos (MinIO), representante, cribado (cliente), decisión; importación de catálogo; usuarios del socio (lado publicidad); perfil; productos; ventas; analítica y sentimiento; reseñas y sugerencias del portal; `consultarRepresentacion`; `socioComercialId` en la retención | H2.S1.M1–M5, H2.S2.M1–M4, H2.S3.M4–M5, H2.S4.M1–M3, H2.S5.M4–M5, H2.S7.M1–M3 | `claude/mkt-ola2-L1-socios` | identidad, cumplimiento, nucleo (dobles) · organismo de respuesta de CU-141 (Ola 1 L2) |
| L2 | nucleo-financiero: cuenta `SOCIO_COMERCIAL`, `pagarAlAliado` por socio, billetera y movimientos, cuenta del negocio, retiro del socio sobre CU-11, bandera | H2.S5.M1–M3, H2.S6.M1–M5 | `claude/mkt-ola2-L2-billetera` | publicidad `consultarRepresentacion` (doble) |
| L3 | identidad (invitación y revocación del socio, aceptación con `INVITACION_SOCIO`) · cumplimiento (cribado de contrapartes) · backoffice (expedientes, documentos, cribado, decisión, cuenta del negocio, importación, «Enviar credenciales») | H2.S1.M6–M7, H2.S2.M5, H2.S3.M1–M3 | `claude/mkt-ola2-L3-identidad-cumplimiento-backoffice` | publicidad y nucleo por contrato (simulado) |
| L4 | `apps/portal-socios` completo (login por invitación, menú lateral fijo, perfil, usuarios, productos, importación, ventas, billetera, retiros con segundo factor, analítica, reseñas, sugerencias) | H2.S4.M4–M5, H2.S5.M6, H2.S6.M6, H2.S7.M4 | `claude/mkt-ola2-L4-portal-socios` | todo por contrato (simulado con ejemplos) hasta TEST |

No es de ningún lote (lo hace la orquestadora o la despachadora después): despliegue del portal en TEST (compose,
Coolify y Kong de un front nuevo, `scripts/generar_compose.py`) y la reclasificación contable del saldo histórico de
`OBLIGACION_ALIADOS` (decisión de contabilidad).

## Archivos por lote (lista exacta; el verificador de disjunción las lee de acá)

```archivos L1
servicios/publicidad/src/main/java/bo/aportaya/publicidad/web/SociosController.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/web/RutasDelExpedienteDeSocio.java
servicios/publicidad/src/main/java/bo/aportaya/publicidad/socios/
servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/BilleteraPorHttp.java
servicios/publicidad/src/main/resources/application.yml
servicios/publicidad/build.gradle.kts
servicios/publicidad/gradle.lockfile
gradle/libs.versions.toml
servicios/publicidad/src/test/java/bo/aportaya/publicidad/web/SociosControllerWebTest.java
servicios/publicidad/src/test/java/bo/aportaya/publicidad/socios/
infra/seeders/dev/28-socios-demo.json
infra/seeders/dev/manifiesto.json
sql/61_dev/28-socios-demo.sql
sql/61_dev/sembrar_dev.sql
packages/simulado/ejemplos/publicidad/descargarPlantillaDeCatalogo.json
packages/simulado/ejemplos/publicidad/listarMisSocios.json
packages/simulado/ejemplos/publicidad/abrirExpedienteDeSocio.json
packages/simulado/ejemplos/publicidad/listarExpedientesDeSocio.json
packages/simulado/ejemplos/publicidad/verExpedienteDeSocio.json
packages/simulado/ejemplos/publicidad/subirDocumentoDeSocio.json
packages/simulado/ejemplos/publicidad/designarRepresentanteLegal.json
packages/simulado/ejemplos/publicidad/solicitarCribadoDeSocio.json
packages/simulado/ejemplos/publicidad/resolverExpedienteDeSocio.json
packages/simulado/ejemplos/publicidad/cargarImportacionDeCatalogo.json
packages/simulado/ejemplos/publicidad/verImportacionDeCatalogo.json
packages/simulado/ejemplos/publicidad/confirmarImportacionDeCatalogo.json
packages/simulado/ejemplos/publicidad/descartarImportacionDeCatalogo.json
packages/simulado/ejemplos/publicidad/verPerfilDelPortal.json
packages/simulado/ejemplos/publicidad/editarPerfilDelSocio.json
packages/simulado/ejemplos/publicidad/listarUsuariosDelSocio.json
packages/simulado/ejemplos/publicidad/invitarUsuarioDelSocio.json
packages/simulado/ejemplos/publicidad/cambiarRolDeUsuarioDelSocio.json
packages/simulado/ejemplos/publicidad/revocarUsuarioDelSocio.json
packages/simulado/ejemplos/publicidad/listarProductosDelSocio.json
packages/simulado/ejemplos/publicidad/crearProductoDelSocio.json
packages/simulado/ejemplos/publicidad/editarProductoDelSocio.json
packages/simulado/ejemplos/publicidad/subirImagenDeProducto.json
packages/simulado/ejemplos/publicidad/cambiarEstadoDeProducto.json
packages/simulado/ejemplos/publicidad/listarVentasDelSocio.json
packages/simulado/ejemplos/publicidad/verAnaliticaDelSocio.json
packages/simulado/ejemplos/publicidad/listarResenasDelPortal.json
packages/simulado/ejemplos/publicidad/responderResenaDesdeElPortal.json
packages/simulado/ejemplos/publicidad/listarSugerenciasDelPortal.json
packages/simulado/ejemplos/publicidad/consultarRepresentacion.json
docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L1/
```

```archivos L2
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/web/BilleterasDeSocioController.java
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/socios/
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/CU13PagarAlAliado.java
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/CU13RetenerSaldo.java
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/CuerpoDeRetencion.java
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/SolicitudDeRetiro.java
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/infraestructura/RetencionRepositorio.java
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/infraestructura/CuentaBilleteraRepositorio.java
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/web/MapeoDeBilletera.java
servicios/nucleo-financiero/src/main/resources/application.yml
servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/infraestructura/GuardiaDeRetirosDeSocio.java
servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/infraestructura/GuardiaDeRetirosDeSocioTest.java
servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/web/BilleterasDeSocioControllerWebTest.java
servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/
packages/simulado/ejemplos/nucleo-financiero/consultarBilleteraDeSocio.json
packages/simulado/ejemplos/nucleo-financiero/listarMovimientosDeSocio.json
packages/simulado/ejemplos/nucleo-financiero/consultarCuentaBancariaDeSocio.json
packages/simulado/ejemplos/nucleo-financiero/registrarCuentaBancariaDeSocio.json
packages/simulado/ejemplos/nucleo-financiero/verificarCuentaBancariaDeSocio.json
packages/simulado/ejemplos/nucleo-financiero/solicitarRetiroDeSocio.json
packages/simulado/ejemplos/nucleo-financiero/listarRetirosDeSocio.json
docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L2/
```

```archivos L3
servicios/identidad/src/main/java/bo/aportaya/identidad/web/UsuariosDeSocioController.java
servicios/identidad/src/main/java/bo/aportaya/identidad/socios/
servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/EmisorDeInvitaciones.java
servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/InvitacionesDeCuenta.java
servicios/identidad/src/main/java/bo/aportaya/identidad/dominio/AlcanceDeCuenta.java
servicios/identidad/src/main/resources/application.yml
servicios/identidad/src/test/java/bo/aportaya/identidad/web/UsuariosDeSocioControllerWebTest.java
servicios/identidad/src/test/java/bo/aportaya/identidad/socios/
servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/web/CribadosController.java
servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/cribados/
servicios/cumplimiento/src/main/resources/application.yml
servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/web/CribadosControllerWebTest.java
servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/cribados/
apps/backoffice/src/app/rutas/publicidad/socios/
apps/backoffice/src/app/rutas/publicidad/publicidad.routes.ts
apps/backoffice/src/app/rutas/publicidad/publicidad.routes.spec.ts
apps/backoffice/src/app/nucleo/menu.ts
apps/backoffice/e2e/socios/
packages/simulado/ejemplos/identidad/invitarUsuarioDeSocio.json
packages/simulado/ejemplos/identidad/revocarAccesoDeSocio.json
packages/simulado/ejemplos/cumplimiento/cribarContraparte.json
packages/simulado/ejemplos/cumplimiento/consultarCribado.json
packages/simulado/ejemplos/cumplimiento/resolverCribado.json
docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L3/
```

```archivos L4
apps/portal-socios/
yarn.lock
.github/workflows/ci.yml
scripts/verificar_frontend.py
scripts/verificar_rutas_frontend.py
docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L4/
```

Notas de la lista:
- `.../publicidad/socios/`, `.../nucleofinanciero/socios/`, `.../identidad/socios/` y `.../cumplimiento/cribados/` son
  **subpaquetes nuevos** (aplicación, dominio e infraestructura del lote adentro, con el patrón nativo del servicio:
  un caso de uso por clase `CU<NN>…`, la transacción en el organismo, repositorios jOOQ). Así los lotes no comparten
  archivos con los de la Ola 1, que crean en los paquetes existentes. `verificar_criterios.py` encuentra la clase
  `CU<NN>` y las pruebas por su nombre en cualquier subpaquete.
- L1 es el **único** que toca `gradle/libs.versions.toml` y su lockfile (librería de lectura de XLSX: justificarla
  antes de agregarla, regla 90.4.2, con versión verificada contra su documentación). L4 es el **único** que toca
  `yarn.lock` y `.github/workflows/ci.yml`.
- `apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json` lo regenera
  `generar_catalogo_operaciones.py` desde los contratos: **ningún** lote lo toca.

---

## L1 — publicidad: expediente KYB, catálogo, usuarios, perfil, productos, ventas, analítica

**Microtareas:** H2.S1.M1–M5, H2.S2.M1–M4, H2.S3.M4–M5, H2.S4.M1–M3, H2.S5.M4–M5, H2.S7.M1–M3 (CU-143, CU-144,
CU-145 lado publicidad, CU-146, CU-147, CU-148 ventas, CU-150).

**CA:**
- Expediente: NIT repetido → 409 `AP-CU143-01`; misma clave → mismo expediente; PDF con contenido de imagen o al revés →
  422 `AP-CU143-03`; > 10 MB → 413; representante sin KYC → 409 `AP-CU143-04`; dependencia caída → 503 `AP-CU143-08` sin
  efecto; aprobar sin cribado limpio, sin KYC, sin documentos obligatorios o sin cuenta verificada → 409
  `AP-CU143-05` con `detalle.faltantes`; quien abrió aprueba → 403 `AP-CU143-06`; aprobado → socio `ACTIVO` en la
  misma transacción (R-PUB-12 lo vuelve a exigir en la base).
- Catálogo: precio `12,5` → error en (fila, `precio`, `FORMATO`); confirmar con errores → 409 `AP-CU144-02`; dos
  confirmaciones simultáneas → una sola creación; nada se crea antes de confirmar.
- Usuarios: el primer ADMIN solo con socio `ACTIVO` y ≥ 1 publicación (409 `AP-CU145-02`); VENTAS invita → 403
  `AP-CU145-03`; último ADMIN → 409 `AP-CU145-04`; identidad caída → 503 `AP-CU145-05` sin vínculo a medias.
- Perfil: un campo protegido → 422 `AP-CU146-01` con el campo en `detalle`; desconocido → 400.
- Productos: publicar sin pieza aprobada → 409 `AP-CU147-02`; carrera pausar/retirar → una gana y la otra 409
  `AP-CU147-01`; ATENCIÓN → 403 `AP-CU147-04`; precio `BigDecimal`, nunca `double`.
- Analítica: agregados = reseñas `PUBLICADA` del rango; «no me gustó, llegó tarde» → negativa; rango > 366 días →
  400 `AP-CU150-01`; VENTAS responde → 403 `AP-CU150-02`.
- BOLA en todo `/socios/{socioId}/…`: quien no representa al socio → 404, nunca 403.
- `consultarRepresentacion`: solo `SERVICIO_NUCLEO_FINANCIERO`; sin vínculo con rol → 404.
- `BilleteraPorHttp` manda `socioComercialId` al retener una compra nueva.

**DoD:**
```bash
python3 scripts/generar_ddl.py && git diff --exit-code -- sql/ ':!sql/61_dev'   # sin deriva (no se toca el esquema)
nohup dockerd & ; docker run -d --rm --name pg-l1 --network host -e POSTGRES_DB=pasanaku -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku mirror.gcr.io/library/postgres:16
(cd sql && PGPASSWORD=pasanaku psql -h 127.0.0.1 -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f aplicar.sql)   # EXIT=0
docker tag mirror.gcr.io/library/postgres:16 postgres:16
export BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku TESTCONTAINERS_RYUK_DISABLED=true
./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest :servicios:publicidad:testBarrido --no-daemon
python3 scripts/verificar_pruebas_web.py && python3 scripts/verificar_criterios.py --servicio publicidad && python3 -I scripts/verificar_boveda.py
python3 scripts/generar_semillas.py && git status --short -- sql/ infra/   # solo los archivos de dev 28 de tu lista
grep -rn "Desembolso\|SolicitudDeRetiro\|retiro" servicios/publicidad/src/main/java   # publicidad no ordena pagos (ADR-057/065): vacío
Concurrencia: dos confirmarImportacionDeCatalogo en paralelo → una crea (pegar salida)
```

### Prompt L1 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L1 de la Ola 2 del marketplace de AportaYa (socios). Repo PasanakuBackend.
Seguí AGENTS.md y TODAS las reglas de .claude/rules (00, 10, 20 plan, 30 evidencia, 40 reporte, 60, 65, 70, 80, 90, 91, 96, 97, 98).

1. git fetch; creá la rama claude/mkt-ola2-L1-socios desde origin/claude/marketplace-ola2-plan (o desde origin/dev si el
   PR de la orquestadora de la Ola 2 ya se mergeó). Leé primero, completos:
   docs/trabajo/2026-12-05-marketplace-socios/{DECISIONES,PLAN}.md, OLA-2/{PLAN,LOTES-OLA-2}.md,
   docs/Arquitectura/ADR-065*, ADR-057*, ADR-034*, docs/CasosDeUso/CU-143 … CU-147 y CU-150 (y CU-148 para ventas),
   CU-141 (responder la reseña), servicios/publicidad/src/main/resources/openapi/publicidad.yaml 1.4.0 (prefijo /socios,
   CONGELADO), docs/Restricciones.md §R-PUB-12/13/14, docs/entidades/14_publicidad_campanas.md §Socios.
2. Escribí tu plan en docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L1/PLAN.md (hitos → subtareas → microtareas con CA
   y DoD; cerrás H2.S1.M1–M5, H2.S2.M1–M4, H2.S3.M4–M5, H2.S4.M1–M3, H2.S5.M4–M5, H2.S7.M1–M3 del PLAN de la Ola 2). No
   edites los PLAN compartidos.
3. SOLO podés tocar los archivos de la lista «archivos L1» de OLA-2/LOTES-OLA-2.md. Todo lo demás está congelado, es de otro
   lote o de la Ola 1 (sus archivos están en LOTES-OLA-1.md: no toques PublicidadController, RutasDeLaTienda,
   RutasDeResenasYSugerencias ni RutasDeComprasAAliados). El código nuevo va en el subpaquete
   bo.aportaya.publicidad.socios (aplicacion/dominio/infraestructura adentro) con el patrón nativo de publicidad
   (CU139ComprarAAliado: organismo con la transacción; repositorios jOOQ; clientes HTTP con timeout y circuit breaker
   como OrganizadorPorHttp). Si te falta algo del contrato o del esquema, registralo como brecha con el cambio exacto y
   seguí contra un doble declarado en tres niveles (regla 65). Nunca DDL a mano.
4. Implementá, reemplazando los 501 de SociosController y RutasDelExpedienteDeSocio (conservá cada @Permiso y
   @PermisoAlternativo):
   - CU-143: expediente, documentos al AlmacenDeArchivos (plataforma/comun-archivos, ADR-034; tipo REAL por los primeros
     bytes, nunca la extensión), representante con identidad consultarNivelKyc, cribado con cumplimiento cribarContraparte
     (consumidor idempotente de cumplimiento.cribado_resuelto por message_id), cuenta del negocio con nucleo
     consultarCuentaBancariaDeSocio (token SERVICIO_PUBLICIDAD), decisión con cuatro ojos y faltantes. Documentos
     obligatorios = configuración aportaya.socios.kyb.documentos-obligatorios (A2-1). Lectura de documento auditada (90.2.7).
   - CU-144: plantilla CSV/XLSX, lector, validador por celda (códigos de ErrorDeCelda), vista previa paginada,
     confirmación idempotente con precondición en la escritura (R-PUB-14), piezas EN_REVISION (CU-112 las modera).
   - CU-145 (lado publicidad): invitar (precondición A2-3; llama a identidad invitarUsuarioDeSocio con la MISMA clave),
     listar, cambiar rol, revocar (identidad revocarAccesoDeSocio al último vínculo), listarMisSocios,
     consultarRepresentacion (solo SERVICIO_NUCLEO_FINANCIERO). «Queda al menos un ADMIN» como precondición en la
     escritura, no un if previo.
   - CU-146: lista blanca; los protegidos se detectan ANTES de la validación genérica → 422 AP-CU146-01 con el campo.
   - CU-147: alta uno a uno, imagen, edición (contenido → pieza a moderación; precio no), transiciones con
     UPDATE … WHERE estado = … (dos simultáneas: gana una).
   - CU-148 (ventas): listarVentasDelSocio, una fila por compra, comprador como nombre de pila e inicial, SIN totales
     (los importes agregados son de nucleo, regla 91.1.5). BilleteraPorHttp: socioComercialId en la retención de CU-139.
   - CU-150: MotorDeSentimiento (normaliza como publicidad.normalizar_busqueda, términos de termino_sentimiento con peso,
     negación simple «no»/«nunca»; sin texto decide por estrellas), analítica con CalificacionAgregada (CONGELADO), rango
     ≤ 366 días; reseñas y sugerencias del portal reusando el organismo de respuesta de CU-141 (si L2 de la Ola 1 todavía
     no está en dev, contra un doble declarado del organismo, regla 65).
   - Rol por socio: helper único que resuelve (socio, actor) → rol o 404, usado por todas las rutas del portal.
   - Semilla de demostración SINTÉTICA declarada (infra/seeders/dev/28-socios-demo.json): un socio con expediente
     APROBADO, sus usuarios ADMIN/VENTAS/ATENCION y productos; regenerá con python3 scripts/generar_semillas.py (solo
     pueden cambiar los archivos de dev de tu lista). Sin datos de personas reales.
   - Ejemplos del simulado de tus operaciones, válidos contra el esquema.
5. Pruebas (regla 80, 90, 91): unitarios de TipoRealDeArchivo, ValidadorDeFila, MotorDeSentimiento, RolDelSocio
   (correcto, límite, inválido); webTest reemplazando SociosControllerWebTest por la matriz negativa completa de cada
   operación (sin token 401, sin PORTAL_SOCIO 403, otro socio 404, rol insuficiente 403, cada AP-CU14x con su estado);
   integrationTest contra PostgreSQL real (Testcontainers) para la persistencia, R-PUB-12/13/14, idempotencia y
   concurrencia. Los nombres de las pruebas de aceptación = los escenarios gherkin de cada CU
   (scripts/verificar_criterios.py los compara). Dependencias caídas ejercitadas de verdad (98.8.4): doble que no
   responde dentro del timeout.
6. Entorno: nohup dockerd & ; mirror.gcr.io/library/postgres:16 (Docker Hub da 429) con --network host;
   docker tag mirror.gcr.io/library/postgres:16 postgres:16; TESTCONTAINERS_RYUK_DISABLED=true;
   BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku para jOOQ. Un solo build de Gradle a la vez.
7. DoD: corré los comandos de la sección «DoD» de L1 en OLA-2/LOTES-OLA-2.md y pegá salidas LITERALES en
   OLA-2/L1/evidencia/. Escribí OLA-2/L1/REPORTE.md (regla 40, AVANCE en la primera línea, Completado / A medias /
   Pendiente, No cubierto, riesgos, qué quedó verificado contra dobles y qué falta contra lo real). Sin datos personales.
8. Commit (terminá el mensaje con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push a tu rama y abrí PR a dev
   «MKT Ola 2 · L1: socios en publicidad (KYB, catálogo, usuarios, productos, analítica)». Esperá la CI y corregí los
   rojos reales (nunca skip ni debilitar aserciones). NO mergees. Comentario final en el PR con SHAs, estado de la CI y la
   tabla de microtareas con su evidencia.
```

---

## L2 — nucleo-financiero: saldo por socio, billetera y retiros (regla 91)

**Microtareas:** H2.S5.M1–M3, H2.S6.M1–M5 (CU-148 billetera, CU-149).

**CA:**
- Retención `COMPRA_A_ALIADO` con `socioComercialId` lo guarda; con otro motivo → 422 `AP-CU13-05`.
- `pagarAlAliado` con socio acredita la cuenta `SOCIO_COMERCIAL` (la abre si falta; dos aperturas simultáneas → una
  cuenta, R-BIL-34); sin socio → `OBLIGACION_ALIADOS` como hoy (las pruebas de CU-139 siguen verdes sin cambios).
- `consultarBilleteraDeSocio`: disponible = movimientos − retenciones de la cuenta del socio; porLiberar = retenciones
  vigentes `COMPRA_A_ALIADO` del socio; ADMIN/VENTAS ven, ATENCIÓN → 403 `AP-CU148-01`, no representa → 404, publicidad
  caída → 503 `AP-CU148-02` **sin ningún número**.
- Cuenta del negocio: titular ≠ razón social+NIT del socio → 422 `AP-CU149-05`; registrar o cambiar →
  `bloqueado_hasta = ahora + aportaya.socios.retiros.enfriamiento`; verifica quien registró → 403 `AP-CU149-04`; la
  misma cuenta para otro socio → 409 `AP-CU11-04` (R-BIL-35).
- Cuenta del negocio: el ADMIN del socio la registra o cambia sin step-up → 422 `AP-CU11-02` y la cuenta no cambia (H7 R0 #620).
- Retiro: bandera apagada → 409 `AP-CU149-01` sin efecto; VENTAS → 403 `AP-CU149-02`; sin step-up → 422 `AP-CU11-02`;
  en enfriamiento → 422 `AP-CU11-03`; cuenta sin verificar → 409 `AP-CU149-03`; costo 0.00; misma clave → misma orden;
  dos retiros simultáneos por el total → uno.
- `publicidad` NO aparece como ordenante de nada: la orden y el asiento son de nucleo.

**DoD (regla 91.6 completa en el REPORTE del lote):**
```bash
python3 scripts/generar_ddl.py && git diff --exit-code -- sql/     # sin deriva
(cd sql && PGPASSWORD=pasanaku psql -h 127.0.0.1 -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f aplicar.sql)   # EXIT=0
export BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku TESTCONTAINERS_RYUK_DISABLED=true
./gradlew :servicios:nucleo-financiero:spotlessApply :servicios:nucleo-financiero:test :servicios:nucleo-financiero:webTest :servicios:nucleo-financiero:integrationTest :servicios:nucleo-financiero:testBarrido --no-daemon
python3 scripts/verificar_pruebas_web.py && python3 scripts/verificar_criterios.py --servicio nucleo-financiero && python3 -I scripts/verificar_boveda.py
Asientos de pagarAlAliado con socio y del retiro pagado, pegados con debe/haber y su suma
Idempotencia: misma operación dos veces → mismo id, sin segundo asiento (pegar)
Cuadre: SELECT de Σ saldos SOCIO_COMERCIAL + OBLIGACION_ALIADOS contra el saldo de la cuenta contable de la obligación (pegar consulta y resultado)
Reversa: pago al proveedor rechazado → orden REVERSADA y retención liberada; asiento ejecutado → contra-asiento (pegar)
Redondeo: HALF_EVEN a 2 decimales en precio − comisión; residuo del lado del aliado (declarar y probar 0.005)
Caída: publicidad apagada de verdad (contenedor o puerto cerrado) → 503 sin números (pegar)
```

### Prompt L2 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L2 de la Ola 2 del marketplace de AportaYa: la billetera y los retiros del socio en
nucleo-financiero. Repo PasanakuBackend. Seguí AGENTS.md y TODAS las reglas de .claude/rules (00, 10, 20, 30, 40, 60, 65,
70, 80, 90, 91 —manda—, 96, 97, 98).

1. git fetch; creá la rama claude/mkt-ola2-L2-billetera desde origin/claude/marketplace-ola2-plan (o desde origin/dev si el
   PR de la orquestadora de la Ola 2 ya se mergeó). Leé primero, completos: docs/trabajo/2026-12-05-marketplace-socios/
   {DECISIONES,PLAN}.md, OLA-2/{PLAN,LOTES-OLA-2}.md, docs/Arquitectura/ADR-065*, ADR-057*, docs/CasosDeUso/CU-148 y CU-149,
   CU-11 y CU-13 (retiro y retención existentes), CU-139, nucleo-financiero.yaml 1.10.0 (CONGELADO), docs/Restricciones.md
   §R-BIL-24/33/34/35, docs/entidades/10_billetera_custodia.md (cuenta_billetera, retencion_saldo, instrumento_fondeo).
2. Plan en docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L2/PLAN.md (cerrás H2.S5.M1–M3 y H2.S6.M1–M5).
3. SOLO los archivos de «archivos L2» de OLA-2/LOTES-OLA-2.md. Código nuevo en el subpaquete bo.aportaya.nucleofinanciero.socios
   con el patrón nativo (organismo con la transacción, repositorios jOOQ, clientes HTTP con timeout y circuit breaker).
   La propiedad aportaya.socios.retiros.* YA está en application.yml (R0 #620 H3: el compose de Coolify la deja en
   false por omisión y TEST la enciende en sus variables de Coolify; con el perfil production y la bandera en true el
   servicio no arranca sin aportaya.socios.retiros.dictamen-l11=true — GuardiaDeRetirosDeSocio, ya escrita por la
   orquestadora y en tu lista solo para que no choque): no toques compose.
   Si te falta algo del contrato o del esquema, brecha registrada + doble en tres niveles (regla 65). Nunca DDL a mano,
   nunca UPDATE/DELETE sobre el mayor (contra-asiento).
4. Implementá, reemplazando los 501 de BilleterasDeSocioController (conservá cada @Permiso/@PermisoAlternativo):
   - Retención con socioComercialId (MapeoDeBilletera, CuerpoDeRetencion, CU13RetenerSaldo, RetencionRepositorio).
   - CU13PagarAlAliado: con socio, abrí/encontrá la cuenta SOCIO_COMERCIAL (una por socio y moneda; R-BIL-34; carrera →
     ON CONFLICT con el índice uq_cuenta_billetera_socio_moneda) y acreditala por precio − comisión; sin socio, como hoy.
     El cuenta_contable_id de la cuenta del socio es el de OBLIGACION_ALIADOS (ADR-065).
   - CU-148: consultarBilleteraDeSocio / listarMovimientosDeSocio con la fórmula de consultarSaldo (nunca SUM sobre compras).
   - Autorización: RepresentacionPorHttp → publicidad consultarRepresentacion con la cuenta de servicio
     SERVICIO_NUCLEO_FINANCIERO, timeout 2 s, circuit breaker, FALLA CERRADO (503 AP-CU148-02). Mientras L1 no la
     implemente, doble declarado en tres niveles (ADMIN / sin vínculo 404 / no responde).
   - CU-149: cuenta del negocio sobre instrumento_fondeo (socio_comercial_id, usuario_id NULL; número cifrado + hash con
     pimienta como el instrumento de la persona, R-SEG-01; titular = razón social + NIT del socio, que pedís a publicidad
     por contrato o recibís del operador y validás), verificación por otro operador, enfriamiento configurable; retiro
     reusando SolicitudDeRetiro de CU-11 con costo 0 (D15), step-up de un solo uso, bandera, idempotencia.
     R0 #620 H7: registrarCuentaBancariaDeSocio hecho por un usuario del socio (ADMIN del portal) también exige
     `evidenciaMfa` (mismo verificador y mismo consumo de un solo uso que el retiro): sin ella 422 AP-CU11-02, inválida
     422 AP-CU11-07, y la cuenta no cambia. El operador del KYB no la envía.
     OJO (validar_flujos H8-01): hoy nadie instruye al proveedor una orden AUTORIZADA en producción; el retiro del socio
     hereda ese hueco — no lo arregles acá (es F3.S5.M2), declaralo en tu REPORTE y probá el flujo hasta AUTORIZADA y la
     confirmación con el doble del proveedor que ya usa CU-11.
5. Pruebas: unitarios (SaldoDeSocio, BanderaDeRetirosDeSocio) en tres niveles; webTest reemplazando
   BilleterasDeSocioControllerWebTest por la matriz completa (sin token, sin PORTAL_SOCIO, otro socio 404, VENTAS en
   retiro 403, ATENCIÓN en billetera 403, bandera on/off con la propiedad en los dos valores); integrationTest en PG real:
   asiento cuadrado, idempotencia, cuadre del mayor, reversa, redondeo, concurrencia (dos retiros por el total → uno; dos
   aperturas de cuenta → una). Los de CU-139/CU-11/CU-13 existentes siguen verdes SIN tocarlos.
6. Entorno: igual que L1 (dockerd, mirror.gcr.io/library/postgres:16 --network host, docker tag … postgres:16,
   TESTCONTAINERS_RYUK_DISABLED=true, BD_URL_ADMIN). Un solo build de Gradle a la vez.
7. DoD: los comandos de «DoD» de L2 con salidas LITERALES en OLA-2/L2/evidencia/ y los CINCO puntos de la regla 91.6 en
   OLA-2/L2/REPORTE.md (AVANCE en la primera línea). Sin datos personales ni números de cuenta en nada pegado.
8. Commit (terminá con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push y PR a dev «MKT Ola 2 · L2: billetera
   y retiros del socio (nucleo-financiero)». Esperá la CI y corregí los rojos reales. NO mergees. Comentario final con
   SHAs, CI y la tabla de microtareas con evidencia.
```

---

## L3 — identidad, cumplimiento y backoffice

**Microtareas:** H2.S1.M6–M7, H2.S2.M5, H2.S3.M1–M3 (CU-145 lado identidad, CU-143 lado cumplimiento y pantallas).

**CA:**
- `invitarUsuarioDeSocio`: solo `SERVICIO_PUBLICIDAD` (persona → 403 `AP-CU145-06`); misma clave → mismo usuario y UN
  correo; correo de personal interno → 422 `AP-CU145-07`; clave de otra invitación → 422 `AP-CU145-08`; el token
  `INVITACION_SOCIO` se guarda solo como hash con pimienta, vence a las 72 h (política sembrada) y es de un uso; el
  enlace apunta a `aportaya.acceso.url-portal-socios` con el token en el fragmento. **Con la URL vacía en un perfil que no
  es local, identidad no arranca** (regla 90.3.4: TEST la recibe de `PORTAL_SOCIOS_URL`).
- Aceptación: `consultarInvitacion`/`iniciarFactorDeInvitacion`/`completarInvitacion` aceptan `INVITACION_SOCIO` (TOTP
  obligatorio); token de otro propósito, vencido o usado → el rechazo existente.
- `revocarAccesoDeSocio`: quita `ANUNCIANTE` y cierra sus sesiones; idempotente.
- `cribarContraparte`: idempotente por clave; nombres normalizados contra `FuenteDeListas` (doble declarado en tres
  niveles hasta importar los datasets, A2-11); con coincidencias → COINCIDENCIA_POTENCIAL + alerta (CU-44); no persiste
  nombres ni NIT; `resolverCribado` solo `OFICIAL_CUMPLIMIENTO`, una vez (409 `AP-CU143-10`/`-11`), publica
  `cumplimiento.cribado_resuelto` por outbox.
- Backoffice: bandeja y ficha del expediente, subida de documentos, cribado, cuenta del negocio (registrar/verificar),
  decisión con faltantes, importación de catálogo con vista previa por celda y «Enviar credenciales»; 4 estados por
  vista, errores del servidor mapeados al campo, doble envío bloqueado, claro/oscuro, `@aportaya/ui` y tokens.

**DoD:**
```bash
export BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku TESTCONTAINERS_RYUK_DISABLED=true
./gradlew :servicios:identidad:spotlessApply :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest --no-daemon
./gradlew :servicios:cumplimiento:spotlessApply :servicios:cumplimiento:test :servicios:cumplimiento:webTest :servicios:cumplimiento:integrationTest --no-daemon
python3 scripts/verificar_pruebas_web.py && python3 scripts/verificar_criterios.py && python3 -I scripts/verificar_boveda.py && python3 scripts/verificar_seguridad.py
yarn workspace @aportaya/backoffice lint && yarn workspace @aportaya/backoffice test && yarn workspace @aportaya/backoffice build
python3 scripts/verificar_frontend.py backoffice
E2E del backoffice (Playwright, un worker) del alta completa contra el simulado, etiquetado «backend simulado»
capturas 3 viewports (360×800, 768×1024, 1280×800) × 2 temas de bandeja, ficha, importación — MIRARLAS; artifact de CI, no al repo
```

### Prompt L3 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L3 de la Ola 2 del marketplace de AportaYa: identidad (credenciales del socio), cumplimiento
(cribado de contrapartes) y las pantallas del backoffice del alta del socio. Repo PasanakuBackend. Seguí AGENTS.md y TODAS
las reglas de .claude/rules (00, 10, 20, 30, 40, 60, 65, 70, 80, 90, 95, 96, 97, 98).

1. git fetch; creá la rama claude/mkt-ola2-L3-identidad-cumplimiento-backoffice desde origin/claude/marketplace-ola2-plan
   (o desde origin/dev si el PR de la orquestadora de la Ola 2 ya se mergeó). Leé primero, completos:
   docs/trabajo/2026-12-05-marketplace-socios/{DECISIONES,PLAN}.md, OLA-2/{PLAN,LOTES-OLA-2}.md, ADR-065, ADR-038, ADR-034,
   docs/CasosDeUso/CU-143, CU-144 y CU-145, identidad.yaml 1.3.0 y cumplimiento.yaml 1.2.0 (CONGELADOS), publicidad.yaml
   1.4.0 y nucleo-financiero.yaml 1.10.0 (los consume el backoffice), GestionarUsuariosInternos, EmisorDeInvitaciones,
   InvitacionesDeCuenta, TokensDeCuentaRepositorio, apps/backoffice/src/app/rutas/acceso/invitacion y rutas/publicidad.
2. Plan en docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L3/PLAN.md (cerrás H2.S1.M6–M7, H2.S2.M5, H2.S3.M1–M3).
3. SOLO los archivos de «archivos L3» de OLA-2/LOTES-OLA-2.md. Código de backend nuevo en los subpaquetes
   bo.aportaya.identidad.socios y bo.aportaya.cumplimiento.cribados con el patrón nativo. La propiedad
   aportaya.acceso.url-portal-socios YA está en application.yml de identidad (no toques compose). Si te falta contrato o
   esquema, brecha registrada + doble en tres niveles (regla 65). Nunca DDL a mano.
4. identidad: UsuariosDeSocioController (reemplazá los 501; conservá @Permiso("SERVICIO_PUBLICIDAD")) →
   InvitacionesDeSocio: crea o reusa el usuario, asigna ANUNCIANTE (RolesParaPersonalInterno impide hacerlo con personal
   interno → AP-CU145-07), emite con EmisorDeInvitaciones el propósito INVITACION_SOCIO (parametrizá la URL base por
   propósito: backoffice para operadores, portal para socios), correo DESPUÉS del commit, idempotente por clave. Aceptación
   reutilizada con TOTP obligatorio. revocarAccesoDeSocio. Falla al arrancar si la URL del portal está vacía fuera de local.
5. cumplimiento: CribadosController (reemplazá los 501) → CU143CribarContraparte (puerto FuenteDeListas con un doble
   DECLARADO en tres niveles: sin coincidencia / coincidencia exacta y difusa / lista no disponible → falla cerrado),
   consultarCribado, resolverCribado (OFICIAL_CUMPLIMIENTO, una vez, outbox cumplimiento.cribado_resuelto). R-UIF-14 en la
   escritura. Deber de reserva: la respuesta a publicidad no dice el motivo de la coincidencia.
6. backoffice (Angular 22, @aportaya/ui, tokens; leé las skills web-backoffice, frontend-ux-states, frontend-forms-ux,
   angular-forms, frontend-accessibility antes de escribir): rutas/publicidad/socios/ con bandeja de expedientes, ficha
   (documentos con progreso y tipo real, representante, cribado, cuenta del negocio registrar/verificar, faltantes,
   decisión con motivo), importación de catálogo con vista previa por celda (error con ícono y texto, no solo color) y
   «Enviar credenciales» (primer ADMIN). Menú en nucleo/menu.ts con requiere PUBLICIDAD_ANUNCIANTES. 4 estados por vista,
   errores del servidor mapeados al campo, datos preservados ante fallo, doble envío bloqueado, claro/oscuro, reduce motion.
7. Pruebas: identidad y cumplimiento con webTest (reemplazá las matrices mínimas por la completa) e integrationTest en PG
   real (token: vence, un uso, otro propósito; cribado idempotente; R-UIF-14); backoffice con vitest de cada componente y
   E2E Playwright (un worker) del alta completa contra el simulado, etiquetado «backend simulado» (regla 80.3.10).
   Capturas 3 viewports × 2 temas de bandeja, ficha e importación, MIRADAS, como artifact de CI (no al repo).
8. DoD: los comandos de «DoD» de L3 con salidas LITERALES en OLA-2/L3/evidencia/; OLA-2/L3/REPORTE.md con AVANCE en la
   primera línea. Sin datos personales (correos de prueba con dominio ejemplo.invalid).
9. Commit (terminá con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push y PR a dev «MKT Ola 2 · L3:
   credenciales del socio, cribado y alta en el backoffice». Esperá la CI y corregí los rojos reales. NO mergees.
   Comentario final con SHAs, CI y la tabla de microtareas con evidencia.
```

---

## L4 — `apps/portal-socios` (Angular, mismo sistema de diseño, menú lateral fijo)

**Microtareas:** H2.S4.M4–M5, H2.S5.M6, H2.S6.M6, H2.S7.M4.

**CA:**
- App nueva `apps/portal-socios` (workspace `@aportaya/portal-socios`, Angular 22 como el backoffice, standalone,
  zoneless + OnPush, `@aportaya/ui` y `@aportaya/tokens`, sin librería de UI nueva), menú lateral FIJO en escritorio y
  colapsable en móvil, selector de socio (`listarMisSocios`) cuando la persona representa a más de uno.
- Acceso: pantalla de invitación (enlace → TOTP → clave) reusando el flujo de `acceso/invitacion` del backoffice como
  patrón (no copiar el componente si se puede extraer a `@aportaya/ui`… pero `packages/ui` NO es de este lote: si hace
  falta extraer, se registra la brecha); sesión sin tokens en almacenamiento accesible por script cuando el proyecto
  ofrezca la alternativa (regla 95.6.2; seguí lo que hace el backoffice).
- Vistas: Inicio (resumen), Productos (lista, alta, edición, imagen, publicar/pausar/reanudar/retirar), Importar
  catálogo (vista previa por celda), Ventas, Billetera (Disponible / Por liberar / En retiro, movimientos; «procesando»
  cuando corresponde), Retirar (solo ADMIN, oculto si `retirosHabilitados = false`, segundo factor, botón bloqueado al
  enviar), Analítica y sentimiento (tarjetas, distribución, tendencia, términos; cada gráfico con tabla alternativa y sin
  depender solo del color), Reseñas (responder), Sugerencias (marcar leída), Perfil (protegidos de solo lectura con
  «Lo cambia Operaciones»), Usuarios (ADMIN).
- Lo que el rol no permite no se muestra (VENTAS no ve Usuarios ni Retirar; ATENCIÓN no ve Billetera ni Productos) y el
  servidor igual lo rechaza; un 403/404 del servidor se explica sin filtrar si el recurso existe.
- Cada vista: cargando, con datos, vacío que orienta, error accionable; un 501 se muestra como «todavía no disponible».
- Claro y oscuro; movimiento reducido; WCAG 2.2 AA (foco visible, teclado, nombres accesibles, contraste).
- «El mejor UX/UI posible» (pedido de Pablo): jerarquía visual clara, densidad cómoda, microcopy en español rioplatense
  neutro como el backoffice, sin literales de diseño (tokens).

**DoD:**
```bash
yarn install && yarn workspace @aportaya/portal-socios lint && yarn workspace @aportaya/portal-socios test && yarn workspace @aportaya/portal-socios build
python3 scripts/verificar_frontend.py portal-socios && python3 scripts/verificar_rutas_frontend.py
E2E Playwright (un worker) contra el simulado (yarn dev:mock), etiquetado «backend simulado»: invitación, productos, importación, billetera, retiro con segundo factor, analítica
axe en cada vista (0 violaciones serias) + recorrido solo con teclado de Productos y Retirar
capturas 3 viewports (360×800, 768×1024, 1280×800) × 2 temas × estados (datos, vacío, error) — MIRARLAS; artifact de CI
CI: job del portal agregado en .github/workflows/ci.yml (lint, test, build) y en verde
```

### Prompt L4 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L4 de la Ola 2 del marketplace de AportaYa: la app web nueva apps/portal-socios. Repo
PasanakuBackend. Seguí AGENTS.md y TODAS las reglas de .claude/rules (00, 10, 20, 30, 40, 60, 65, 70, 80, 90, 95 —manda—).
Antes de escribir, abrí y leé completos los SKILL.md de: angular-development, angular-signals-state, angular-forms,
angular-testing, web-backoffice, frontend-design-system, frontend-ux-states, frontend-forms-ux, frontend-accessibility,
frontend-responsive-layout, frontend-data-tables, frontend-motion, dashboard-data-ui, dataviz (si está), frontend-security,
ux-writing-microcopy, visual-proof, e2e-playwright; registralos en tu checkpoint.

1. git fetch; creá la rama claude/mkt-ola2-L4-portal-socios desde origin/claude/marketplace-ola2-plan (o desde origin/dev si
   el PR de la orquestadora de la Ola 2 ya se mergeó). Leé primero: docs/trabajo/2026-12-05-marketplace-socios/
   {DECISIONES,PLAN}.md, OLA-2/{PLAN,LOTES-OLA-2}.md, ADR-065, ADR-044, docs/CasosDeUso/CU-144 a CU-150 (sección Interfaz),
   los contratos publicidad.yaml 1.4.0 (/socios), nucleo-financiero.yaml 1.10.0 (/billeteras-de-socio), identidad.yaml
   (invitación y step-up), docs/Views/Maqueta-Crecimiento/partner/*.html (referencia de contenido, no de estilo),
   apps/backoffice (estructura, shell, nucleo/menu.ts, acceso/invitacion, cómo consume clientes/angular y el simulado).
2. Plan en docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L4/PLAN.md (cerrás H2.S4.M4–M5, H2.S5.M6, H2.S6.M6, H2.S7.M4).
3. SOLO los archivos de «archivos L4» de OLA-2/LOTES-OLA-2.md: apps/portal-socios/ entero, yarn.lock, el job del portal en
   .github/workflows/ci.yml y el soporte de portal-socios en scripts/verificar_frontend.py y verificar_rutas_frontend.py.
   packages/ui, packages/tokens, packages/simulado y apps/backoffice NO son tuyos: si necesitás un componente que no
   existe, componelo dentro del portal desde átomos de @aportaya/ui y registrá la brecha para extraerlo después. Nada de
   librerías de UI nuevas (regla 95.1.4).
4. Consumí los clientes generados de clientes/angular (publicidad, nucleo-financiero, identidad); contra el simulado
   (packages/simulado, yarn dev:mock) hasta que L1–L3 estén en TEST: es un doble declarado en tres niveles (con datos,
   vacío, error/501) — regla 65. Importes siempre como cadena decimal y formateados con el componente de dinero del sistema
   de diseño (nunca number ni toFixed).
5. Construí lo de la sección CA de L4, con el mejor UX/UI posible y sin literales de diseño.
6. Pruebas: vitest por componente (estados, roles, errores mapeados al campo, doble envío), E2E Playwright un worker
   contra el simulado etiquetado «backend simulado», axe por vista, teclado; capturas 3×2 en los estados, MIRADAS, como
   artifact de CI (el guard scripts/ci/sin_capturas.sh rechaza capturas en el repo).
7. DoD: los comandos de «DoD» de L4 con salidas LITERALES en OLA-2/L4/evidencia/; OLA-2/L4/REPORTE.md con AVANCE en la
   primera línea y el enlace al artifact de capturas. El despliegue del portal en TEST NO es tuyo (lo hace la orquestadora
   después): dejá el build listo y declaralo en Pendiente.
8. Commit (terminá con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push y PR a dev «MKT Ola 2 · L4: portal del
   socio (apps/portal-socios)». Esperá la CI y corregí los rojos reales. NO mergees. Comentario final con SHAs, CI y la tabla
   de microtareas con evidencia.
```
