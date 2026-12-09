# Plan — Tanda 2, carril L4L6: identidad, cumplimiento y frontends compartidos

- Fecha: 2026-11-21 · Repo: `PabloArauzCaballero/PasanakuBackend` · Base: `origin/dev` 50cf3be9
- Predecesor: `docs/trabajo/2026-11-21-f1-identidad-token-acceso/` (#412: actor del token, `PuedeAutenticarse`, TOTP real).
- Fuentes: `PLAN.md` y anexos `ANEXO-L4-identidad-cumplimiento.md` y `ANEXO-L6-frontends-compartidos.md` del plan de correcciones; `DECISIONES.md`.
- Resultado observable: una cuenta suspendida o dada de baja pierde todo acceso en 15 minutos como máximo, y un importe escrito en la app llega al servidor con el valor que la persona quiso escribir.
- Kill-test: (1) un token emitido a una cuenta que después se suspende sigue siendo aceptado por un decodificador más de 15 min después de emitido; (2) `CampoMonto.aCadenaDelContrato('12.50')` devuelve algo distinto de `12.50`.


> Normalizado al formato de la regla 20 el 2026-12-02 (EJEC-16, ver
> [../2026-12-02-ejec16-planes-malformados/REPORTE.md](../2026-12-02-ejec16-planes-malformados/REPORTE.md)).
> Solo cambió la forma: IDs renumerados a `H<n>.S<n>.M<n>` (el ID original queda entre paréntesis
> al inicio de la microtarea), encabezados de subtarea agregados y la celda de estado partida en
> «Nota de normalización» + estado. Las tablas de 3 columnas se partieron en CA y DoD cuando el texto los traía («CA: … DoD: …»); si no, «— (no declarado en el plan original)». La fila `TOK.M1` repetida en H2 pasó a nota (se cuenta una vez). Estados: se conservan los 15 HECHO que el REPORTE.md respalda (Completado, más BLQ.M1–M5 y L1-pedido-bloqueos cerrados en su línea 60 y en la tabla de Pendiente); `F2.L2-pedido` baja de HECHO a A MEDIAS porque el REPORTE no registra su cierre. El AVANCE del REPORTE (9 / 10) contaba solo las microtareas abiertas en esa sesión; con el plan completo es 15 / 30.

## Alcance
- IN: `servicios/identidad/**`, `servicios/cumplimiento/**`, `apps/**`, `packages/**`, `clientes/**` (solo regenerados), `docs/entidades/*.puml`, `contratos/**` y `pactos/**` de identidad y cumplimiento, esta carpeta.
- OUT: `plataforma/**`, `.github/**`, `build.gradle*` raíz, `docs/Restricciones.md` salvo la sección propia, `docs/entidades` y `contratos` de otros servicios, `sql/` a mano. Lo que necesite esos archivos queda A MEDIAS con el cambio exacto descrito.
- Ambigüedades registradas:
  - AMB-T2-1: «un token vigente deja de servir en ≤ 15 min». Supuesto: se cumple con (a) revocar sesiones al suspender, (b) negar el refresco y (c) que vida del token + tolerancia de reloj del decodificador ≤ 15 min. Revocación inmediata en operaciones de dinero es F1.L4.M15 (toca `plataforma/comun-web`). Confirmar con Pablo.
  - AMB-T2-2: `CampoMonto` con un solo punto seguido de 3 dígitos («1.240»). Supuesto: miles (`1240.00`, formato es-BO), mostrado al vuelo para que la persona lo vea antes de enviar. El anexo admite esa salida.
  - AMB-T2-3: textos nuevos (P-16) los redacta Claude y los aprueba Pablo; quedan listados en el REPORTE.

## H1 — F1 de L4 y L6
**CA:** Dado cualquier hallazgo F1 de L4 y L6 relocalizado en `dev`, cuando se corrige, entonces su CA del anexo se cumple y su prueba dirigida pasa.
**DoD:** prueba dirigida por microtarea con salida en `evidencia/`, suites del módulo tocado en verde, CI del PR en verde.
**Estado:** EN CURSO

### H1.S1 — F1.S3.M1: el acceso de una cuenta suspendida termina
**CA:** Dada una cuenta suspendida, cuando pasa el tiempo de vida del token, entonces ningún decodificador con la configuración por omisión lo acepta después de 15 min de emitido; su sesión está revocada y no renueva.
**DoD:** prueba de unidad sobre el token emitido + prueba con `NimbusJwtDecoder` real que valida `exp` con su tolerancia por omisión.
**Estado:** HECHO para el tope de 15 min; la revocación inmediata en dinero queda en F1.L4.M15 (ver REPORTE, A medias)

| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | (T2.M1) Vida del token de acceso acotada para que vida + tolerancia del decodificador ≤ 15 min | Un token de identidad decodificado con el decodificador por omisión de Spring es rechazado al minuto 15 + 1 s | `./gradlew :servicios:identidad:test --tests '*VidaDelAcceso*'` verde | (`evidencia/t2-m1-token-vigente.txt`) | HECHO |

### H1.S2 — F1.S4.M1 / F1.L6.M03: `CampoMonto` interpreta sin ambigüedad
**CA:** «12.50», «12,50» y «12.5» → `12.50`; «1.250,50» → `1250.50`; «1.240.50», «1,250.50» y «-5» → rechazo con error en el campo; nunca viaja un importe 100 veces mayor.
**DoD:** vectores compartidos en `packages/tokens/vectores/monto-escrito.json`, referencia TS con prueba (vitest), Dart y Angular reproducen los mismos vectores.
**Estado:** HECHO (peldaño TESTED; sin prueba en dispositivo ni capturas, ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S2.M1 | (T2.M2) Referencia `interpretarMontoEscrito` (TS) + vectores | Los vectores pasan | `yarn vitest run` en `packages/tokens` | — | HECHO |
| H1.S2.M2 | (T2.M3) Angular `aCadenaDelContrato` delega en la referencia | Spec de `packages/ui` pasa con los vectores | `yarn ng test` en `packages/ui` | — | HECHO |
| H1.S2.M3 | (T2.M4) Dart `CampoMonto.aCadenaDelContrato` reproduce los vectores; el campo muestra el importe interpretado y el error asociado | Prueba Dart con los vectores | `flutter test` (SDK 3.50.1 en el scratchpad) | — | HECHO |

### H1.S3 — Resto de F1 de L4 (en orden del anexo, relocalizando cada uno en `dev`)
| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S3.M1 | (F1.L4.M03) Arranque fail-closed de secretos. | sin `JWT_CLAVE_FIRMA` o con `INVITACIONES_CLAVE` corta, fuera de un entorno descartable declarado, no arranca. | `RotacionDeClavesDeFirmaTest` + `SecretoDeInvitacionArranqueTest` | identidad hecho; cierre 2026-12-08: RotacionDeClavesDeFirmaTest 11/0 + SecretoDeInvitacionArranqueTest 5/0, compose local declara el entorno descartable (evidencia/H1.S3.M1-arranque-fail-closed-cierre-20261208.txt). Residual: `${…:?}` en coolify no aplicado (la app ya falla cerrado) | HECHO |
| H1.S3.M2 | (F1.L4.M05) Diligencia PEP con cuatro ojos reales | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; hoy CU02ElevarDiligencia toma aprobadaPor y segundaRevisionPor del cuerpo (cumplimiento.yaml:1376-1390, AdhesionController.java:158-165). La corrección exige dos operaciones, estado PENDIENTE_SEGUNDA_REVISION, CHECK en la base por generar_ddl.py y quitar los campos del contrato con versión nueva: toca clientes y simulado | TODO |
| H1.S3.M3 | (F1.L4.M06) Caso LFT analista ≠ revisor, analista de la sesión | — (no declarado en el plan original) | — (no declarado en el plan original) | cierre 2026-12-08: cumplimiento test CU44* 5/0, webTest Lft* 16/0, specs backoffice casos 31/0, tsc backoffice sin errores (evidencia/H1.S3.M3-lft-cierre-20261208.txt). No cubierto: prueba visual del backoffice e integrationTest | HECHO |
| H1.S3.M4 | (F1.L4.M07) Segregación del reporte UIF sin hueco por NULL | aprobar con `generado_por` NULL o aprobador nulo se rechaza (AP-CU43-02); el mismo actor se rechaza | `./gradlew :servicios:cumplimiento:test --tests *SegregacionDelReporteTest` → 4/0 | 2026-12-08: `SegregacionDelReporte` (falla cerrado) usado por CU43 (evidencia en 2026-12-08-impl2-tanda2/evidencia/F1.L4.M07-segregacion.txt). Integración con PG real de CU43RechazosTest no corrida aquí (sin Docker) | HECHO |
| H1.S3.M5 | (F1.L4.M12) OTP de correo: reintento sobre código consumido | — (no declarado en el plan original) | — (no declarado en el plan original) | 2026-12-08 (impl4): el token CONSUMIDO cuenta intentos fallidos, bloquea al agotar el tope aun con el código correcto y el reintento legítimo responde confirmado sin borrador (PII); CU01CodigoConsumidoTest 3/0 con Postgres 16 real (Testcontainers) + CU01VerificacionCorreoTest 2/0 + BorradorOnboardingRepositorioTest 5/0; identidad test+webTest en verde (evidencia en 2026-12-08-impl4-tanda2/evidencia/H2.M1-otp-consumido.txt). No cubierto: no se verificó cómo reacciona la app al reintento (ahora recibe «sin alta a medias»); el token de un solo uso del annex para entregar el borrador después no se creó | HECHO |
| H1.S3.M6 | (F1.L4.M18) `VerificarTitularidad` contra KYC aprobado vigente | usuario sin documento aprobado y vigente → «no coincide», nunca «coincide» ni 500 | `CUVerificarTitularidadTest` (integración, Testcontainers) | 2026-12-08: `RegistroRepositorio.hashDelDocumento` (servicios/kyc) filtra APROBADA y vigente. `CUVerificarTitularidadTest` (caso por estado) y `CU02ExpedienteAutorizacionNegativaTest` pasan en CI con Testcontainers: `kyc:integrationTest` y job «Los cinco corredores» en success, PR 783 commit 57dda524d (evidencia/F1.L4.M18-ci-integracion.txt en 2026-12-08-impl2-tanda2); predicado también probado en PG16 local | HECHO
| H1.S3.M7 | (F1.L4.M25) `GET /licencia/alcance` no escribe ni acepta usuario del query. | 10 GET rechazados → outbox sin cambios; el `usuarioId` del query se ignora. | `AlcanceSinEfectosTest` + `LicenciaControllerWebTest` | (`evidencia/f1-l4-m25-licencia-alcance.txt`) | HECHO |
| H1.S3.M8 | (F1.L4.M26) Controles regulatorios con hechos del servidor | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): hallazgo parcial: CU-47 (comiteConQuorum, hayNoObjecion) no se expone por HTTP (EntradaAprobacion solo la usan sus pruebas), el quórum existe en cumplimiento.acta_comite.cumple_quorum pero la no objeción no tiene dónde estar guardada (evaluacion_riesgo_producto solo trae requiere_no_objecion): derivarla pide una definición de negocio de quién la registra. CU-48, 49, 52, 53 y 41 sin revisar | TODO |
| H1.S3.M9 | (Resto (M04, M08–M11, M13–M17, M19–M24)) Ver anexo; se abren en este orden después de los anteriores | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; es el resto del anexo L4 (M04, M08 a M11, M13 a M17, M19 a M24) | TODO |

### H1.S4 — Resto de F1 de L6
| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S4.M1 | (F1.L6.M04) Patrón de importe de `cumplimiento.yaml` válido y sin negativos. | «100.00» valida, «-1.00» no. | `yarn vitest run` en `packages/simulado` | (`evidencia/f1-l6-m04-patron-importe.txt`) | HECHO |
| H1.S4.M2 | (F1.L6.M12) App: clave por intento (formulario + contenido), liberada ante 4xx, conservada ante timeout/5xx/429. | 422 → corregir → se procesa; timeout reintentado no duplica. | `flutter test test/unidad/idempotencia_por_intento_test.dart` | (`evidencia/f1-l6-m12-idempotencia-app.txt`) | HECHO |
| H1.S4.M3 | (TOK.M1) (Regresión de #426, encontrada al levantar `ng serve` para una prueba visual) Vite no resolvía `./interpretar` re-exportado desde `@aportaya/tokens/dinero`; el servidor de desarrollo y el E2E f6 no arrancaban. | `ng serve` arranca en frío y `CampoMonto` sigue con los vectores. | Playwright del backoffice arranca + vitest de tokens + `test:front` de ui | (`evidencia/tokens-interpretar-vite.txt`) | HECHO |
| H1.S4.M4 | (F1.L6.M05 a M11) Ver anexo L6 | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; anexo L6 M05 a M11 | TODO |

## H2 — F2 de L4 y L6

### H2.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H2.S1.M1 | (F2.L4.M01) Retirar la doble aprobación humana de retiros (parte identidad/cumplimiento/apps) | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; retiro de la doble aprobación de retiros (identidad, cumplimiento, apps) coordinado con L1 y L6 | TODO |
| H2.S1.M2 | (F2.L4.M02) Retirar el organizador profesional de identidad y backoffice de cumplimiento | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; retiro del organizador profesional de identidad y backoffice, depende del retiro en L3 | TODO |
| H2.S1.M3 | (F2.L6.M13) Shell del backoffice sin aprobaciones eliminables | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; depende de H2.S1.M1 de este plan | TODO |
| H2.S1.M4 | (F2.L2-pedido) (Pedido de L2 vía coordinador) App sin subasta; mock sin éxitos de operaciones que responden 410. | no queda pantalla ni ruta de subasta y el simulado responde 410. | `dart analyze` + `flutter test` + vitest de simulado | Original: «HECHO en PR #460 (`evidencia/f2-retiro-subasta-app-y-mock.txt`, en esa rama)»; el archivo de evidencia existe, pero el REPORTE.md no registra el cierre · triage 2026-12-08 (impl4): sin Flutter ni Dart en este entorno (which flutter vacío), el DoD no se puede correr aquí; el comando sigue siendo dart analyze + flutter test + vitest de simulado | · actualizacion 2026-12-09 (dec3): QUE ANDA (observado): `grep -i subasta apps/movil/lib apps/movil/test` solo encuentra dos comentarios historicos (acceso_al_traspaso.dart:17, traspaso_desde_el_grupo_test.dart:18), ninguna pantalla ni ruta; el simulado se deriva del contrato de entregas 4.0.0, que ya no declara las diez operaciones (responden 404 en el mock, no 410). QUE NO ANDA: `dart analyze` + `flutter test` no corrieron: `which flutter dart` vacio (ENVIRONMENT); `yarn test:front` de simulado no corrio: falta `yarn install` (corepack/node_modules). QUE FALTA: correr ese DoD en una maquina con Flutter · 2026-12-09 (dec3-cierres-2, D12/D27): HECHO. `flutter analyze` → No issues found (exit 0); `flutter test --exclude-tags golden` → 2118 passed, 1 skipped, exit 0; simulado `vitest run` → 554 passed (6 archivos); `grep -i subasta apps/movil/lib apps/movil/test` solo 2 comentarios históricos. El contrato de entregas 4.0.0 ya no declara las diez operaciones: el simulado responde 404 (no 410), supersede el «410» del CA por decisión de contrato (`packages/simulado/generado/entregas.json`: «Las rutas dejan de existir (404, ya no 410)»). Evidencia: `docs/trabajo/2026-12-09-dec3-cierres-2/evidencia/H1S1M2-*.txt`. No cubierto: goldens (otra etiqueta, Linux) y recorrido en dispositivo. | HECHO |
| H2.S1.M5 | (L1-pedido-bloqueos) (Pedido de L1 vía coordinador) Backoffice: bandeja «Bloqueos de autoridad» en `rutas/cumplimiento/bloqueos` contra `listarBloqueosPorAutoridad` y `levantarBloqueoPorAutoridad` (contrato de nucleo-financiero 1.4.0 integrado en #488). Se parte en BLQ.M1–M5. | — (no declarado en el plan original) | — (no declarado en el plan original) | en #493; mergeado en `dev` y promovido a `test` por #498 | HECHO |
| H2.S1.M6 | (BLQ.M1) Dominio `cu17-bloqueos.ts`: cargador con cursor `antesDe`/`antesDeId` y filtro `estado`, y `levantar` con `Idempotency-Key`. | la 2.ª página viaja con el par del servidor; el POST lleva clave. | `yarn ng test` sobre `bandeja-de-bloqueos.spec.ts` | (`evidencia/bloqueos-backoffice.txt`; servidor simulado) | HECHO |
| H2.S1.M7 | (BLQ.M2) Bandeja con los 4 estados (cargando, datos, vacío que orienta, error accionable con AP-CU17-06). | vacío y 403/422 con texto propio. | ídem | (`evidencia/bloqueos-backoffice.txt`; servidor simulado) | HECHO |
| H2.S1.M8 | (BLQ.M3) Acción «Levantar» solo si `puedeLevantar` y la sesión tiene `BLOQUEO_AUTORIDAD_LEVANTAR`; diálogo con la consecuencia; AP-CU17-04/05 traducidos; sin doble envío. | quien registró no ve el botón; 422 muestra el motivo. | `levantar-bloqueo.spec.ts` | (`evidencia/bloqueos-backoffice.txt`; servidor simulado) | HECHO |
| H2.S1.M9 | (BLQ.M4) Ruta, pestaña y sección con los códigos del contrato (`BLOQUEO_AUTORIDAD_REGISTRAR`/`_LEVANTAR`). | sin esos códigos no se ve ni se entra. | `cumplimiento.routes.spec.ts` + `menu-y-guardias.spec.ts` (la entrada va también en `nucleo/menu.ts`) + typecheck y lint del backoffice | (`evidencia/bloqueos-backoffice.txt`; servidor simulado) | HECHO |
| H2.S1.M10 | (BLQ.M5) Prueba visual de la bandeja en 3 viewports × 2 temas × datos/vacío/error y el diálogo. | capturas revisadas, consola sin errores. | `npx playwright test e2e/visual-bloqueos.e2e.ts` | (`evidencia/bloqueos-backoffice.txt`) | HECHO |
| H2.S1.M11 | (Retiro-FACTOR_FIJO) (Autorizado por el coordinador; archivos fuera del alcance original) Retirar `*_SERVICIO_FACTOR_FIJO`: `CredencialPorLogin.fijo` y su rama en `CredencialDeServicioConfigurada` (comun-web), `factor-fijo` de los `application.yml` de grupos, entregas e inversiones con sus `ConfiguracionDeCredencialDeServicio`, y `despliegue/ensayos/arranque/lib.sh:70-72`. | una cuenta de servicio solo se configura con TOTP; sin semilla no arranca. | pruebas de comun-web y de los tres servicios + `generar_compose.py` sin diferencias inesperadas. | cierre 2026-12-08 (#500 ya integrado): sin rama de factor fijo en código ni application.yml; generar_compose.py (todo y --coolify) sin cambios; comun-web 52/0, grupos 7/0, entregas 6/0, inversiones 5/0 (evidencia/H2.S1.M11-factor-fijo-cierre.txt) | HECHO |
| H2.S1.M12 | (L1-M11-app) (Pedido de L1 vía coordinador, tras #478) La app paga la cuota con saldo por `pagarCuotaConSaldo`: sin selector de canal, referencia ni monto del cliente; errores AP-CU21 con texto propio. | la pantalla de aportar no ofrece canal ni referencia y el pedido viaja sin cuerpo de negocio, con Idempotency-Key. | `flutter test test/widget/pantalla_aportar_test.dart` + suite de la app con Flutter 3.44.8 | en #460 (`evidencia/l1-m11-pago-con-saldo-app.txt`) | HECHO |
| H2.S1.M13 | (F2.L6.M14) Mock, clientes y catálogo regenerados sin respaldo ni aprobaciones | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; depende de H2.S1.M1 de este plan | TODO |

> Nota de normalización (EJEC-16): el original repetía aquí la fila `TOK.M1` («(Encontrado en BLQ.M5; regresión de #426) `ng serve` no arrancaba: Vite no resolvía `./interpretar` re-exportado desde `@aportaya/tokens/dinero`. CA: el servidor de desarrollo arranca en frío y `CampoMonto` sigue con los vectores. DoD: visual de BLQ.M5 arranca + vitest de tokens + `test:front` de ui» — HECHO (`evidencia/tokens-interpretar-vite.txt`)). Es la misma microtarea que la de H1.S4 (misma evidencia `evidencia/tokens-interpretar-vite.txt`); se conserva su texto en esta nota y se cuenta una sola vez.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin SDK de Flutter en el contenedor | Las pruebas Dart no corren acá | — (no declarado en el plan original) | — (no declarado en el plan original) | Vectores compartidos probados en TS; Dart declarado NO COMPROBADO con comando listo |
| Sin Docker | Pruebas `BaseDePrueba` no corren | — (no declarado en el plan original) | — (no declarado en el plan original) | Postgres local en 5433; lo de Testcontainers queda con comando para la máquina de Pablo |
| Cambios que requieren `plataforma/**` | No se pueden cerrar en este carril | — (no declarado en el plan original) | — (no declarado en el plan original) | A MEDIAS con el cambio exacto en REPORTE y PR |
