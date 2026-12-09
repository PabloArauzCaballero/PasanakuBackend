> **AVANCE: 13 / 13 — 100,0 %.** (microtareas `HECHO` de este plan; los límites de lo demostrado están en «No cubierto» y «A medias»)

# Reporte — Implementar D5, D6, D7 y D9 (decisiones de Pablo 2026-12-08)

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl3-decisiones-backoffice-20261208` (desde `origin/dev`, con `git merge origin/dev` hecho)
- Peldaño de evidencia alcanzado: **`TESTED`** en las cuatro áreas (backend con PostgreSQL real, front con vitest). **No** se llegó a `VERIFIED`: no se ejercitó ningún camino contra un servicio en ejecución (la tarea prohíbe levantar servidores) ni hubo prueba visual (regla 95.7), así que lo visual queda `VERIFIED_FUNCTIONAL_ONLY` como máximo.
- Evidencia en [`evidencia/`](./evidencia/). Los comandos de Gradle se corrieron contra un PostgreSQL 16 en Docker local con el esquema generado por `scripts/generar_ddl.py`.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | **D5 servidor**: todo retiro del socio sin evidencia de segundo factor (0,01 · 10,00 · 1000,00, evidencia nula o en blanco) se rechaza 422 `AP-CU11-02` y no crea orden ni retención. El servidor ya lo exigía; se agregó el test negativo sin umbral | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU149RetiroRechazosTest'` | PASS · 10 tests · `evidencia/h1s1m1-gradle.txt` |
| H1.S2.M1 | **D5 portal**: el flujo de retiro abre siempre el desafío `RETIRO` y manda la evidencia, incluso con 0,01 | `yarn ng test --include='src/app/rutas/retirar/**/*.spec.ts'` (portal-socios) | PASS · 10 tests · `evidencia/h1s2m1-vitest.txt` |
| H2.S1.M1–M3 | **D6**: los 20 roles de Atlas existen (8 nuevos sembrados), con la lista de permisos pendientes por rol | `python3 scripts/generar_semillas.py` ×2 + `sembrar.sql` ×2 en PostgreSQL | PASS · 2.ª corrida sin cambios, 49 roles, 20/20 de Atlas · `evidencia/h2-semillas.txt`, `d6-permisos-pendientes.md` |
| H3.S1.M1–M2 | **D7 modelo**: `solicitud_ingreso.escalada_en` (opcional) en el `.puml`, DDL/catálogo/semillas/postman regenerados; sin deriva modelo→DDL→base→jOOQ | `generar_ddl.py` ×2, `aplicar.sql` sobre base viva, jOOQ regenerado | PASS · `evidencia/h3s1-esquema.txt`, `generadores-post-merge.txt` |
| H3.S2.M1 | **D7 trabajo**: escala a las 48 h una sola vez (borde 48 h exactas sí, 47 h 59 min no; resuelta no; 2.ª vuelta no mueve la fecha; plazo 0 rechazado). Mutación (quitar `escalada_en IS NULL`) → el test falla | `./gradlew :servicios:grupos:integrationTest --tests '*CU68EscalamientoDeSolicitudesTest'` | PASS · 4 tests · `evidencia/h3-gradle.txt`, `h3-mutacion.txt` |
| H3.S3.M1 | **D7 endpoint** `GET /grupos/solicitudes-escaladas`: 200 con `escaladaEn`; 403 participante y organizador; 401 sin sesión; 400 con límite fuera de rango | `./gradlew :servicios:grupos:webTest --tests '*GruposBandejaWebTest'` | PASS · 10 tests · `evidencia/h3s3-web.txt` |
| H3.S4.M1 | **D7 bandeja** del backoffice: filtro «Escalada» contra el endpoint nuevo; estados cargando, datos, vacío (con explicación) y error con reintento | `yarn ng test --include='src/app/rutas/admisiones/**/*.spec.ts'` (backoffice) | PASS · 42 tests · `evidencia/h3s4-vitest.txt` |
| H4.S1.M1 | **D9 inventario** de lecturas sensibles y cuáles dejan rastro en el servidor | lectura de código por permiso | `evidencia/d9-inventario-lecturas.md` (inventario por permiso, no exhaustivo) |
| H4.S1.M2 | **D9 propiedades**: el consultor sale de la sesión; el rastro no contiene correo ni teléfono; no escribe en `bitacora_evento`; justificación insuficiente → no hay lectura | `./gradlew :servicios:identidad:integrationTest --tests '*CU134BitacoraDeLecturaTest' --tests '*CU134Test'` | PASS · 3 + 8 tests · `evidencia/h4-gradle.txt` |
| H4.S1.M3 | **D9**: (a) leer el extracto de **otra** persona (`BILLETERA_VER_TERCEROS`) ahora deja rastro `HISTORIAL_PAGOS`/`LECTURA` escrito por el servidor, con IP y sin importes; la lectura propia no; sin permiso u origen, no se lee; (b) se descartó el registro de accesos hecho desde el front (`POST /extraccion/accesos`) | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU15Test'` + vitest `nucleo` | PASS · 11 + 6 tests; 391 tests de `nucleo` · `evidencia/h4-extracto-gradle.txt`, `h4s1m3-vitest.txt` |

