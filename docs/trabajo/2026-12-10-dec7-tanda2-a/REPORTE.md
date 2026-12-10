# Reporte — dec7-tanda2-a: filas abiertas de dec6-tanda2-a, l3l5 y dec5-tanda2

> **AVANCE: 5 / 6 — 83,3 %.** Cerradas H1.S1.M1–M5. Abierta H1.S1.M6 (TODO): D25, aprobaciones, partición de `webhook_pasarela` y anexo L2; no se tocó código de esa fila.

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-tanda2-a-20261210`
- Peldaño de evidencia por área:
  - `servicios/publicidad`, `servicios/notificaciones`, `servicios/tarifas`: **TESTED** (unitarias, web con mocks e integración contra Postgres real, en verde). No es `VERIFIED`: no se ejercitó el camino HTTP real de punta a punta ni consola/red del servicio desplegado.
  - `apps/backoffice` (pantalla de parámetros): **VERIFIED con backend simulado** (E2E con `page.route`, capturas inspeccionadas). No es integración real.
  - `sql/` (modelo): aplicado a un Postgres local descartable, sin deriva (ver Evidencia). No se aplicó a TEST.
- Supuestos «a confirmar con Pablo» registrados abajo.

## Completado
| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Sorteo con entropías reveladas (dominio): quien no abre su compromiso se omite; el resultado verifica sin cambios | `./gradlew :servicios:grupos:test --tests '*EntropiaDeParticipantesTest' --tests '*DesempateSorteadoTest'` | PASS 7/0 y 5/0 · [evidencia](./evidencia/H1-M1-sorteo-entropias.txt) (solo dominio, sin endpoints ni tabla) |
| H1.S1.M2 | 4 pruebas negativas reales de publicidad (`rechazarCampana`, `entregarAnuncio`, `registrarClic`, `consumoDelPeriodo`: rol sin permiso → 403, caso de uso sin invocar); el tope de huecos de publicidad baja 21 → 17; no se tocó `EXCEPCIONES` | `./gradlew :servicios:publicidad:webTest --tests '*PublicidadControllerWebTest'` · `python3 scripts/verificar_matriz_negativa.py` | PASS `SeparacionDePermisos` 7/0 · `publicidad con=33 huecos=17` · [evidencia](./evidencia/H1-M2-matriz-publicidad.txt) |
| H1.S1.M3 | Devolución de comisión con cuatro ojos reales: dos peticiones, solicitante ≠ autorizante, ambos del token; contrato `tarifas` 3.0.0; esquema `solicitada_por` + CHECK (R-TAR-22) | `./gradlew :servicios:tarifas:integrationTest --tests '*CU33*'` · `:servicios:tarifas:webTest` | PASS CU33* 32 pruebas / 0 fallos (`CU33CuatroOjosTest` 7) · web 75/0 · [evidencia](./evidencia/H1-M3-cuatro-ojos-comision.md) |
| H1.S1.M4 | `Idempotency-Key` en servicios de apoyo: auditoría de 6 servicios; `emitirAvisoInterno` (notificaciones 1.1.0) y `publicarTarifario` (tarifas 2.1.0) pasan a idempotentes por clave, con índice único parcial; pruebas de repetición nuevas | `./gradlew :servicios:tarifas:integrationTest --tests '*CU34Test'` · `:servicios:notificaciones:integrationTest --tests '*AvisoInternoRepositorioTest' --tests '*CU80CanalPushTest'` | PASS 10/0 · 11/0 · 11/0 · [evidencia](./evidencia/H1-M4-idempotencia-apoyo.md) |
| H1.S1.M5 | Pantalla de parámetros del backoffice (CU-132): ya existía; verificada con cuatro estados (cargando, datos, vacío, error) en 3 viewports × 2 temas; defecto real corregido (valor y nivel partidos en tablet) y aserción que lo detecta | `npx playwright test e2e/visual-parametros-financieros.e2e.ts --trace off --retries=0` · `yarn typecheck` · `yarn lint` · `yarn ng test` | 17 passed · exit 0 · TODO OK · 52/0 + a11y 4/0 · [evidencia](./evidencia/H1-M5-pantalla-tarifario.md), capturas en `evidencia/M5-capturas/` |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M6 | TODO | **D25 (M9)**: retirar el organizador profesional cruza grupos, organizador, identidad, esquema y dos frontends; es trabajo en lotes, no se inició. **Aprobaciones (M10)**: decidido sin código (ver Decisiones): D7 manda, la admisión humana se conserva; falta decidir F2.L3.M15 (retirar `POST /grupos/{id}/inicio` y el sorteo manual rompe la app instalada y exige versión de contrato). **Partición de `webhook_pasarela` (M11)**: abierta a propósito, es una reescritura de datos vivos sobre TEST (acción destructiva) y no hay pasarela contratada (plazo real 24 meses). **Anexo L2 (M14)**: depende del emisor de tokens de servicio (identidad/plataforma); las 8 copias idénticas de `ClienteConCircuito` (F1.L2.M13, más 3 variantes en identidad, kyc y grupos) no se unificaron. Cuentas 9.x y cifras de disolución siguen abiertas por 97.5.4 |

## Evidencia
```text
$ ./gradlew testBarrido                                   BUILD SUCCESSFUL (exit 0; antes fallaba por 2 archivos >300 líneas: se partieron)
$ python3 scripts/verificar_criterios.py                  Sin divergencias entre la boveda y el codigo.
$ python3 scripts/verificar_matriz_negativa.py            exit 0 · TOTAL con=223 huecos=63 · publicidad huecos=17 (tope 21→17)
$ ./gradlew spotlessApply ; ./gradlew spotlessCheck       exit 0
$ python3 scripts/generar_ddl.py                          "Sin pendientes a nivel de datos." · sin diff tras regenerar
$ python3 -I scripts/catalogo_de_datos.py --escribir      436 tablas · sin diff tras regenerar
$ generar_catalogo_operaciones / generar_postman / generar_gateway   exit 0 · sin diff tras regenerar
$ python3 scripts/verificar_contratos_limites.py          exit 0
Regresión de los módulos tocados (serial, un runner a la vez):
  tarifas        test 80/0 · webTest 75/0 · integrationTest 182/0
  notificaciones test 93/0 · webTest 57/0 · integrationTest 179/0
  publicidad     test 5/0  · webTest 134/0
