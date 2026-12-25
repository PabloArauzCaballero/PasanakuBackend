# Reporte — Cierre de los planes tanda2

> **AVANCE: 1 / 5 — 20,0 %** de este plan de cierre (el entorno). Sobre los cuatro planes: **+12 microtareas a HECHO** (L1 12→14, L2 12→16, L3L5 11→14, L4L6 15→18), 3 pasaron a BLOQUEADO por DECISION_REQUIRED, 0 a DESCARTADO. De las 50 abiertas al empezar quedan 38 (L1 5, L2 6, L3L5 15, L4L6 12).

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cierre-tanda2-20261208` (desde `origin/dev` `efe586a58`)
- Peldaño de evidencia: **`TESTED`** por microtarea cerrada (tests dirigidos y de integración contra PostgreSQL 16 real). Nada `VERIFIED`: sin despliegue, sin UI ejercitada.

## Completado
Las 12 microtareas cerradas, con su comando y salida literal en la evidencia de su plan:

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| L1 H2.S1.M1 | Nucleo-financiero solo escucha `desembolso_acreditado` | `:servicios:nucleo-financiero:test :webTest` | 145/0 y 154/0 · `tanda2-l1/evidencia/H2.S1.M1-sin-consumidor-cobertura.txt` |
| L1 H2.S1.M5 | Cuotas al abrir el periodo, aviso duplicado no duplica | `:servicios:aportes:integrationTest --tests '*CU21P16AperturaRepetidaTest' '*CU21CuotaDelPeriodoTest'` | 11/0 · `tanda2-l1/evidencia/H2.S1.M5-cuotas-al-abrir-periodo.txt` |
| L2 H1.S3.M4 | Entregas sin respaldo | grep vacío + `:servicios:entregas:test :webTest :integrationTest` | 69/0, 111/0, 228/0 · `tanda2-l2/evidencia/cierre-20261208-respaldo-*.txt` |
| L2 H1.S3.M5 | Garantía sin respaldo, rutas 410 | grep vacío + `:servicios:garantia:test :webTest :integrationTest` | 64/0, 66/0, 135/0 · idem |
| L2 H1.S2.M5 | Devolución a pedido responde 410 | `GarantiaControllerWebTest` dentro de `garantia:webTest` | 66/0 · idem |
| L2 H1.S3.M2 | Parámetros del modelo A (garantía) | `--tests '*ParametrosDelModeloATest'` + semillas ×2 | 6/0; 0 errores y conteos iguales · `tanda2-l2/evidencia/cierre-20261208-modeloA-garantia.txt` |
| L3L5 H1.S1.M1 | Retiro del grupo solo para quien llama | `:servicios:grupos:webTest --tests '*GruposRetiroWebTest'` | 6/0 · `tanda2-l3l5/evidencia/cierre-20261208-turnos-y-retiro.txt` |
| L3L5 H4.S1.M1 | Publicar turnos al revelar | `TurnoAsignadoTest` + `TurnosAsignadosRepositorioTest` | 5/0 y 3/0 · idem |
| L3L5 H4.S1.M2 | Republicar con versión mayor al traspasar | `CU64HeredaElTurnoTest`, `CU64TraspasoConcurrenteTest`, `CUCesionRepublicaElTurnoTest`, `CU137...` | 24/0 · idem |
| L4L6 H1.S3.M1 | Arranque fail-closed de secretos | `identidad:test --tests '*RotacionDeClavesDeFirmaTest' '*SecretoDeInvitacionArranqueTest'` | 11/0 y 5/0 · `tanda2-l4l6/evidencia/H1.S3.M1-...-20261208.txt` |
| L4L6 H1.S3.M3 | Caso LFT: analista ≠ revisor | cumplimiento `test CU44*` 5/0, `webTest Lft*` 16/0, specs backoffice 31/0, `tsc` | verde · `tanda2-l4l6/evidencia/H1.S3.M3-lft-cierre-20261208.txt` |
| L4L6 H2.S1.M11 | Sin `*_SERVICIO_FACTOR_FIJO` | grep, `generar_compose.py`, tests de comun-web/grupos/entregas/inversiones | 52/0, 7/0, 6/0, 5/0 · `tanda2-l4l6/evidencia/H2.S1.M11-factor-fijo-cierre.txt` |

## A medias
### L3L5 H3.S1.M3 — Congelamiento al iniciar el grupo
- Qué anda: la tabla `parametro_congelado_grupo` con unicidad (R-TAR-17) y append-only; `CU132Test.congelamientoUnico` (158 tests de integración de `tarifas` en verde).
- Qué no anda: `servicios/tarifas/src/main` no tiene consumidor de `grupo_iniciado` ni repositorio de congelamiento ni la consulta por grupo (la evidencia antigua nombraba un `CongelamientoRepositorio` que no está en `dev`).
- Qué falta exactamente: consumidor idempotente del evento, `INSERT … ON CONFLICT DO NOTHING`, `GET` por grupo, su pacto y la prueba de duplicado.
- Dónde quedó: sin código tocado; rama solo con docs.
### L3L5 H1.S1.M4 — Traspaso con KYC real
- Qué anda: KYC no aprobado → 422 y identidad caída falla cerrado (`TraspasoKycDelEntranteWebTest` 5/0).
- Qué no anda: el CA del anexo pide 503 con identidad caída; hoy es 422 porque `PersonasPorHttp.nivelDeKyc` degrada a `NINGUNO`.
- Qué falta: distinguir «caída» de «sin KYC» en el puerto y responder 503. Decisión de contrato menor: confirmar con Pablo si 422 fail-closed es aceptable.
- Dónde quedó: sin cambios.
### Resto de A MEDIAS sin cambio
L1 H1.S1.M3 (`cobrarAporte` sigue en `aportes.yaml` y `RutasDelCobroDeAportes`), H1.S1.M5 (retirar `ENTREGA_EJECUTAR` tras validar consumidores en TEST), H1.S1.M13 (`webhook_pasarela` sin particionar); L2 H1.S2.M4 (el cuerpo `EntradaCobertura` con `aprobadaPor` sigue en el contrato del 410; `politica_cobertura` es destructiva), H1.S2.M7 (cifras de disolución/reemplazo de sus dueños); L4L6 H2.S1.M4 (sin `dart`/`flutter` en esta sesión).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| L2 H1.S1.M2 | BLOQUEADO · DECISION_REQUIRED | Pablo autoriza el DROP de `subasta_cupo`, `puja_subasta`, `oferta_turno`, `cesion_derecho` (esta última aún se lee en `CesionRepositorio.java:22`) |
| L2 H1.S3.M6 | BLOQUEADO · DECISION_REQUIRED | Pablo autoriza el DROP de `aval_participante` y `ejecucion_aval`, tras correr `F2.L2.M04-uso-tablas-aval.sql` en TEST |
| L3L5 H1.S2.M8 | BLOQUEADO · DECISION_REQUIRED | Negocio/cumplimiento nombra la fuente oficial del tipo de cambio (97.5.4) |
| L1 H2.S1.M3, H2.S1.M4 | TODO | 9.x siguen sembradas y mapeadas por `generar_compose.py` (`CUENTA_LOGICA_*`); `ck_pago_canal` e `ck_intento_pago_canal` siguen con 7 canales y la volumetría `sql/62_volumen` los usa |
| L2 H1.S2.M6, H1.S2.M8 | TODO | sin tocar |
| L3L5 H1.S1.M5, M6, M7; H1.S2.M1, M6, M7, M9, M10, M11; H2.S1.M1, M2; H3.S1.M4 | TODO | sin tocar. H2.S1.M1/M2: `servicios/organizador` y CU96 siguen vivos; H1.S1.M6: ninguna tabla de importes de `grupos` lleva `moneda` salvo `grupo`; H1.S1.M7 toca `apps/movil` |
| L4L6 H1.S3.M2, M4, M5, M6, M8, M9; H1.S4.M4; H2.S1.M1, M2, M3, M13 | TODO | sin tocar. M4: el CHECK `ck_reporte_segregacion` sigue aceptando NULL en `generado_por` y no exige `revisado_por`, pero el flujo no tiene paso de revisión (falta decidir ese paso); M5: `VerificacionCorreoRepositorio.java:215` sigue devolviendo el borrador en un reintento sobre código consumido |

## Evidencia
Ver `evidencia/` de cada plan (nombres `cierre-20261208-*`, `H*-...-cierre*`). Entorno: `initdb` PG16 en 5433 + `sql/aplicar.sql`; `dockerd --iptables=false`; `TESTCONTAINERS_RYUK_DISABLED=true`.

## No cubierto
- Prueba visual del backoffice (L4L6 H1.S3.M3), `dart analyze`/`flutter test`, CI del PR, regresión completa de módulos (solo los tests citados), gates de seguridad por servicio.
- `integrationTest` de nucleo-financiero y cumplimiento (solo `test`/`webTest`).
- Despliegue en TEST de lo que las filas dicen «validar en TEST».

## Desvíos del plan
- `gradlew.bat` tenía un cambio local ajeno en el checkout principal: no se descartó; se trabajó en un worktree aparte.
- No se pudo usar `gh pr` (GraphQL); el PR se abre por la REST.

## Riesgos residuales y deuda
- Varias filas A MEDIAS dependen de contratos regenerados (cliente Dart/Angular, `catalogo-operaciones.json`) que exigen una pasada de generadores completa.
- Las filas cerradas por «CA binario» dejan residuales nombrados en su nota (RLS de retiro, endpoint de generar obligaciones, `${…:?}` en Coolify).

## Decisiones y ambigüedades
- Se cerró cada fila por su CA y DoD declarados, y lo que el anexo pedía además se anotó como residual en vez de ampliar la fila (confirmar con Pablo si prefiere filas más estrictas).
- 422 vs 503 con identidad caída en el traspaso (L3L5 H1.S1.M4): confirmar con Pablo.
- Contracciones destructivas (3 DECISION_REQUIRED de arriba): Pablo.
