# Reporte — Triple factor exigido por el servidor en todos los caminos de emisión de sesión de operador

> **AVANCE: 6 / 6 — 100,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s2-triple-factor-20261225` (desde `dev` 383b5cdb)
- Corresponde a la fila H2.S1.M1 de `docs/trabajo/2026-12-13-cierre-backoffice/PLAN.md` (esa fila la actualiza otra sesión; acá no se editó).
- Peldaño de evidencia alcanzado: **TESTED** (dirigidos + regresión del módulo contra PostgreSQL real). No llega a VERIFIED: no hay recorrido real en TEST ni con Kong por delante.

## Qué faltaba (descubrimiento)
#960 exigía contraseña + código de correo + TOTP para SUPER_ADMIN solo en `POST /sesiones`. En identidad hay **dos** caminos que firman un token de acceso, y `EmitirAcceso` es el único que llama a `EmisorDeAcceso.emitir`:

| Camino | Antes | Ahora |
|---|---|---|
| `POST /sesiones` → `CU04Autenticar` → `EmitirAcceso` | triple factor (#960) | igual + defensa en `EmitirAcceso` |
| `POST /sesion/refrescar` → `RenovarSesion` → `EmitirAcceso` | **sin control de SUPER_ADMIN** | revoca la sesión y no firma |

Brecha demostrada: los permisos se calculan al firmar (ADR-024). Un operador que abrió sesión con dos factores y **después** recibe SUPER_ADMIN seguía renovando tokens de SUPER_ADMIN hasta 8 h (`vigencia-sesion: PT8H`) sin probar nunca los tres factores. El kill-test lo confirma: con la comprobación desactivada, el caso principal falla (`evidencia/kill-test.txt`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `UsuarioRepositorio.superAdminOtorgadoTrasIniciar(usuario, sesion)`: asignación SUPER_ADMIN vigente con `otorgada_en > sesion.iniciada_en` de esa sesión del titular | `integrationTest --tests *CU04TripleFactorRenovacion*` | PASS 5/5 · `evidencia/regresion.txt` |
| H1.S1.M2 | `RenovarSesion` revoca la sesión (`motivo_revocacion = 'TRIPLE_FACTOR_REQUERIDO'`) y rechaza, por lo que sale 401 AP-SES-01, se borra la cookie y no se emite un refresh sucesor | ídem + kill-test | PASS; sin el cambio: FAIL · `evidencia/kill-test.txt` |
| H1.S1.M3 | `EmitirAcceso` no firma sobre una sesión anterior a la elevación (`SinContextoDeSesion` → 401) | ídem, también con `-Paportaya.pruebas.rol=svc_identidad` (RLS forzada) | PASS |
| H1.S1.M4 | Matriz web del refresco rechazado (401, sin acceso, cookie borrada): el controlador no cambió y la cubren `SesionControllerWebTest.rechazado`/`sinCookie` | `webTest` | PASS 227/227 |
| H1.S1.M5 | Contrato (comentario en `identidad.yaml`, sin cambio de forma ni de código) + bóveda CU-04 (5 escenarios gherkin + sección) | `verificar_criterios.py`, `verificar_boveda.py`, derivados sin diff | PASS · `evidencia/gates.txt` |
| H1.S2.M1 | Regresión de identidad | `test`, `webTest`, `contractTest`, `testBarrido`, `integrationTest` | 260 / 227 / 22 / 3 / 457, 0 fallos, 0 omitidas |

Los tres niveles de la prueba nueva (`CU04TripleFactorRenovacionTest`, PostgreSQL real):
- **Correcto:** la sesión abierta antes del SUPER_ADMIN se revoca y no recibe token; la que se abrió ya con el rol renueva y su token trae `SUPER_ADMIN`.
- **Límite:** un SUPER_ADMIN otorgado después pero ya revocado, o ya vencido, no bloquea (renueva sin el rol).
- **Inválido:** que se le otorgue SUPER_ADMIN a otra persona no afecta una sesión ajena.

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 (plan de cierre-backoffice) | TODO, no es de este trabajo | Recorrido real de alta y firma con correo/TOTP en TEST tras desplegar |

## Evidencia
- `evidencia/regresion.txt`: conteos de JUnit por corredor y la corrida con el rol `svc_identidad`.
- `evidencia/kill-test.txt`: la prueba nueva falla sin el cambio de producción.
- `evidencia/gates.txt`: seguridad, matriz negativa (321, 0 huecos), criterios, gateway, pruebas web, bóveda, derivados y spotless.

```text
test: tests=260 skipped=0 failures=0 errors=0
webTest: tests=227 skipped=0 failures=0 errors=0
contractTest: tests=22 skipped=0 failures=0 errors=0
testBarrido: tests=3 skipped=0 failures=0 errors=0
integrationTest: tests=457 skipped=0 failures=0 errors=0
```
- Artifact de capturas: ninguno (sin cambio visual).

## No cubierto
- No hubo recorrido contra el servicio desplegado ni con Kong delante. La ruta de Kong no cambió (`generar_gateway.py --verificar` PASS) y la tasa de `/sesion` ya venía de #960.
- El camino de `EmitirAcceso` en el ingreso (`POST /sesiones`) solo se dispara si el rol se otorga entre el COMMIT de CU04 y la firma, una carrera de milisegundos. Lo cubre la misma consulta que se probó en el refresco; la carrera en sí no se reprodujo.
- No se probó el backoffice. Ante el 401 del refresco hace lo de siempre: vuelve al ingreso.

## Desvíos del plan
- Se agregó al alcance `docs/CasosDeUso/CU-04 …md`, porque el gate `verificar_criterios.py` exige el gherkin de cada `@DisplayName` nuevo.
- La explicación en el OpenAPI quedó como comentario YAML y no en `description`. La `description` se propaga a `apps/backoffice/.../operaciones.json` y a `servicios/auditoria/.../catalogo-operaciones.json` (fuera de alcance). La versión sigue en 2.6.0 porque no cambian ni la forma ni el código del 401. Subirla obligaría a regenerar `catalogo-servicios.json` de auditoría.
- Entorno: Docker no estaba iniciado. La primera corrida de `integrationTest` dio 86 fallos, todos ENVIRONMENT ("Could not find a valid Docker environment" o su cascada, 0 por aserción). Se levantó `dockerd` y se repitió en verde. Para jOOQ y los dirigidos se usó un PostgreSQL 16 efímero en 127.0.0.1:5433.

## Riesgos residuales
- **A1:** una sesión de SUPER_ADMIN abierta **antes del despliegue de #960** (con dos factores, siendo ya SUPER_ADMIN) no se distingue sin una columna nueva en `identidad.sesion`. Sigue viva hasta 8 h después del despliegue, o hasta 15 min de inactividad de operador. Mitigación propuesta, fuera de alcance (`sql/**`): guardar en `sesion` los factores acreditados, o revocar en masa las sesiones de SUPER_ADMIN al desplegar.
- El control vive en la aplicación. Un disparador en `sql/40_reglas` (como R-SEG-10) lo haría invariante de base (regla 91.2). Queda propuesto, no hecho.

## Decisiones y ambigüedades
- **A2 (confirmar con Pablo):** el criterio es `otorgada_en > sesion.iniciada_en`. Un SUPER_ADMIN revocado y vuelto a otorgar durante la sesión también la pierde, es decir, falla cerrado.
- **A1 (confirmar con Pablo):** si hace falta revocar en masa al desplegar.
- No se tocó `apps/backoffice/**` ni el PLAN de cierre-backoffice.

## Seguridad (regla 90.6)
- Amenaza: escalada a SUPER_ADMIN sobre una sesión que no acreditó los tres factores, por ejemplo una cuenta de operador comprometida con dos factores a la que alguien le otorga el rol.
- Control: `ElevacionASuperAdmin` (`servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/ElevacionASuperAdmin.java`), usado por `RenovarSesion.renovar` y `EmitirAcceso.ejecutar`.
- Test negativo: `CU04TripleFactorRenovacionTest`, PASS 5/5, también con RLS real.
- Riesgo residual: A1.
