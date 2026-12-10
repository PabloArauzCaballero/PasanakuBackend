# Plan — dec4: cerrar las 12 filas abiertas de los planes de backoffice

- Fecha: 2026-12-09 · Repos afectados: `PasanakuBackend` (monorepo) · Predecesor: `2026-10-24-backoffice-correccion-y-atlas`, `2026-10-16-tableros-por-rol`, `2026-10-16-backoffice-carril-a`, `2026-10-17-acceso-por-correo-y-backoffice`, `2026-10-18-backoffice-como-atlas`
- Rama: `claude/dec4-backoffice-20261209` desde `origin/dev` · Sesión autónoma, sin Pablo; decisiones D1–D32 de `2026-12-08-decisiones-pablo` y `2026-12-09-decisiones-pablo-2`.
- Resultado observable: cada una de las 12 filas queda `HECHO`, o `BLOQUEADO`/`A MEDIAS` con motivo, prueba de los tres niveles del contrato (regla 65) y lo que exige a Pablo en persona.
- Kill-test: abrir los 5 `PLAN.md` y ver una fila que sigue en `A MEDIAS` sin que su motivo haya cambiado ni se haya ejercitado nada nuevo → no se hizo nada.

## Las 12 filas (plan_status.py, `incompletas`)
| Plan | Filas |
|---|---|
| backoffice-correccion-y-atlas (6) | H1.S1.M2, H1.S1.M3, H1.S1.M4, H4.S1.M4, H4.S1.M5, H6.S1.M3 |
| tableros-por-rol (3) | H6.S1.M3, H6.S2.M3, H6.S3.M4 |
| backoffice-carril-a (1) | H7.S5.M2 |
| acceso-por-correo-y-backoffice (1) | H5.S1.M1 |
| backoffice-como-atlas (1) | H7.S1.M3 |

## Alcance
- IN: la evidencia y el código mínimo que cada fila exige; los `PLAN.md`/`REPORTE.md` de esos cinco trabajos.
- OUT: lo que exige a Pablo en persona (credencial y segundo factor del operador de TEST, corrida en su Mac/iPhone); inventar la equivalencia de permisos Atlas → Pasanaku (regla 97.5.2); un servicio `extraccion` nuevo (regla 98.7).
- Ambigüedades registradas:
  - `H4.S1.M5`: «mapear a `auditoria`» (recomendado en el plan) sirve para `POST /extraccion/accesos` (D9: el servidor registra la lectura, el cliente ya no llama) pero **no** para una exportación genérica por pantalla: `auditoria` no puede leer los datos de otros servicios (regla 98.1). Supuesto: se adopta la recomendación para `accesos` y se registra que `exportaciones` exige que cada servicio dueño publique su exportación; confirmar con Pablo.
  - `H4.S1.M4`: el ADR-045 §«alternativas» difiere la tabla `progreso_tutorial` a «su propio tramo». Supuesto: sigue siendo ese tramo; confirmar contenido del registro con Pablo.

## H1 — Las 12 filas
**CA:** Dado cada una de las 12 filas, cuando se abre su `PLAN.md`, entonces su estado es el real, con evidencia pegada o con el bloqueo declarado y su simulación de tres niveles.
**DoD:** `python3 .claude/hooks/plan_status.py` por plan; gates a mano; prueba visual.
**Estado:** TODO

### H1.S1 — Versión desplegada en TEST (H1.S1.M4)
**CA:** Se sabe en qué punto del historial está el backoffice de TEST. **DoD:** `evidencia/H1-S1-M4-version-desplegada.txt`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Descargar el bundle servido por TEST y acotar el commit por literales de cada commit | Hay un intervalo de commits con literales presentes/ausentes | `evidencia/H1-S1-M4-version-desplegada.txt` con el recuento por literal | HECHO — intervalo `f8054b6ad`..`6ef0a1049`; archivo de evidencia con recuentos |

### H1.S2 — Exportaciones y accesos (H4.S1.M5)
**CA:** El contrato de `Exportador` queda ejercitado en los tres niveles y la lista de rutas conocidas sin contrato dice la verdad. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Spec de `Exportador.solicitar`: aceptado, límite (tope agotado, 422) e inválido (500/red) | 3 casos verdes | `npx ng test --include='src/app/nucleo/exportador.spec.ts'` → PASS | HECHO — 3 passed; mutación de la ruta → 3 failed (`evidencia/H1-S2-M1-exportador-spec.txt`) |
| H1.S2.M2 | Sacar de `CONOCIDAS_SIN_CONTRATO` las tres entradas que ya no aplican (`accesos`, `solicitudes-escaladas`, `socios-comerciales/{x}`) | `verificar_rutas_frontend.py` ya no las marca podridas | `python3 -I scripts/verificar_rutas_frontend.py` → sin «lista podrida» | HECHO — ya no hay «YA tienen contrato»; el script sigue en rojo por 14 rutas NUEVAS ajenas (publicidad/socios, cumplimiento/cuentas-destino, acceso), fuera de alcance, anotado (`evidencia/H1-S2-M2-rutas.txt`) |

