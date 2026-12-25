# Plan — Producción = beta cerrada con pagos simulados (D30), límites del piloto (D31), parámetros provisionales (D32)

- Fecha: 2026-12-09 · Repos afectados: este · Predecesor: `2026-10-08-endurecimiento-integral`, `2026-11-21-plan-correcciones`
- Rama: `claude/dec2-produccion-beta-20261209` (desde `origin/dev`)
- Resultado observable: (1) el servidor de producción no arranca si no declara `aportaya.dinero-real.habilitado`; con `false` solo opera la pasarela simulada y todo adaptador real se niega con error del contrato; (2) el 11.º grupo vivo y la persona 101 con alta aprobada se rechazan con código estable; (3) Pablo tiene una tabla única de parámetros financieros vigentes para firmar.
- Kill-test: arrancar `aportes` en perfil `production` sin la propiedad → debe fallar nombrándola; crear el grupo 11 → debe responder `AP-CU20-07`.
- Fuente de las decisiones: `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md` (D1–D20) y `docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md` (D30, D31, D32).

## Alcance
- IN: interruptor de dinero real (plataforma + `aportes`); límites del piloto en `grupos` e `identidad`; lista de verificación de despliegue; inventario de parámetros; actualización de filas del plan de endurecimiento y del plan de correcciones; reporte.
- OUT: adaptador real de pasarela (no existe, P-15); cambiar valores financieros; tocar H15.*; cualquier despliegue o servidor remoto.
- Ambigüedades registradas:
  - A1 «grupo activo» (D31): se toma como grupo no terminal (todo estado salvo FINALIZADO/CANCELADO/DISUELTO_ANTICIPADAMENTE), igual que el límite por organizador de CU-20. Se cuenta al crear. Confirma: Pablo.
  - A2 «persona con alta aprobada» (D31): usuario que pasa a `ACTIVO` en `identidad.usuario` (alta aprobada por la verificación). Confirma: Pablo.
  - A3 el mecanismo de «dinero real» en nucleo-financiero/entregas ya está cerrado por sus propias guardias de producción (modo prueba prohibido); esta tarea cubre la pasarela de `aportes`, que es el único punto con adaptador real previsto. Confirma: Pablo.

## H1 — Interruptor de servidor de dinero real (D30)
**CA:** Dado el servidor en perfil `production`, cuando falta `aportaya.dinero-real.habilitado` o no es booleano, entonces no arranca nombrando la propiedad; cuando es `false`, la pasarela simulada arranca y cualquier operación real responde `AP-CU99-20`-equivalente del contrato; cuando es `true` rige la regla vieja (simulada prohibida).
**DoD:** tests del interruptor (correcto/límite/inválido) en verde, `PasarelaConfiguracionTest` ampliado, `testBarrido`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `InterruptorDeDineroReal` en `comun-dominio` (valor + `exigirHabilitado`) con código de contrato | `exigirHabilitado` con false lanza `ErrorDeNegocio` con código estable | `./gradlew :plataforma:comun-dominio:test --tests '*InterruptorDeDineroReal*'` | HECHO · `evidencia/H1.S1.M1-interruptor.txt` (12 tests, 0 fallos) |
| H1.S1.M2 | Lectura estricta en arranque (falla si falta) y guardias de `aportes` | production sin propiedad no arranca; modo=real con false no arranca; simulada+false arranca en production | `./gradlew :servicios:aportes:test --tests '*PasarelaConfiguracionTest'` | HECHO · `evidencia/H1.S1.M2-aportes.txt` (PasarelaConfiguracionTest 6, ArquitecturaTest 9, PasarelaSimuladaPerfilTest 5; Arranque 3) |
| H1.S1.M3 | Lista de verificación de despliegue de producción (`despliegue/`) | existe, sin secretos, lista lo de Pablo | `ls despliegue/PRODUCCION-BETA.md` + grep de secretos | HECHO · `despliegue/PRODUCCION-BETA.md` creado; sin secretos (grep 0 coincidencias) |