Regresión y gates (todo PASS, salidas en `evidencia/`): `grupos` test 145 / webTest 191 / integrationTest 381; `nucleo-financiero` 145 / 154 / 645; `identidad` 217 / 204 / 350 (0 fallos, 0 omitidos); portal-socios 127 y backoffice 1687 tests de vitest; `spotlessCheck`, `testBarrido`, `contractTest` y `verificarBoveda` de los tres módulos; `scripts/generar_*.py` sin diferencias tras el merge de `origin/dev`.

## A medias

### H2 (D6) — reparto de permisos de los 8 roles nuevos
- Qué anda: los 20 roles de Atlas existen y son idempotentes; los 12 que ya estaban conservan su reparto en permisos de Pasanaku.
- Qué no anda: los 8 nuevos (`SUPER_ADMIN`, `RISK_MANAGER`, `COMPLIANCE_MANAGER`, `COMPLIANCE_ANALYST`, `FINANCE_MANAGER`, `MERCHANT_OPERATIONS`, `AUDITOR_READONLY`, `SUPPORT_AGENT`) no tienen ningún permiso: no abren ninguna sección (`matriz-de-roles.spec.ts` lo fija en `[]`).
- Qué falta exactamente: una tabla de equivalencia Atlas → Pasanaku (la referencia reparte 69 permisos con códigos de Atlas que no existen en el catálogo de Pasanaku) y, con ella, las filas de `rol_permiso`. No se infirió (regla 97.5.2). Detalle por rol: `evidencia/d6-permisos-pendientes.md`.
- Dónde quedó: `infra/seeders/minimos/10-roles-y-permisos.json` (+ SQL generado). Compila y pasa.

(El plan marca `HECHO` la microtarea de sembrar los roles y documentar lo pendiente; el reparto en sí es lo que queda.)

## Pendiente
Ninguno del plan.

## Evidencia
Índice: `h1s1m1-gradle.txt`, `h1s2m1-vitest.txt`, `h2-semillas.txt`, `d6-permisos-pendientes.md`, `h3s1-esquema.txt`, `h3-gradle.txt`, `h3-mutacion.txt`, `h3s3-web.txt`, `h3s4-vitest.txt`, `d9-inventario-lecturas.md`, `h4-gradle.txt`, `h4-extracto-gradle.txt`, `h4s1m3-vitest.txt`, `gate-grupos.txt`, `gate-nucleo-financiero.txt`, `gate-identidad.txt`, `gate-front.txt`, `gate-formato.txt`, `gate-boveda-y-contratos.txt`, `generadores-post-merge.txt`.

```text
H1.S1.M1  CU149RetiroRechazosTest tests="10" skipped="0" failures="0" errors="0"
H3.S2.M1  CU68EscalamientoDeSolicitudesTest tests="4" ... failures="0"; mutación: AssertionError y exit=1
H2        generador: 2a corrida sin cambios · sembrar corrida 1/2 exit=0 · total_roles 49 · de los 20 de Atlas: 20
```

## No cubierto
- **Ningún camino contra un servicio en ejecución**: sin E2E ni dev server (prohibido en esta tarea). La cadena gateway → servicio → base no se ejercitó con tokens reales.
- **Sin prueba visual** de la bandeja de escaladas (95.7): ni capturas por viewport ni por tema, ni consola/red reales. Solo vitest. Tampoco corrió `test:a11y` de las pantallas tocadas.
- **D9 no es exhaustivo**: el inventario es por permiso. Una lectura sensible detrás de otro permiso, o en un servicio que no se miró (p. ej. documentos de clientes en kyc, cuentas bancarias de beneficiarios), puede no dejar rastro; no se buscó fuera de `DATOS_SENSIBLES_LEER` y `BILLETERA_VER_TERCEROS`.
- **Rol del rastro de lectura ajena**: la política de la base solo admite insertar el rastro con `app.rol` ∈ {`BACKOFFICE`, `CUMPLIMIENTO`, `AUDITOR`}; los tokens de operador llevan `BACKOFFICE`, y así se probó. Un operador con otro `rol` en el token y `BILLETERA_VER_TERCEROS` recibiría error (falla cerrado: no se lee sin rastro) en vez de datos.
- **Plazo de 48 h**: el trabajo corre cada hora (`0 15 * * * *`, hora de La Paz), así que una solicitud puede escalar hasta ~1 h tarde. La bandeja general no se pagina por escalada en servidor (hereda el tope de 200).
- **Sin comprobar contra dev limpio** salvo `verificar_boveda.py` (en `origin/dev` limpio pasa; ver Desvíos).
- No se corrió `check` completo ni el resto de módulos (solo `grupos`, `nucleo-financiero`, `identidad` y los front tocados).
- Regla 91.6 (asientos, idempotencia, cuadre, reversa, redondeo): **no aplica**, ningún cambio mueve, calcula ni condona un importe; D5 solo agrega test y D9 solo lee.

