# Reporte — arreglos de dinero 2 (PR #1214), sobre la séptima

> **AVANCE: 5 / 8 — 62,5 %.**

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-arreglos-dinero-2-20261227`
- Peldaño del trabajo (regla 30): `WRITTEN` para la app (solo análisis estático); `TESTED` para servidor y web. **No está para marcar listo:**
  faltan las pruebas que piden Docker, las de la app y los e2e.

## Completado

| ID | Qué se logró | Comando | Resultado |
| --- | --- | --- | --- |
| H1.S1.M1 | Unida la séptima (`d678046aa`), conservando las dos partes. Lo propio subió a identidad **2.45.0** y nucleo-financiero **3.57.0** | `git merge d678046aa` | `e81c61172` |
| H1.S1.M2 | Servidor sin contenedor, en verde | `gradlew … test webTest testBarrido spotlessCheck` | identidad 375 + 287 + 4; nucleo 321 + 256 + 4; comun-web 146; comun-dominio 252; 0 fallos |
| H1.S1.M3 | Gates y generados | `scripts/verificar_*.py`, `bash scripts/regenerar.sh` | `18 scripts, 0 en rojo`; `Todo al dia: no cambio ningun archivo generado.` |
| H1.S1.M4 | `desdeCuando` con su prueba | `ng test --include=src/fecha/fecha.spec.ts` | `Tests 33 passed (33)` |
| H1.S1.M5 | Cada arreglo del servidor, quitado, pone su prueba en rojo | ver Evidencia | 6 de 6 |

De paso, para que la unión compile y pase los gates:

- `BaseDeAvisosDelExpediente.constancia` era `private` y la usa la subclase: `notificaciones` no compilaba sus pruebas. **Viene así en
  `d678046aa`**, así que la séptima tiene el mismo error.
- `tablas-de-compras.spec.ts` pasaba las 200 líneas (208): las facturas van en `tabla-de-facturas.spec.ts`, sin cambiar ninguna prueba.
- Faltaba una prueba del minuto separado: quitando `DEL_MISMO_LADO`, las 26 pruebas que había seguían en verde. Se agregó
  `cadaLadoConSuMinuto` en `CodigoPorOperacionRepositorioTest`.

## A medias

### H1.S1.M6 — `contractTest` e integración completos

- **Qué anda:** corridas contra PostgreSQL 16 local con `APORTAYA_TEST_DB_URL`, sin contenedor, una base sintética nueva por módulo:

| Módulo | Corridas | Verdes | Sin Docker (directo o en cascada) | Otros |
| --- | --- | --- | --- | --- |
| identidad | 802 | 759 | 42 | 1 (`CU181…`, verde con `TZ=UTC`) |
| nucleo-financiero | 1.364 | 1.000 | 363 | 1 (`CU50Test`, 8/8 solo y con `TZ=UTC`) |
| grupos (`*CU63*`) | 33 | 33 con `TZ=UTC` | 0 | con hora local, 1: compara husos distintos |
| aportes (`QuienDeLaCuota…`) | 2 | 2 | 0 | 0 |
| notificaciones (`*AvisosDe*`) | 94 | 5 | 89 | 0 |
| `contractTest` identidad / nucleo | 26 / 47 | 25 / 46 | 1 / 1 | 0 |

- **Qué no anda:** todo lo que levanta un contenedor no se ejecutó (Docker apagado por pedido del dueño).
- **Qué falta:** la CI con Docker sobre esta rama.
- **Dónde quedó:** código subido; compila.

## Pendiente

| ID | Estado | Qué lo destraba |
| --- | --- | --- |
| H1.S1.M7 | TODO | Generar los `.g.dart` de `clientes/dart` (build_runner) y correr `flutter test` completo; la captura de `fallo_del_aporte.dart` pide simulador, no permitido ahora |
| H1.S1.M8 | TODO | e2e de `portal-socios` (`e2e/portal.e2e.ts`, `e2e-test/retiro-con-segundo-factor.e2e.ts`): piden navegador |

## Evidencia

Arreglo quitado → prueba (cada archivo se restauró byte a byte; `git status` limpio de código de producto):

```text
candado  EnvioDelCodigoDeIngreso     tests,fail = 1,1    dos pedidos a la vez … dejan un codigo vivo FAILED
lado     CodigosDeDesafioEnBase      tests,fail = 27,1   entrar y confirmar no se hacen esperar … FAILED
sesion   OperacionAConfirmar         tests,fail = 6,2    el mismo pedido desde otra sesion … FAILED
desde    CierreDeIntento             tests,fail = 9,1    … se le dice desde cuándo puede pedirlo FAILED
cuenta   ConfirmacionDeCuentaDelNeg. tests,fail = 3,2    rechaza un código de otra cuenta … FAILED
ligadura LigaduraDeRetiro            tests,fail = 9,1    los propositos nuevos sin ligadura … FAILED
```

Web, después de la unión (tras generar clientes, tokens y el simulado):

```text
backoffice  typecheck 0 · eslint 0 · Test Files 366 passed · Tests 2706 passed   (sin *.a11y.spec.ts)
portal      typecheck 0 · Test Files 30 passed · Tests 197 passed
movil       dart analyze: No issues found!
```

## No cubierto

- `flutter test`: los tres archivos tocados no cargan sin los `.g.dart` (`Error when reading '…/aportado_de_un_participante.g.dart'`).
  Las 95 pruebas de la cuota en verde son de **antes** de unir la séptima.
- Accesibilidad del backoffice (`*.a11y.spec.ts`), e2e y capturas.
- Las mutaciones del portal (5), backoffice (2) y app (6) son de antes de la unión; no se repitieron.
- Pruebas de `cumplimiento`, `garantia`, `publicidad` y los demás módulos que solo cambia la séptima.

## Desvíos del plan

- Las pruebas con base corrieron contra el PostgreSQL local y no contra Testcontainers (lo permite `ComoElServicio`).
- `integrationTest` no estaba pedido; se corrió porque `test` no incluye las pruebas de repositorio ni de caso de uso.

## Riesgos residuales

- En una máquina fuera de UTC fallan comparaciones de `OffsetDateTime` en `grupos` y el orden en `CU181`; no son de esta rama.
- `SOCIOS_RETIROS_HABILITADOS` sigue apagado. No cambia qué operaciones piden código.

## Decisiones y ambigüedades

- La séptima ya usaba identidad 2.43.0 y 2.44.0 y nucleo-financiero 3.56.0 para otros cambios: las notas propias pasaron a 2.45.0 y 3.57.0.

## Despliegue

Esquema de la séptima → portal de negocios → `identidad` 2.45.0 → `nucleo-financiero` 3.57.0 → app. `SOCIOS_RETIRO_EXIGIR_LIGADO` queda
fijo en `true`. El cambio de cuenta desde el portal todavía no tiene pantalla. La app necesita `aportes` 4.16.0.
