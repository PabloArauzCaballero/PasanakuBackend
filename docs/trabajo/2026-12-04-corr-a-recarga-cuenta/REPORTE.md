> **AVANCE: 15 / 19 — 78,9 %.**

# Reporte — CORR-A: recarga con «Simular pago» (H1) y cuenta de cobro en el perfil (H2)

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/corr-a-recarga-cuenta` (desde `origin/dev` c18e6901f) · PR: #591 a `dev` (sin mergear)
- Peldaño (regla 30): H1 datos de TEST `TESTED` contra PostgreSQL 16 real armado como TEST (rojo, control y verde; no aplicado en TEST). H1 app `TESTED`. H2 backend `TESTED` (web + guardia); persistencia Java `WRITTEN` (integración escrita, no corrida) con las mismas sentencias verificadas en SQL real con el rol del servicio. H2 app `TESTED`. Trabajo: `TESTED` con la persistencia Java de H2 en `WRITTEN`. Nada `VERIFIED` en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Rutas de recarga existen en TEST (401 sin token) | `bash sondear.sh …` | PASS · evidencia/h1-repro-publico.txt |
| H1.S1.M2 | Rojo: volver a «Recargar» mostraba la orden anterior | `flutter test test/widget/pantalla_recargar_test.dart` contra origin/dev | FAIL esperado · evidencia/h1-rojo-widget.txt |
| H1.S1.M3 | Rojo: sin tipo de cambio el COMMIT falla con R-UIF-04; control pasa | `psql -f evidencia/h1-repro-uif.sql` / `h1-control-uif.sql` | evidencia/h1-rojo-uif.txt |
| H1.S2.M1 | Volver a «Recargar» empieza una nueva | `flutter test` recarga + idempotencia | PASS 17/17 · evidencia/h1-verde-widget.txt |
| H1.S2.M2 | Semilla dev/20 + guion TEST idempotente | `tipo_cambio_test.sh` ×2 | PASS «cambios: 0» · evidencia/h1-semilla-tc.txt |
| H1.S2.M3 | Con la semilla, COMMIT | `psql -f evidencia/h1-verde-uif.sql` | PASS · evidencia/h1-verde-uif.txt |
| H2.S1.M1 | Descubrimiento | — | evidencia/h2-descubrimiento.md |
| H2.S1.M2 | entregas 2.13.0 aditivo | `:servicios:entregas:compileJava` | PASS |
| H2.S1.M5 | Matriz negativa 401/403/404/422 | `:servicios:entregas:webTest` | PASS 111/111 · evidencia/h2-entregas-tests.txt |
| H2.S2.M1 | Adaptador real (5 casos) | `flutter test test/pasanaku/cobro_adaptador_test.dart` | PASS · evidencia/h2-movil-piramide.txt |
| H2.S2.M2 | «Mi cuenta de cobro» (7 casos) | `flutter test test/pasanaku/mi_cuenta_de_cobro_test.dart` | PASS |
| H2.S2.M3 | Fila del perfil + perfil + navegación | widget + `test/navegacion` | PASS · evidencia/h3-piramide.txt |
| H2.S2.M4 | Cobrar mi turno no vuelve a pedir la cuenta | `flutter test test/pasanaku/cobrar_mi_turno_test.dart` | PASS |
| H3.S1.M1 | Pirámide dirigida | ver archivo | PASS · evidencia/h3-piramide.txt |
| H3.S1.M2 | PR a dev | `gh pr create` | #591 |

## A medias
### H1.S2.M4 — Doble toque, una sola acreditación
- Qué anda: la app manda un solo pedido ante doble toque (widget verde).
- Qué no anda/no se verificó: la mitad del servidor (`CU10QrDinamicoTest.simularElPagoAcreditaUnaSolaVez…`, existente) no corrió: Docker caído.
- Qué falta: `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU10QrDinamico*'` con Docker sano.
- Dónde quedó: sin cambios de servidor; rama compila.
### H2.S1.M3 — Lectura «mi cuenta» con rastro
- Qué anda: HTTP solo enmascarado (web verde); SQL real con svc_entregas+RLS: 1 lectura registrada, 0 ajenas visibles (evidencia/h2-sql-entregas.txt).
- Qué no: `CU18VerificacionDePruebaTest.lecturaEnmascaradaConRastro` no corrió.
- Qué falta: `./gradlew :servicios:entregas:integrationTest --tests '*CU18VerificacionDePrueba*'`.
- Dónde: ConsultarMiCuentaDeCobro.java, LecturaDelBeneficiarioRepositorio.
### H2.S1.M4 — Verificador de prueba y guardia
- Qué anda: GuardiaDeVerificacionDePruebaTest 6/6; SQL real: UPDATE con precondición (2.ª vez UPDATE 0), principal única, bitácora, CHECK y grants OK.
- Qué no: CU18VerificacionDePruebaTest (6 casos) y ArranqueTest de entregas sin correr.
- Qué falta: el integrationTest de arriba.
- Dónde: VerificacionDeCuentaDePrueba, VerificadorDeCuentaLocal, GuardiaDeVerificacionDePrueba, application-local.yml de entregas.
### H2.S2.M5 — Goldens
- Qué anda: widget tests del perfil y la pantalla.
- Qué no: goldens del perfil (h10_perfil_visual, h8_perfil_oscuro, h8_break_ui) desactualizados en CI; sin golden de la pantalla nueva.
- Qué falta: `flock /tmp/pasanaku-docker.lock docker run --rm -v "$PWD":/repo -w /repo/apps/movil pasanaku-flutter-linux:3.44.8 flutter test --update-goldens test/goldens/h10_perfil_visual_test.dart test/goldens/h8_perfil_oscuro_test.dart test/goldens/h8_break_ui_test.dart`. No se pudo comprobar si la imagen existe.
- Dónde: nada regenerado en la Mac.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Prueba contra TEST real | no hecha | Pablo: `ssh root@161.97.85.216 'bash -s -- --estado' < despliegue/ensayos/tipo_cambio_test.sh`, luego sin `--estado`; desplegar entregas y app; probar en el teléfono |