## Desvíos del plan
1. **H1 ya estaba implementado**: el servidor exigía el segundo factor en todo retiro y el portal siempre lo pedía; se verificó y se agregaron los tests sin umbral. No hubo cambio de código de producción en D5.
2. Cada «Cierra» del plan cita la fila de origen en DECISIONES.md; **no se editaron los PLAN.md de origen** (`acceso-por-correo-y-backoffice H5.S1.M1`, `backoffice-carril-a H7.S4.M1`, `H7.S5.M1` quedan para quien reconcilie planes).
3. D7: en vez de guardar «plazo al crear» se guarda solo `escalada_en` y el trabajo calcula el vencimiento (`fecha_solicitud` + 48 h, configurable con `aportaya.grupos.solicitudes.escalamiento-horas`). La fila de origen pedía el plazo guardado al crear; se juzgó que lo que importa persistir es el hecho del escalamiento (ver ambigüedades).
4. D6/H2: `matriz-de-roles.spec.ts` del backoffice fija el número de roles (41→49); se actualizó con los 8 nuevos en `[]`. Sin eso, la suite del backoffice quedaba en rojo.
5. **Error propio corregido**: un `git add -A` tras `generar_boveda.py` coló 35 archivos de la bóveda en un commit; hacía fallar `verificarBoveda`. Se quitaron en el commit siguiente (el historial de la rama los conserva en un commit intermedio; el diff contra `dev` no los tiene).
6. D9: en vez de «cubrir cada lectura sensible» se cubrió la que el inventario por permiso mostró sin rastro (extracto ajeno).

## Riesgos residuales
- Cambio de firma de `EntradaExtracto` (campo `ipOrigen`, constructor de 4 argumentos conservado): un llamador nuevo con permiso delegado y sin IP falla con `IllegalArgumentException`. Hoy solo lo llama `BilleteraController`.
- El contrato de `grupos` pasa de 2.1.0 a 2.2.0 (aditivo: ruta nueva y `escaladaEn` opcional). **No se corrió la prueba de contrato del consumidor del backoffice contra una versión desplegada**; el cliente Angular generado cambia al regenerarse.
- Seguridad (regla 90.6): amenaza — leer billeteras ajenas sin rastro / escalamiento visible a quien no debe; control — `escaladas`: `@Permiso("SOLICITUD_INGRESO_VER")` en `RutasDeSolicitudes.listarSolicitudesEscaladas` (+ 403 para participante y organizador), rastro de extracto ajeno en `CU15EmitirExtracto`; test — los de arriba; riesgo residual — el de «No cubierto» (rol del token, exhaustividad).

## Decisiones y ambigüedades
| # | Ambigüedad / supuesto | A quién confirmarle |
|---|---|---|
| 1 | D6: no hay equivalencia Atlas → Pasanaku de permisos; los 8 roles nuevos quedan sin permisos. Siete se solapan con roles propios (`COMPLIANCE_MANAGER`≈`OFICIAL_CUMPLIMIENTO`, `COMPLIANCE_ANALYST`≈`ANALISTA_CUMPLIMIENTO`, `RISK_MANAGER`≈`RESPONSABLE_RIESGOS`, `FINANCE_MANAGER`≈`TESORERIA`, `AUDITOR_READONLY`≈`AUDITOR_INTERNO`, `SUPPORT_AGENT`≈`SOPORTE`, `SUPER_ADMIN`≈`ADMIN_PLATAFORMA`): se supuso que conviven | Pablo / Seguridad |
| 2 | D7: «escalar» = la solicitud sigue `PENDIENTE` y gana `escalada_en`; no pasa a `EXPIRADA`. La resuelve quien ya puede resolver solicitudes (`SOLICITUD_INGRESO_RESOLVER`, o `ADMIN_PLATAFORMA` en la decisión directa) | Pablo / Operaciones |
| 3 | D7: el plazo (48 h) es la decisión de Pablo, expuesto como propiedad configurable con 48 por defecto | Pablo |
| 4 | D9: la justificación del rastro del extracto ajeno es un texto fijo (el endpoint no pide justificación al operador, a diferencia de CU-134). Si se quiere exigirla por petición, es un cambio de contrato | Seguridad / Cumplimiento |
| 5 | D5: «step-up en todos los retiros» se interpretó como evidencia de segundo factor del retiro del socio (CU-149); el retiro de la persona (CU-11) ya la exige igual | Pablo |

## Cierre de turno — procesos
Al cerrar se baja el contenedor `pg5433` y el daemon de Docker que se levantaron para las pruebas, y se quita el `worktree` auxiliar `/home/user/impl3` solo si el repositorio principal lo necesita (ver el mensaje final).
