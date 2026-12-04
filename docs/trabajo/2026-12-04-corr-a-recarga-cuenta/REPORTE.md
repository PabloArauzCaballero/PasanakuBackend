> **AVANCE: 32 / 32 — 100 %.** Las 32 microtareas del plan están en HECHO. **Nada está verificado en TEST real** (ver Pendiente): el plan no tiene una microtarea para eso porque la ejecuta la orquestadora después del merge.

# Reporte — CORR-A: recarga con «Simular pago» (H1) y cuenta de cobro en el perfil (H2), con las correcciones de REV-A (H4)

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/corr-a-recarga-cuenta` · PR: #591 a `dev`, sin mergear. Título: «CORR-A: Simular pago (causa R-UIF-04 demostrada en réplica de TEST) y cuenta de cobro en el perfil».
- Revisión: REV-A dio FAIL en la pasada 1 (2 Altas, 4 Medias, 6 Bajas) y en la pasada 2 (2 Altas nuevas: R-A-13 Postman, R-A-14 goldens fuera del repo); `REVISION.md` en `origin/claude/rev-a-recarga-cuenta`). Se corrigió todo salvo R-A-12, que queda declarado como riesgo residual (H4).

## Peldaño de evidencia (regla 30)

| Área | Peldaño | Respaldo |
|---|---|---|
| H1 · datos de TEST | `TESTED` en una réplica de TEST (PostgreSQL 16 real armado como TEST: rojo, control y verde) | En TEST real se observó la condición: `fila_sintetica=0 bob_usd_total=0 convierte_hoy=no` (`evidencia/r-a-06-estado-en-test.txt`). El guion todavía no se aplicó allá. |
| H1 · app | `TESTED` | Widget y unidad, cada uno con su rojo antes de corregir. |
| H2 · backend | `TESTED` | Web 111, unidad 68, integración contra PostgreSQL real con Testcontainers: `CU18VerificacionDePruebaTest` 8/8. |
| H2 · app | `TESTED` + prueba visual | Goldens en Linux, 3 anchos × 2 temas, mirados; `meetsGuideline` en 6 estados × 2 temas. |
| **Trabajo** | **`TESTED`** | No llega a `VERIFIED`: falta el recorrido en TEST y en el teléfono. |

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las rutas existen en TEST (401 sin token) | `bash sondear.sh …` | PASS · `evidencia/h1-repro-publico.txt` |
| H1.S1.M2 | Rojo: al volver a «Recargar» aparecía la orden anterior | `flutter test …pantalla_recargar_test.dart` contra origin/dev | FAIL esperado · `evidencia/h1-rojo-widget.txt` |
| H1.S1.M3 | Rojo en la réplica: sin tipo de cambio, el COMMIT falla con R-UIF-04; el control pasa | `psql -f evidencia/h1-repro-uif.sql` / `h1-control-uif.sql` | `evidencia/h1-rojo-uif.txt` |
| H1.S2.M1 | Volver a «Recargar» empieza una recarga nueva | `flutter test` de la recarga | PASS · `evidencia/h1-verde-widget.txt` |
| H1.S2.M2 | Semilla dev/20 y guion de TEST idempotente | `tipo_cambio_test.sh` ×2 | PASS, «cambios: 0» · `evidencia/h1-semilla-tc.txt` |
| H1.S2.M3 | Con la semilla, el COMMIT pasa (réplica) | `psql -f evidencia/h1-verde-uif.sql` | PASS · `evidencia/h1-verde-uif.txt` |
| H1.S2.M4 | Doble toque: un solo pedido en la app y una sola acreditación en el servidor | widget + `CU10QrDinamicoTest` (Testcontainers) | PASS 6/6 · `evidencia/r-a-01-integracion.txt` |
| H2.S1.M1 | Descubrimiento | — | `evidencia/h2-descubrimiento.md` |
| H2.S1.M2 | entregas 2.13.0, aditivo | `compileJava` | PASS |
| H2.S1.M3 | Lectura enmascarada con rastro | web + integración | PASS · `evidencia/r-a-01-integracion.txt` |
| H2.S1.M4 | Verificador de prueba y guardia de producción | Guardia 6/6 + integración 8/8 | PASS · `evidencia/r-a-01-integracion.txt` |
| H2.S1.M5 | Matriz negativa 401/403/404/422 | `webTest` | PASS 111/111 |
| H2.S2.M1 | Adaptador real | `cobro_adaptador_test.dart` | PASS |
| H2.S2.M2 | «Mi cuenta de cobro» | `mi_cuenta_de_cobro_test.dart` | PASS |
| H2.S2.M3 | Fila del perfil | widget + navegación | PASS |
| H2.S2.M4 | «Cobrar mi turno» no vuelve a pedir la cuenta | `cobrar_mi_turno_test.dart` | PASS |
| H2.S2.M5 | Goldens en Linux | `docker run … pasanaku-flutter-linux:3.44.8 flutter test --update-goldens` (2.ª corrida sin update: verde) | PASS · `evidencia/r-a-02-04-goldens-linux.txt` |
| H3.S1.M1 | Pirámide | ver los archivos | PASS · `evidencia/h3-piramide.txt` + `evidencia/r-a-piramide-movil.txt` (77 verdes, `dart analyze --fatal-infos` sin hallazgos) |
| H3.S1.M2 | PR | `gh pr create` | #591 |
| H4.M1 · R-A-01 | Integración corrida | `integrationTest` de entregas y nucleo | PASS 8 + 6 · `evidencia/r-a-01-integracion.txt` |
| H4.M2 · R-A-02 | Goldens del perfil regenerados en Linux y mirados (cambian los de 600 dp claro y oscuro: aparece la sección «Tu cobro») | Docker sobre una copia del worktree | PASS |
| H4.M3 · R-A-03 | La clave se cierra aunque se salga con el pedido en vuelo | `flutter test test/unidad/recarga_salir_en_vuelo_test.dart` | Rojo `UnmountedRefException` → verde · `evidencia/r-a-03-en-vuelo.txt` |
| H4.M4 · R-A-04 | Goldens de «Mi cuenta de cobro» (hoy en `apps/movil/test/goldens/imagenes/corr_a_mi_cuenta_de_cobro/`, ver R-A-14) en 360/768/1280 × claro/oscuro, más «sin cuenta» en los dos temas, mirados; `meetsGuideline` (contraste, área táctil, etiqueta) en carga, vacío, pendiente, en espera, lista y error | Linux | PASS |
| H4.M5 · R-A-05 | Este reporte: lo no corrido ya no figura como PASS | — | — |
| H4.M6 · R-A-06 | Estado real de TEST registrado; título del PR al peldaño real | — | `evidencia/r-a-06-estado-en-test.txt` |
| H4.M7 · R-A-07 | Guardas con `/bin/bash` 3.2 y UTF-8: exit 5 con el motivo, para perfil `production` y para la base marcada `production` | ensayo con un contenedor alpine de perfil y la base desechable | PASS · `evidencia/r-a-07-08-guardas.txt` |
| H4.M8 · R-A-08 | `ON CONFLICT` sobre la clave natural: con otra cotización de la misma fecha, «cambios: 0» y exit 0 | mismo ensayo | PASS |
| H4.M9 · R-A-09 | EN_REVISION se muestra «En revisión» y sin «Validar» | widget | PASS |
| H4.M10 · R-A-10 | Dos validaciones simultáneas del mismo titular: sin error, una sola principal (se bloquean las cuentas del titular) | `CU18VerificacionDePruebaTest.concurrencia` | PASS |
| H4.M11 · R-A-11 | Barril Dart de entregas regenerado y versionado | — | commit 1743f5b47 |
| H4.M12 · R-A-13 (pasada 2) | Colección y humo de Postman de entregas 2.13.0 regenerados; el check «Contratos y clientes generados» ya no diverge | `python3 scripts/generar_postman.py && git diff --exit-code -- postman/` | PASS (sin divergencia) |
| H4.M13 · R-A-14 (pasada 2) | Los 8 goldens de «Mi cuenta de cobro» pasan a la carpeta versionada `apps/movil/test/goldens/imagenes/corr_a_mi_cuenta_de_cobro/` (antes quedaban en `evidencia/**/*.png`, que `.gitignore` ignora); regenerados en Linux sobre una copia nueva | corrida SIN `--update-goldens` sobre `git archive HEAD` (7a3be9332) | PASS +20, 0 fallas · `evidencia/r-a-14-goldens-checkout-limpio.txt` |

## A medias
Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Recorrido en TEST real (H1 y H2) | **BLOCKED**: espera el merge y el despliegue | La orquestadora aplica `tipo_cambio_test.sh` en el VPS (el `--estado` ya dio `convierte_hoy=no`), despliega entregas (que trae `application-local.yml` nuevo) y Pablo prueba en el teléfono con un build que lleve `--dart-define=PAGOS_DE_PRUEBA=true`. |

## Evidencia
Índice de `evidencia/`:
- H1: `h1-repro-publico`, `h1-rojo-uif`, `h1-control-uif`, `h1-verde-uif`, `h1-rojo-widget`, `h1-verde-widget`, `h1-semilla-tc`.
- H2: `h2-descubrimiento`, `h2-entregas-tests`, `h2-sql-entregas`, `h2-movil-piramide`, `h3-piramide`.
- REV-A: `r-a-01-integracion`, `r-a-02-04-goldens-linux` (corrida de la pasada 1; las imágenes de ese entonces quedaron en una ruta ignorada), `r-a-14-goldens-checkout-limpio`, `r-a-03-en-vuelo`, `r-a-06-estado-en-test`, `r-a-07-08-guardas`, `r-a-piramide-movil`.

```text
$ gradle integrationTest  → CU18VerificacionDePruebaTest 8/8 · CU10QrDinamicoTest 6/6 · BUILD SUCCESSFUL
$ flutter test recarga_salir_en_vuelo (sin corrección) → UnmountedRefException; (con corrección) → All tests passed
$ /bin/bash 3.2 tipo_cambio_test.sh, perfil production → «ERROR: nucleo-financiero corre con el perfil «production»…» exit=5
$ TEST real --estado → fila_sintetica=0 bob_usd_total=0 convierte_hoy=no
```

### Dinero (regla 91.6)

| Punto | Estado | Respaldo |
|---|---|---|
| 1. Asientos | PASS en integración | `CU10QrDinamicoTest.simularElPagoAcreditaUnaSolaVezYElAsientoCuadra`: débitos = créditos. En TEST: BLOCKED (sin desplegar). |
| 2. Idempotencia | PASS | Servidor: el mismo test, una transacción. App: un pedido ante doble toque, y la clave se cierra con el pedido en vuelo. |
| 3. Cuadre | PASS en integración | Mismo test. En TEST: BLOCKED. |
| 4. Reversa | No aplica | No hay operación nueva de dinero. |
| 5. Redondeo | No aplica | El tipo de cambio sintético solo alimenta el umbral UIF. |

### Seguridad (regla 90.6)

| Riesgo | Estado | Respaldo |
|---|---|---|
| La validación simulada en producción | PASS | `GuardiaDeVerificacionDePruebaTest`; 404 sin el doble (web y unidad). |
| Una cuenta ajena | PASS | 422 en web; en integración la cuenta sigue PENDIENTE. |
| Sin token o sin permiso | PASS | 401 / 403. |
| Número completo a la vista | PASS | Solo se muestra el enmascarado (web e integración). |
| Cambio de cuenta + desembolso inmediato | PASS | En integración, `bloqueada_hasta` > ahora + 23 h y la nueva queda como principal. El desembolso a una cuenta en espera lo bloquea la base (`fn_des_cuenta_no_apta`); este trabajo no lo modificó. |

**Riesgo residual (R-A-12):** un despliegue real con el perfil `local` expondría la autovalidación. Es el mismo patrón que `RecargasProveedorLocal`; la guardia solo cubre `production`.

## No cubierto
- CI del #591 (run 47257633157, commit 6b133815a): todo verde salvo «Release iOS (macOS)», paso «release-ios · deep link (simulador)». Falla `deep_link_test 02` porque no encuentra el texto «Invitación al grupo» en 10 s. Lo clasifico como `ENVIRONMENT`/ajeno, no como causado por este PR: este PR no toca invitaciones ni deep links, y el mismo paso falla en la rama de CORR-D (run 47254968610), que tiene otros cambios. En ese paso, `dev` pasó el 2026-12-03 (47203515787). No lo reintenté para no tapar un intermitente; tiene que mirarlo quien sea dueño del e2e de iOS.
- TEST real y el teléfono (BLOCKED, ver Pendiente).
- `ArranqueTest` de entregas no se corrió.
- Los ejemplos de Prism para las dos operaciones nuevas no existen.
- En 1280 dp la pantalla ocupa todo el ancho: el ancho máximo de escritorio es del shell (CORR-D).
- Los goldens se generaron sobre una copia del worktree: `docker run` sobre el árbol real reescribe `.dart_tool` con rutas de Linux.

## Desvíos del plan
- Con Docker caído, la primera vuelta reprodujo H1 con `psql` (réplica). Cuando Docker volvió (la orquestadora liberó el disco), se corrió la integración Java.
- Goldens generados sobre una copia del worktree, como indicó la orquestadora.
- `cobrar_mi_turno_test` describe el build de producción.
- `seccion_de_cuenta.dart` se partió para respetar el tope de 200 líneas.
- Cambios mínimos en `pantalla_perfil.dart` (CORR-B) y en `acceso_a_rutas.dart`.

## Riesgos residuales
- R-A-12 (arriba).
- Si se carga una cotización real con una fecha posterior a 2026-01-01, gana esa: es lo correcto.
- Los barriles de `nucleo-financiero` y `organizador` siguen desfasados desde antes; no los tocó este PR.

## Decisiones y ambigüedades
Las cinco que hay que confirmar con Pablo:
- A-CA1: «Subir QR» se refiere a Recargar → Simular pago.
- A-CA2: el enfriamiento de 24 h ya estaba definido en el repo; no se inventó.
- A-CA3: la cuenta de cobro es la principal; el tope de 3 cuentas no cambia.
- A-CA4: en TEST la valida el doble y no queda fila de operador. La terminación `0000` → RECHAZADA es sintética.
- El tipo de cambio de TEST es sintético (valor de dev/01, no del BCB).

## Procesos al cerrar
- PostgreSQL desechable en :55433: detenido.
- Contenedor alpine del ensayo: borrado.
- Nada en background.
