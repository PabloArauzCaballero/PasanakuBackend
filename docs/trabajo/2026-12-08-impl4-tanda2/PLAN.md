# Plan — Implementar lo abierto de los planes tanda2 (L1, L2, L3L5, L4L6) tras las decisiones D12–D14

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend · Predecesor: [cierre-tanda2](../2026-12-08-cierre-tanda2/PLAN.md), [impl3-decisiones-producto](../2026-12-08-impl3-decisiones-producto/REPORTE.md) (#790), [decisiones-pablo](../2026-12-08-decisiones-pablo/DECISIONES.md)
- Resultado observable: cada fila abierta de los cuatro planes tanda2 queda HECHO con su DoD corrido, DESCARTADO por decisión citada, o A MEDIAS con las cuatro respuestas; sesión autónoma, un solo PR a `dev`.
- Kill-test: una fila marcada HECHO cuyo comando no pasa hoy sobre la rama.

## Alcance
- IN: filas de los cuatro planes tanda2 y del plan cierre-tanda2; código de `servicios/{identidad,cumplimiento,aportes,grupos,transparencia,...}` solo donde una microtarea lo exige; esquema solo vía `scripts/generar_ddl.py` (regla 97).
- OUT: `plataforma/**`, producción/TEST (no hay acceso), DROP de tablas con datos posibles, valores financieros sin fuente (97.5.4), `apps/movil` salvo lo ya cubierto por sus pruebas.
- Ambigüedades: D14 fija la fuente (BCB) pero no hay cotización real cargada: no se inventan tasas.
- Orden: de menor a mayor riesgo; un build de Gradle a la vez; commit+push tras cada microtarea.

## H1 — Cierre por decisión ya tomada (solo documentos y evidencia citada)
**CA:** Dado D12, D13, D14 y D17 implementados o decididos, cuando se lee cada fila de origen, entonces cita la decisión y la evidencia de #790 sin rehacer código.
**DoD:** `plan_status.py` de cada plan coherente. **Estado:** TODO


### H1.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | L2 H1.S3.M6 (aval, D13) → HECHO citando #790 y re-corriendo su webTest | `IncumplimientosControllerWebTest` verde (410 AP-CU26-08) | `./gradlew :servicios:garantia:webTest --tests '*IncumplimientosControllerWebTest*'` | HECHO |
| H1.S1.M2 | L1 H2.S1.M4 (canales solo QR y billetera) → DESCARTADO por D17 (se mantienen los 7) | la fila cita D17 | `grep D17` en el plan | HECHO |
| H1.S1.M3 | L2 H1.S1.M2 (subastas, D12): parte contrato HECHO por #790; tablas siguen A MEDIAS con paso 2 | la fila cita #790 y declara el paso 2 | `plan_status.py` | HECHO |
| H1.S1.M4 | L3L5 H1.S2.M8 (tipo de cambio, D14): decisión tomada y #790 implementó el dominio; falta la carga con procedencia | la fila cita D14/#790 y lo que falta | `plan_status.py` | HECHO |

## H2 — Código con prueba
**CA:** por microtarea. **DoD:** el de cada fila. **Estado:** TODO


### H2.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | L4 H1.S3.M5 OTP de correo: reintento sobre código consumido cuenta intentos y no devuelve el borrador | N+1 códigos sobre consumido → bloqueo sin borrador | prueba dirigida de identidad (tres niveles) | HECHO |
| H2.S1.M2 | L1 H1.S1.M3 contraer `cobrarAporte` del contrato de `aportes` | la operación no existe en el OpenAPI ni en el controlador; `pagarCuotaConSaldo` intacta | `./gradlew :servicios:aportes:test :servicios:aportes:webTest` + grep vacío · no se retiró: ver triage de L1 H1.S1.M3 (decisión de Pablo de 2026-11-23 de mantenerla para la app desplegada) · cierre 2026-12-09 (D28, Pablo: se retira ya, 410 con mensaje de actualizar la app): `cobrarAporte` salió del OpenAPI de aportes (2.0.0, incompatible a propósito) y del controlador; la ruta `POST /aportes/obligaciones/{id}/pagos` responde 410 AP-CU21-11 sin efecto (CobroRetiradoWebTest 4/0: app vieja, límite, sin sesión 401, sin permiso 403). Las pruebas que la usaban como fixture pasaron a `pagarCuotaConSaldo` (aportes test 97/0 y webTest 124/0, auditoría 66/0 y 82/0); clientes, simulado, catálogos y postman regenerados y `grep cobrarAporte apps/movil packages` vacío (docs/trabajo/2026-12-09-dec2-contratos/evidencia/H2.S1.M1-M3.txt). `pagarCuotaConSaldo` intacta | HECHO |
| H2.S1.M3 | L3L5 H1.S1.M6 importes con moneda y `CHECK >= 0` en `grupos` | `INSERT` negativo falla en la base | `generar_ddl.py` + psql + deriva | HECHO |
| H2.S1.M4 | L4 H1.S3.M2 diligencia PEP con cuatro ojos del token | mismo actor rechazado; cuerpo con `aprobadaPor` → 400 | pruebas web + psql CHECK · no se hizo: ver triage de L4L6 H1.S3.M2 · re-triage 2026-12-10 (dec5): sin cambio; leído `CU02ElevarDiligencia`: `aprobadaPor`/`segundaRevisionPor` siguen en el cuerpo (cumplimiento.yaml:1411-1425). Cerrarla es un cambio de contrato (versión nueva, convivencia, clientes) + estado PENDIENTE_SEGUNDA_REVISION + CHECK por `generar_ddl.py`; no es acotable sin romper el contrato en silencio (regla 96.4). No se aplicó ningún parche parcial a un control regulatorio. · cerrada en dec6 (2026-12-10): ver L4L6 H1.S3.M2 y docs/trabajo/2026-12-10-dec6-tanda2-b/evidencia/H1S1M2-pep-cuatro-ojos.txt | HECHO |
| H2.S1.M5 | L4 H1.S3.M8 controles regulatorios sin booleanos de entrada | `grep comiteConQuorum\|hayNoObjecion` sin parámetros de entrada | pruebas de `cumplimiento` · no se hizo: ver triage de L4L6 H1.S3.M8 (hallazgo parcial) · re-triage 2026-12-10 (dec5): sin cambio; la no objeción no tiene dónde guardarse y definir quién la registra es `DECISION_REQUIRED` de negocio/cumplimiento (Pablo); derivar solo el quórum de `acta_comite.cumple_quorum` dejaría el control a medias. · cerrada en dec6 (2026-12-10): ver L4L6 H1.S3.M8 y docs/trabajo/2026-12-10-dec6-tanda2-b/evidencia/H1S1M3-controles-regulatorios.txt | HECHO |
| H2.S1.M6 | L3L5 H1.S2.M6 sello de la cadena con permiso propio | sin permiso → 403 | webTest transparencia | HECHO |
| H2.S1.M7 | (agregada al descubrir; L3L5 H1.S2.M10, parte tope) El tope de la campaña de publicidad se aplica en la escritura | un cargo que supera el presupuesto responde 422 `AP-CU113-03` y no registra el clic | `./gradlew :servicios:publicidad:integrationTest --tests '*CU113*'` → CU113Test 9/0 | HECHO |

## H3 — Triage del resto (sin código, con las cuatro respuestas)
**CA:** toda fila abierta no cubierta arriba queda con qué anda / qué no anda / qué falta / dónde quedó, o con su dependencia nombrada.
**DoD:** `plan_status.py` + REPORTE. **Estado:** TODO


### H3.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Anotar el triage de las filas no abordadas en los cuatro PLAN | cada fila abierta tiene nota de triage fechada | `plan_status.py` en los cuatro | HECHO |
| H3.S1.M2 | Merge con `origin/dev`, gates del módulo, REPORTE.md y PR | `git merge origin/dev` sin conflictos; `spotlessCheck` verde | `./gradlew spotlessCheck` de lo tocado · dec7 (2026-12-10): `git merge origin/dev` con conflictos solo en generados (matriz-negativa), resueltos regenerando; `spotlessApply` sin diff; `testBarrido` BUILD SUCCESSFUL (1m 20s); generadores sin diff; `verificar_criterios.py` sin divergencias; PR único a dev. No es «sin conflictos» como pedía el CA | HECHO · dec8 lote6 (2026-12-10): `git merge origin/dev` → «Already up to date» (sin conflictos); spotlessApply sin diff; `testBarrido` BUILD SUCCESSFUL (1m 39s); verificar_criterios/matriz_negativa/boveda y generadores sin diff (`docs/trabajo/2026-12-10-dec8-lote6/evidencia/`); PR único a dev «dec8 lote6» |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Alcance de ~35 filas en una sesión | no todas cierran | priorizar acotadas; resto A MEDIAS honesto |
| Testcontainers (pull de imágenes) | integrationTest no corre | Postgres local 5433 + psql; declarar |