## Evidencia
(índice de evidencia/: h1-repro-publico, h1-repro-uif/control/rojo, h1-rojo-widget, h1-verde-widget, h1-semilla-tc, h1-verde-uif, h2-descubrimiento, h2-entregas-tests, h2-sql-entregas, h2-movil-piramide, h3-piramide)
```text
$ psql -f evidencia/h1-repro-uif.sql   → ERROR: R-UIF-04: no hay tipo de cambio BOB -> USD · exit=3
$ psql -f evidencia/h1-verde-uif.sql   → filas_tipo_cambio_con_la_semilla=1 · COMMIT
$ tipo_cambio_test.sh (2.ª corrida)    → [tc] cambios: 0 (idempotente)
```
Dinero (91.6): no cambia cómo se acredita; asientos/cuadre en TEST no ejercitados; idempotencia del servidor sin correr; reversa y redondeo no aplican.
Seguridad (90.6): simulada en producción → profile+propiedad+guardia+404 (GuardiaDeVerificacionDePruebaTest, sinDobleNoExiste) PASS; cuenta ajena → AP-CU18-01 + RLS (web 422, SQL UPDATE 0) PASS; sin token/permiso 401/403 PASS; número completo → solo enmascarado (soloEnmascarada, widget) PASS; cambio+desembolso → enfriamiento PT24H guardado PASS (Java sin correr). Residual: en TEST cualquiera se auto-valida (pedido); TC sintético → UIF de TEST no reportable.

## No cubierto
Integración Java (Docker); goldens (Docker); TEST real; capturas 3 anchos × 2 temas de la pantalla nueva; defines de TestFlight (`PAGOS_DE_PRUEBA=true` obligatorio); ejemplos de Prism de las dos operaciones nuevas.

## Desvíos del plan
DoD de H1.S1.M3/H1.S2.M3 con psql contra PostgreSQL 16 local (puerto 55433, apagado) en vez de Gradle; evidencia SQL sustituta parcial en H2.S1; `cobrar_mi_turno_test` describe la build de producción; `seccion_de_cuenta.dart` partido (tope 200); fila del perfil debajo de seguridad; cambios mínimos en `pantalla_perfil.dart` (CORR-B) y `acceso_a_rutas.dart`.

## Riesgos residuales
CI en rojo por goldens del perfil; si TEST ya tuviera tipo de cambio, la causa 1 no aplica allá (el `--estado` lo dice); barriles `clientes/dart` versionados sin regenerar (como en dev).

## Decisiones y ambigüedades
A-CA1 «subir QR» = Recargar→Simular pago (confirmar con Pablo). A-CA2 enfriamiento ya definido PT24H. A-CA3 la cuenta de cobro es la principal; tope 3 sin cambios (confirmar). A-CA4 en TEST verifica el doble, sin fila de operador; terminación 0000 → RECHAZADA sintética (confirmar). Tipo de cambio de TEST: valor sintético de dev/01, no BCB (confirmar). La validación simulada se apaga con `PAGOS_DE_PRUEBA`.

## Procesos al cerrar
PostgreSQL desechable 55433 detenido; nada en background; Docker sin tocar.