### H1.S3 — Rastro de lectura del servidor (H7.S5.M2, D9)
**CA:** Dado un operador que consulta el saldo o los movimientos de la billetera de otra persona, cuando la lectura se sirve, entonces queda una fila en `registro_acceso_datos` y un test lo demuestra. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `consultarSaldo` y `listarMovimientosBilletera` registran la lectura ajena (helper `ExtractoRepositorio.registrarLecturaAjena`) | lectura ajena → 1 fila; lectura propia → 0 | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU13BilleteraAjenaTest'` → 7/7 | HECHO — 7/7, mutación 2 rojos, regresión `test` 145 · `webTest` 165 · `testBarrido` 4 · `integrationTest` 706 sin fallas (`evidencia/H1-S3-M1-*.txt`) |

### H1.S4 — Tableros (tableros-por-rol H6.S1.M3, H6.S2.M3, H6.S3.M4)
**CA:** Con Collector caído el servicio sigue respondiendo 200. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Prueba real de Collector caído (servidor HTTP real con exportadores OTLP a un puerto muerto) | `GET` → 200 en > 20 respuestas, peor demora < 450 ms | `./gradlew :plataforma:comun-web:webTest --tests '*ColectorCaidoWebTest'` | HECHO — 2/2; en el log, intentos de exportación con `Connection refused` mientras todo fue 200 (`evidencia/H1-S4-comun-web.txt`) |
| H1.S4.M2 | (no prevista, 20.6.6) Series sin UUID contra un Prometheus real recibiendo OTLP | `uri="/grupos/{id}"` presente y ninguna etiqueta con UUID | `./gradlew :plataforma:comun-web:integrationTest --tests '*ArranqueConPrometheusRealTest'` | HECHO — 1/1, `comun-web` integrationTest 11 sin fallas |
| H1.S4.M3 | E2E real de «Sistemas → Tráfico» contra el stack local con Prometheus real (tableros-por-rol H6.S3.M4) | la pantalla muestra lo que Prometheus responde | `ArranqueConPrometheusRealTest` de `auditoria` 3/3 | A MEDIAS — `ConsultaPrometheus` verificada contra Prometheus real (con caída incluida); sin E2E de pantalla: el periodo cerrado no tiene datos (ver tableros-por-rol H6.S3.M4) · **2026-12-10 (dec7):** sin cambio: la pantalla «Sistemas → Tráfico» en navegador contra Prometheus real necesita el stack de 17 servicios y un operador sintético con `TABLERO_SISTEMAS_VER`; no se levantó en esta sesión. · **2026-12-10 (dec8 lote2):** `ArranqueConPrometheusRealTest` re-corrido contra el Prometheus real (contenedor `prom/prometheus:v3.5.0`): 3/3 (con caída incluida). Sigue A MEDIAS la parte de pantalla: «Sistemas → Tráfico» en navegador necesita el stack de 17 servicios y un operador sintético con `TABLERO_SISTEMAS_VER`; no se levantó (peso de RAM + el periodo cerrado no tiene datos). Faltan: stack local con `auditoria`+`identidad`+gateway y Prometheus real, y la captura de la pantalla · TEST: `docker run -d --name prom -p 9090:9090 prom/prometheus:v3.5.0 && ./gradlew :servicios:auditoria:test --tests '*ArranqueConPrometheusRealTest'` (ya da 3/3, dec8 lote2) y, con el stack local de 17 servicios arriba y un operador sintetico con `TABLERO_SISTEMAS_VER`, abrir «Sistemas → Trafico» en el backoffice y comparar lo que pinta con la respuesta del gateway; corrido en el host/Mac por el orquestador (dec9-lote6: no hay stack de 17 servicios en esta sesion) |

### H1.S5 — Roles D6 y filas que exigen a Pablo
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Comprobar en `dev` el estado de H5.S1.M1 y de las filas de TEST en vivo y dejar los motivos al día en los 5 planes | cada fila con motivo, simulación y dependencia | `plan_status.py` por plan | HECHO — motivos y simulaciones al día en los 5 planes; #792 ya estaba en `dev` (H5.S1.M1 corregida); filas de TEST en vivo siguen exigiendo a Pablo |
| H1.S5.M2 | (no prevista) `verificar_boveda`/criterios/generadores sin diff, spotless, testBarrido sobre lo tocado | gates en verde | `python3 scripts/verificar_criterios.py` etc. | HECHO — el gate detectó 3 pruebas sin el prefijo de criterio (`rls:`); corregido; 130 CU sin divergencias; generadores sin diff; `evidencia/gates-tras-merge.txt` |

### H1.S6 — Prueba visual
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S6.M1 | Capturas del backoffice en 3 anchos y 2 temas, miradas | capturas inspeccionadas (locales; no se versionan, regla 95.7.1) | `ls evidencia/visual` + nota de inspección | HECHO — 30 capturas (5 rutas × 3 anchos × 2 temas) con sesión real; miradas tablero 1440 claro, tablero 390 oscuro, mensajería 390 claro, admisiones 768 oscuro |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Gradle sin caché y red por proxy | no compila nucleo-financiero | declarar `ENVIRONMENT` con la salida; doble en tres niveles |
| Prometheus no está en la imagen de mirror | tablero de sistemas sin fuente real | doble `PrometheusDobleTest` ya existente; declarar |
