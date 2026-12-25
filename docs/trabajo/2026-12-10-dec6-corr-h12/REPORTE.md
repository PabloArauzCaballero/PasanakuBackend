> **AVANCE: 11 / 11 — 100,0 %.** Actualizado por S1 el 2026-12-25 con `plan_status.py` (11/11 HECHO); encabezado H1 a HECHO. Ver [../2026-12-25-s1-ci-filas/evidencia/encabezados.txt](../2026-12-25-s1-ci-filas/evidencia/encabezados.txt).
>
> (antes) **AVANCE: 5 / 11 — 45,5 %.**

# Reporte — dec6: filas abiertas de H1 y H2 del plan de correcciones

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-corr-h12-20261210` (desde `origin/pablo/tren-20261209`, con `dec5-{correcciones-impares,correcciones-pares,atlas,resto,tanda2}` y `origin/dev` fusionados)
- Peldaño de evidencia alcanzado, por área: `transparencia` (CU-75) **TESTED** contra PostgreSQL real; `grupos` y `tarifas` (web) **TESTED** con servicios vecinos mockeados; documentos y generadores **RUNS**. El peldaño del trabajo es el más bajo: **TESTED**. No hay prueba extremo a extremo con todos los servicios.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `ORGANIZADOR_SERVICIO_*` fuera del generador de compose | `python3 scripts/generar_compose.py --verificar` | rc=0, `grep` vacío (`evidencia/h1s1m1-compose.txt`) |
| H2.S1.M1 | BOLA real en `transparencia.revocarCertificado` corregido + 4 huecos | `./gradlew :servicios:transparencia:integrationTest --tests '*CU75*'` y `webTest --tests '*ReputacionControllerWebTest*'` | CU75RechazosTest 7/7, CU75Test 9/9, web 14/14; el test nuevo FALLA sin el arreglo (`evidencia/h2s1m1-transparencia-bola-certificado.txt`) |
| H2.S1.M2 | `tarifas`: 403/401 por permiso en 5 operaciones | `./gradlew :servicios:tarifas:webTest --tests '*ComisionesControllerWebTest*' --tests '*TarifasControllerWebTest*' --tests '*ParametrosWebTest*'` | BUILD SUCCESSFUL |
| H2.S1.M3 | BOLA real en `grupos.consultarActividad` (CU-16) corregido | `./gradlew :servicios:grupos:webTest --tests '*ActividadEnGruposWebTest*'` | BUILD SUCCESSFUL, 5 tests (`evidencia/h2s1m1-grupos-actividad-bola.txt`) |
| H5.S1.M1 | Decisiones S1 (CU-93 se conserva) y S2 (clave del anunciante) registradas | lectura del PLAN | supuestos «a confirmar con Pablo» |

## A medias
### H2.S1.M4 — Matriz negativa (67 huecos)
- Qué anda: huecos 76→67 (`transparencia` 0, `tarifas` 1); tope bajado; dos BOLA reales corregidos.
- Qué no anda: 67 huecos; varios tienen la prueba tras un helper que el escáner estático no reconoce (`CU58DescargarExportacion` ya valida solicitante; `conversaciones` usa `ConversacionNoVisible`).
- Qué falta exactamente: escribir o etiquetar las pruebas de `publicidad` (21), `identidad` (13), `conversaciones` (8), `erp`/`cumplimiento`/`auditoria` (5 c/u), `grupos` (7), `organizador` (2), `tarifas` (1).
- Dónde quedó: rama de arriba, compila.

### H3.S1.M1 — Lecturas de dueño (H1.S2.M2)
- Qué anda: decisión y molde registrados. Qué no anda: `diasMora`/`montoInvolucrado`/posiciones/`deducciones` siguen en los contratos. Qué falta: el contrato nuevo de H3.S2.M1/H3.S3 (sesiones dec6 hermanas sobre los mismos archivos) y retirar esos campos con versión nueva. Dónde quedó: sin cambios de código.

### H4.S1.M1 — Cuenta 9.x (H2.S1.M3/M8/M9)
- Qué anda: decisión S3 registrada. Qué no anda: `RESERVA_RESPALDO` sigue. Qué falta: que H3.S3.M1/M4 definan la cuenta del fondo en el plan de cuentas (97.5.4); luego el renombre en tres servicios. Dónde quedó: sin cambios de código.

### H5.S1.M2 — Clave del anunciante en `publicidad` (S2)
- Qué anda: decisión registrada. Qué no anda: el anunciante `ORGANIZADOR` sigue colgando de `organizador_id`. Qué falta: renombre en `modelo.py`, DDL/jOOQ/clientes, puerto `Organizadores` → `grupos`, ~10 pruebas. Dónde quedó: sin cambios de código.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H5.S1.M3 | BLOQUEADO | `CONTRAER_*` con respaldo restaurado y conteo previo: acción destructiva sobre TEST/producción, la aplica Pablo (97.3.6) |
| (dec2-correcciones-resto) H1.S1.M4 | A MEDIAS | `docker compose ps` con las 17 imágenes: máquina con acceso a `quay.io` (no se intentó la construcción: `docker build` no hereda el proxy de este contenedor) |
| (plan-correcciones) H2.S1.M5 | A MEDIAS | `DROP COLUMN` con respaldo verificado (Pablo); bóveda `docs/Modelos` (regenerar da 181 archivos y empeora `verificar_boveda.py` 4→6 fallas por cifras de planes: se revirtió) |

## Evidencia
Carpeta `evidencia/`: `h1s1m1-compose.txt`, `h1s1m2-verificar-criterios.txt`, `h2s1m1-transparencia-bola-certificado.txt`, `h2s1m1-grupos-actividad-bola.txt`, `gates-generadores.txt`, `gates-barrido.txt`.
```text
CU75RechazosTest (sin el arreglo) -> FAILED: AssertionError: Expecting code to raise a throwable.
CU75RechazosTest tests=7 failures=0 · CU75Test tests=9 failures=0 (con el arreglo)
verificar_criterios.py -> Sin divergencias entre la boveda y el codigo.
verificar_matriz_negativa.py -> TOTAL con=216 huecos=67
```

## No cubierto
- No se ejercitó extremo a extremo (gateway + servicios vivos): `nucleo-financiero` cerrando una billetera contra el `grupos` nuevo se razonó leyendo `MovimientosDeLaBilletera.cerrar` (`titular = ctx.usuarioId()`), no se corrió.
- `revocar` ya no sirve para el derecho de supresión (CU-07) hecho por un actor de sistema: el javadoc lo mencionaba pero no existe ningún llamador en el repo; si aparece uno, necesita su propia vía.
- Sin pruebas de cliente (Angular/Flutter); el cambio de contrato solo agrega un `403` documentado.
- Regla 98.8 (duplicado, caída del dependido, traza): no aplica, no se agregaron saltos.

## Desvíos del plan
- Se descartó `H2.S1.M1` original («huecos de `conversaciones`, `grupos`, `organizador`, `auditoria`»): al leerlos, varios ya validan propiedad y el escáner no lo ve; se priorizó buscar BOLA reales (dos encontrados).
- H3 y H4 pasaron de «evaluar» a A MEDIAS con la razón: dependen de sesiones hermanas.

## Riesgos residuales
- `consultarActividad` ahora exige ser el titular: si algún llamador de servicio con token de servicio lo usa, recibe 403 (falla cerrado en `participaEnGrupoActivo`: `orElse(true)`). El único consumidor del repo es el cierre de billetera con el token de la persona.

## Decisiones y ambigüedades (a confirmar con Pablo)
| # | Supuesto | Confirmar con |
|---|---|---|
| S1 | CU-93 se conserva (cambia el sujeto a «administrador del grupo»), por la regla 91.4 | Pablo |
| S2 | El anunciante de `publicidad` tipo `ORGANIZADOR` se identifica por el usuario creador del grupo con KYC aprobado | Pablo |
| S3 | Cuenta propia del fondo de garantía en lugar de `RESERVA_RESPALDO`/9.x; su clasificación contable la fija H3.S3 | Pablo y contabilidad |