## H2 — Límites del piloto en el servidor (D31) = endurecimiento H16.S1.M1/M2
**CA:** Dado 10 grupos vivos, cuando se crea el 11.º, entonces 422 `AP-CU20-07`; el 10.º entra. Dadas 100 personas ACTIVO, la 101.ª no pasa a ACTIVO (`AP-CU01-…`).
**DoD:** tests contra Postgres real en el borde; simulacro de pausa.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Límite de grupos vivos en `grupos` | el 10.º entra, el 11.º `AP-CU20-07` | test `LimiteDePilotoDeGruposTest` | HECHO · `evidencia/H2.S1.M1-grupos.txt` (borde 10/11 y mutación que lo rompe) |
| H2.S1.M2 | Límite de personas con alta aprobada en `identidad` | la 100.ª entra, la 101.ª se rechaza | test en `identidad` | HECHO · `evidencia/H2.S1.M2-identidad.txt` (borde 100/101) |
| H2.S1.M3 | Simulacro de pausar admisión/activación sin borrar compromisos (H16.S1.M2) | con límites en 0 se rechazan altas nuevas y los grupos/cuotas existentes siguen | test de pausa + conteo antes/después | HECHO — 2026-12-10 (dec6-movil): decisión tomada (supuesto, a confirmar con Pablo): la pausa del piloto (D31) NO frena CU-69; D31 limita altas de persona y de grupo y CU-69 opera sobre personas y grupos ya admitidos. Con tope 0 el alta de grupo da AP-CU20-09 y un grupo con 8/10 cupos se inicia: `CU20LimiteDelPilotoTest` 3/3 y `CU69IniciarGrupoTest` 6/6 contra Postgres real (`2026-12-10-dec6-movil/evidencia/H1S1M1-cu69-pausa-tests.txt`). No cubierto: CU-69 vivo bajo tope 0 (no hay grupo sembrado al 75 %), reversa del pago en pausa, TEST · Antes: A MEDIAS · pausa con tope 0 probada contra Postgres real en grupos e identidad; falta stack integrado con pagos en marcha (ver endurecimiento H16.S1.M2) · 2026-12-09 (dec3): con el stack local integrado (13 servicios) `grupos` e `identidad` arrancan con los topes en 0 y los conteos de grupos/cupos/obligaciones/asientos/usuarios no cambian (`evidencia/H2.S1.M3-pausa-integrada-local.txt`). 2026-12-09 (dec3-resto): stack local re-levantado (8 servicios UP) pero no se ejercitó el rechazo vivo. Sigue A MEDIAS: el rechazo contra servicio vivo y los pagos en marcha no se ejercitaron, y frenar CU-69 es DECISION_REQUIRED (D31 no lo nombra) → a Pablo. · 2026-12-09 (dec4): rechazo VIVO ejercitado (servicios reales identidad, grupos, aportes, nucleo-financiero, transparencia, tarifas sobre Postgres local descartable; sintético). Con PILOTO_MAX_PERSONAS=0 `POST /usuarios` → 422 AP-CU01-14 {maximo:0} y con PILOTO_MAX_GRUPOS=0 `POST /grupos` (organizador sintético) → 422 AP-CU20-09 {maximo:0}; control con topes por defecto: el mismo alta ya no da AP-CU01-14 (da AP-CU01-11, otro paso). Pago en marcha durante la pausa: `pago-con-saldo` de la obligación PENDIENTE → 201 y, con la misma Idempotency-Key, 200 con el mismo pagoId; obligaciones PAGADO 17→18, pagos 11→12, asiento 26 'Aporte cobrado' (PAGO, CONFIRMADO), mayor SUM(debe)=SUM(haber)=17500.00 y 0 asientos descuadrados; grupos 3 y cupos 12 sin cambio (`2026-12-09-dec4-cierres/evidencia/H1S1M1-parteA-alta-y-pago.txt`, `2026-12-09-dec4-cierres/evidencia/H1S1M1-parteB-grupo.txt`, script `h1s1m1_pausa_viva.py`). Sigue A MEDIAS SOLO por frenar la ACTIVACIÓN (CU-69): DECISION_REQUIRED a Pablo (D31 no la nombra); el tope hoy solo mira altas de persona y de grupo. No cubierto: reversa del pago en pausa; control de grupos con tope por defecto (crearía un grupo); la corrida es contra servicios locales, no contra TEST. |
| H2.S1.M4 | Recorrer A MEDIAS del plan de endurecimiento y documentar bloqueos H15/H16.S1.M3-M4 | cada fila con estado honesto | `plan_status.py` | HECHO · `plan_status.py` endurecimiento: 97→98/118; filas H12/H14 recorridas, siguen A MEDIAS con motivo; H15.*, H16.S1.M3/M4 BLOQUEADO con responsable escrito |

## H3 — Inventario de parámetros financieros (D32) = plan-correcciones H3.S8.M6
**CA:** Dado el repo, cuando Pablo abre `parametros-provisionales.md`, entonces ve cada parámetro con valor, dónde vive, procedencia y columna de aprobación; ningún valor inventado.
**DoD:** archivo existe; cada fila cita ruta:línea verificable.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Inventario en `docs/trabajo/2026-11-21-plan-correcciones/evidencia/parametros-provisionales.md` | tabla completa con ruta:línea | `grep -c '^|' ` + revisión de rutas | HECHO · D32 (Pablo aprobó los 268 valores tal cual, `plan-correcciones/evidencia/parametros-provisionales-APROBACION.md`). DoD 2026-12-09: 189/189 referencias ruta:línea existen, hash del inventario = hash aprobado (`evidencia/H3.S1.M1-rutas.txt`). La confirmación de Cumplimiento es otra fila (plan-correcciones H3.S8.M7, BLOQUEADO, persona) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Gradle/Docker lentos o sin red | no se corren tests | declarar BLOQUEADO con evidencia; no marcar HECHO |