Verificación de deriva (Postgres local, `psql -f sql/aplicar.sql` dos veces, ON_ERROR_STOP):
  columnas: aviso_interno.clave_idempotencia, tarifario.clave_idempotencia, devolucion_comision.solicitada_por y autorizada_por (todas NULL)
  índices: uq_aviso_interno_clave, uq_tarifario_clave · CHECK: ck_devolucion_comision_cuatro_ojos, ck_devolucion_comision_autorizante
  jOOQ regenerado desde esa base y compilado.
```
Detalle por fila en `evidencia/`.

## No cubierto
- Camino HTTP real y consola/red de los servicios desplegados: no se levantó el stack completo; las pruebas web usan mocks de los casos de uso y las de integración llaman a los casos de uso.
- Aplicación del cambio de esquema a TEST: no se hizo (fuera de alcance). La primera aplicación en TEST agrega columnas NULL y dos CHECK nuevos (`ck_devolucion_comision_*`); las filas de antes los cumplen (`solicitada_por` NULL; EJECUTADA con autorizante).
- M3: retiro de descuentos/exención de `devengarComision` y retiro de `POST /comisiones/devengos/{id}/cobros` (dependen del consumidor por evento F3.L5.M37, que no existe); columna `moneda` en `devolucion_comision`; evidencia 91.6 completa de la devolución (asiento/cuadre siguen en `CU33CuadreTest` 3/0, no se rehízo).
- M4: no se verificó una por una que el segundo intento de las 6 operaciones de transparencia afirme «un efecto» (solo se detectó que existe un test que las llama ≥ 2 veces).
- M5: sin E2E contra backend real, sin teclado ni lector de pantalla manual (solo axe, 4/0); la pantalla CU-34 de versiones de tarifa (`pantalla-de-tarifario.ts`) no se tocó.
- `apps/movil`: fuera de alcance (iPhone).

## Desvíos del plan
- M5 era «pantalla de tarifario, TODO, no abordada»: la pantalla ya existía (nov-2026); el trabajo fue verificarla y corregirla, no construirla.
- M3: el rechazo de la misma persona es 422 `AP-CU33-04` y no 403 como decía el anexo L5; se siguió el estándar de la plataforma (`CuatroOjos`, igual que `solicitarReverso/autorizarReverso`).
- `generar_boveda.py` se corrió por error (regeneró cientos de documentos ajenos) y se revirtió entero (`git checkout`, `git clean`) antes de commitear; no entra al PR.
- Los gates se corrieron con 2 archivos que superaban el tope de 300 líneas; fallaron y se refactorizaron (`ReglasDeDevolucion`, `DevolucionesCuatroOjosWebTest`).

## Riesgos residuales
- El contrato `tarifas` 3.0.0 es incompatible (`devolverComision` ya no ejecuta). No hay consumidores en el repo salvo el catálogo de operaciones del backoffice, pero un consumidor externo desconocido se rompería: confirmar con Pablo antes de desplegar.
- El replay de `publicarTarifario` devuelve el estado ACTUAL de la versión (no el de la primera respuesta).
- La clave de `emitirAvisoInterno` y `publicarTarifario` es única globalmente (un UUID por petición), no por usuario.
- El dominio de entropías (M1) sigue sin cablear a ningún caso de uso.

## Decisiones y ambigüedades
Todas «a confirmar con Pablo».
- **Cuatro ojos (M3)**: solicitante ≠ autorizante, en dos peticiones con su propio token; ambas exigen `REVERSO_AUTORIZAR` (como el reverso de billetera). Autorizar de nuevo una devolución ya ejecutada devuelve la misma respuesta sin repetir efectos.
- **Idempotency-Key (M4)**: cabecera OPCIONAL (cambio aditivo) en `emitirAvisoInterno` y `publicarTarifario`; con clave, el reintento devuelve el recurso ya creado. Las operaciones idempotentes por estado o por clave natural no llevan cabecera.
- **Aprobaciones (M10)**: contradicción entre F2.L3.M10 («sin aprobación humana», plan del 2026-11-21) y D7 (Pablo, 2026-12-08: las solicitudes de ingreso sin respuesta escalan al backoffice a las 48 h). Decisión tomada: **manda D7** por ser posterior y explícita; la admisión humana se conserva y no se retira nada de F2.L3.M10. Pendiente: qué hacer con F2.L3.M15 (inicio/sorteo manuales).
- Quien se compromete en el sorteo y no revela se omite y el sorteo sigue (M1).
- Un `gradlew.bat` con fines de línea CRLF quedó sin tocar en el árbol principal; todo el trabajo se hizo en un worktree (`../wt`).
