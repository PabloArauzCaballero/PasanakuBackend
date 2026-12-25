# Reporte — dec4: las 12 filas abiertas de los planes de backoffice

> **AVANCE: 10 / 10 — 100,0 %.** Actualizado por S1 el 2026-12-25: la fila que `plan_status.py` leía como TODO era H1.S4.M1 (la palabra «todo» en el texto libre); reescrita, el script da 10/10 y los encabezados pasan a HECHO. Ver [../2026-12-25-s1-ci-filas/evidencia/encabezados.txt](../2026-12-25-s1-ci-filas/evidencia/encabezados.txt).
>
> (antes) **AVANCE: 8 / 10 — 80,0 %** (`plan_status.py` sobre este PLAN; a mano cuento 9 HECHO y 1 A MEDIAS, el script lee una fila como TODO, sin explicar cuál). **De las 12 filas de origen: 3 cerradas (HECHO), 8 siguen A MEDIAS (4 de ellas por avance real o motivo nuevo y 4 porque exigen a Pablo en persona) y 1 sigue BLOQUEADA por decisión.** No se cerró ninguna con una palabra más fuerte que su evidencia.

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec4-backoffice-20261209` (desde `origin/dev`, mergeada con `origin/dev` al cierre) · PR único a `dev`.
- Peldaño de evidencia, por área: `nucleo-financiero` (rastro de lectura) **TESTED** (integración contra PostgreSQL real + MockMvc; no se ejerció por el gateway) · `comun-web` y `auditoria` (Prometheus real) **TESTED** · backoffice (spec de `Exportador`) **TESTED** · pantallas del backoffice contra el stack local real **VERIFIED** para lo capturado (5 rutas × 3 anchos × 2 temas, sesión real, consola y red revisadas; no se cambió ninguna pantalla). Peldaño del trabajo: **TESTED**.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (= correccion H1.S1.M4) | Versión desplegada de TEST acotada: posterior a `f8054b6ad` (8-dic 21:03) y anterior a `6ef0a1049` (9-dic 03:09 UTC); `origin/test` va adelante del front desplegado | `curl` al backoffice de TEST + recuento de literales en 227 archivos JS | PASS · `evidencia/H1-S1-M4-version-desplegada.txt` |
| H1.S4.M1 (= tableros H6.S2.M3) | Con el Collector apagado de verdad (puerto cerrado), un servidor real con exportadores OTLP sigue respondiendo 200 | `./gradlew :plataforma:comun-web:webTest --tests '*ColectorCaidoWebTest'` | PASS 2/2, > 20 respuestas, peor < 450 ms, log con `Connection refused` |
| H1.S4.M2 (= tableros H6.S1.M3) | Contra un Prometheus v3.5.0 real, ninguna etiqueta de ninguna serie lleva un UUID; `uri="/grupos/{id}"` | `./gradlew :plataforma:comun-web:integrationTest --tests '*ArranqueConPrometheusRealTest'` | PASS 1/1 |
| H1.S2.M1/M2 | Contrato de `Exportador` en tres niveles (doble) y lista de rutas conocidas sin contrato al día | `ng test --include='src/app/nucleo/exportador.spec.ts'`; `python3 -I scripts/verificar_rutas_frontend.py` | PASS 3/3 (mutación → 3 rojos); ya no marca podridas |
| H1.S3.M1 | `consultarSaldo` y `listarMovimientosBilletera` ajenos dejan rastro en `registro_acceso_datos` desde el servidor (D9), sin importes | `integrationTest --tests '*CU13BilleteraAjenaTest'` | PASS 7/7 (mutación → 2 rojos); regresión: test 145 · webTest 165 · testBarrido 4 · integrationTest 706, 0 fallas |
| H1.S5.M1/M2, H1.S6.M1 | Planes al día; gates; prueba visual real | `verificar_criterios.py`, spotless, capturas | PASS · `evidencia/gates-tras-merge.txt`, las 30 capturas (solo locales, no versionadas, ver «Evidencia») |

## A medias
### tableros-por-rol H6.S3.M4 (= H1.S4.M3)
- Qué anda: `ConsultaPrometheus` contra Prometheus real, 3/3: valor de una serie, «sin series» = CERO real, NaN descartado, PromQL inválido y URL en blanco → sin fuente, Prometheus apagado → sin fuente en < 3,5 s.
- Qué no anda: no se corrió `GET /indicadores` con `PROMETHEUS_URL` ni la pantalla «Sistemas → Tráfico»; el cálculo es sobre un periodo CERRADO y un Prometheus nuevo solo tiene datos de hoy (cero por construcción).
- Qué falta exactamente: operador sintético con `TABLERO_SISTEMAS_VER` en el generador de semillas y datos que cubran un periodo cerrado (retención 15 días), o decidir que mida el periodo en curso (decisión de producto).
- Dónde quedó: `servicios/auditoria/src/test/.../ArranqueConPrometheusRealTest.java`, compila y verde.

### carril-a H7.S5.M2 (rastro de lectura, D9)
- Qué anda: filas 3 y 4 del inventario (saldo y movimientos ajenos). `LecturaDeSaldo`/`ConsultarMovimientosBilletera` ya no son `readOnly` (un `INSERT` no entra en transacción de solo lectura) y fallan cerrado sin origen de la petición.
- Qué no anda: las otras 28 lecturas sin rastro.
- Qué falta exactamente: decidir a quién se atribuye el rastro en un listado de varias personas (`usuario_afectado_id NOT NULL`: una fila por persona o una por consulta) y, en grupos, cumplimiento, garantía y organizador, el helper y el GRANT por servicio (D8); la policy `pol_registro_acceso_datos_reservado` exige rol privilegiado. `DECISION_REQUIRED` de diseño.
- Dónde quedó: en la rama; compila y verde.

### correccion H4.S1.M5 (`/extraccion/*`)
- Qué anda: `accesos` DESCARTADO por D9 (el cliente ya no lo llama); `exportaciones` ejercitado en tres niveles contra doble.
- Qué no anda: ningún servicio publica `POST /extraccion/exportaciones`; 5 botones «Exportar» pegan a una ruta sin dueño.
- Qué falta exactamente: la recomendación («mapear a `auditoria`») no alcanza para una exportación genérica: `auditoria` no puede leer datos de otros servicios (regla 98.1). Decidir con Pablo: cada exportación = una `definicion_reporte` de CU-58, o cada servicio dueño publica la suya.
- Dónde quedó: `nucleo/exportador.spec.ts`, `scripts/verificar_rutas_frontend.py`; compila y pasa.

### acceso-por-correo H5.S1.M1 (roles D6)
- Qué anda: #792 ya está en `dev` (49 roles, 8 nuevos sembrados; el plan decía lo contrario).
- Qué no anda: los 8 roles nuevos siguen sin permisos.
- Qué falta exactamente: Pablo/Seguridad confirman la equivalencia Atlas → Pasanaku; copiar permisos por parecido de nombre sería otorgar acceso por inferencia (regla 97.5.2). Recomendación: confirmar la superposición declarada (7 de 8 sin inventar códigos; `MERCHANT_OPERATIONS` no tiene).
- Dónde quedó: sin cambios de código.

### correccion H1.S1.M2, H1.S1.M3, H6.S1.M3 y atlas H7.S1.M3 (TEST en vivo)
- Qué anda: contrato de sesión ejercitado en tres niveles contra doble; TEST responde (API 401, backoffice 200, reconfirmado hoy).
- Qué no anda: la corrida real con el operador de TEST.
- Qué falta exactamente: la credencial y el segundo factor, que solo tiene Pablo. **Exige a Pablo en persona; no se simuló nada nuevo.**
- Dónde quedó: sin cambios de código.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| correccion H4.S1.M4 (progreso de tutoriales) | BLOQUEADO | Pablo: qué se guarda por tutorial; es un tramo de esquema regulado (ADR-045, regla 97). Simulado en tres niveles (`almacen-remoto.spec`/`motor.spec`) |
| H6.S3.M4 pantalla real | ver «A medias» | decisión de producto sobre el periodo |

## Evidencia
```text
curl backoffice TEST -> 200, bundle main-LPDODJWR.js; /version.json -> index.html
ng test exportador.spec.ts -> Tests 3 passed (mutación: 3 failed)
CU13BilleteraAjenaTest -> 7 tests, 0 failures (mutación: 2 failed)
nucleo-financiero: test 145 · webTest 165 · testBarrido 4 · integrationTest 706 — 0 fallas
comun-web: test 52 · webTest 72 · integrationTest 11 — 0 fallas (ColectorCaidoWebTest 2/2, ArranqueConPrometheusRealTest 1/1)
auditoria: test 66 · webTest 82 · testBarrido 2 · integrationTest 3 — 0 fallas
verificar_criterios.py -> Sin divergencias (130 CU)
playwright vista-dec4 -> 1 passed; 30 capturas
```
- Artifact de capturas: **ninguno publicado**. Las 30 capturas (5 rutas × 3 anchos × 2 temas) se generaron con `apps/backoffice/e2e-real/vista-dec4.real.ts` en una máquina efímera, quedan ignoradas por git (regla 95.7.1) y se perdieron con ella; no hay URL que enlazar. Lo que sí quedó: el spec que las regenera contra el stack local y mi inspección de 4 de ellas descrita arriba. La prueba visual por tanto queda **sin adjunto verificable por terceros**.

Detalle de texto en `evidencia/`. Nota: la cifra de integración de `comun-web` tras el merge es la de la corrida previa (el filtro `--tests` de la última corrida se aplicó a la primera tarea).

## No cubierto
- Todo contra TEST con sesión real. `GET /indicadores` y la pantalla de sistemas con Prometheus. Las 28 lecturas sin rastro. Teclado, lector de pantalla y zoom 200 % de las pantallas capturadas. El rastro de lectura no se ejerció por el gateway ni con el front. La regresión completa de `grupos`, `aportes`, etc.: no se tocaron.
- Peldaño 6 (`REGRESSION_VERIFIED`) no se declara: ni «listo» ni «cerrado».

## Desvíos del plan
- Se agregaron H1.S4.M2 (Prometheus real) y H1.S5.M2 (gates) al ver que la prueba real era posible.
- El stack local falló dos veces por entorno: faltaba `argon2-cffi` en el Python del host y los clientes Angular generados salieron incompletos al generarlos todos a la vez (una carrera); se regeneró `identidad` sola. `clientes/` está gitignorado.
- 502 de `/notificaciones/plantillas` en la captura de mensajería: `ENVIRONMENT`, `notificaciones` no está en el stack de 8 servicios; la pantalla muestra su error accionable.

## Riesgos residuales
- Hallazgos de la inspección visual (no corregidos, fuera de alcance): en Admisiones (oscuro) la etiqueta «Identificador de la solicitud» tiene poco contraste y el texto del vacío habla de «cambiar de pestaña» sin pestañas visibles.
- `verificar_rutas_frontend.py` sigue en rojo por 14 rutas NUEVAS ajenas (publicidad/socios, cuentas-destino, acceso, algunas de archivos `.pruebas.ts`).
- Seguridad (regla 90.6): amenaza: leer saldo/movimientos de otra persona sin rastro. Control: `LecturaDeSaldo.java` y `ConsultarMovimientosBilletera.java` escriben `registro_acceso_datos` en la misma transacción; sin origen no se lee. Test: `CU13BilleteraAjenaTest` (3 nuevos; los 4 previos cubren la matriz negativa). Riesgo residual: otras 28 lecturas; `OrigenDeLaPeticion.ip()` toma `getRemoteAddr()`, que tras el gateway es el del proxy (la IP real exige confiar en una cabecera firmada: regla 98.6).
- Dinero (regla 91.6): no se calcula ni mueve ningún importe; no hay asientos, idempotencia ni redondeo que pegar. Declarado N/A.

## Decisiones y ambigüedades
| Decisión / ambigüedad | Supuesto tomado | A quién confirmar |
|---|---|---|
| `extraccion/accesos` | DESCARTADO por D9 (servidor registra) | Pablo |
| `extraccion/exportaciones` | La recomendación de mapear a `auditoria` no alcanza (regla 98.1); queda abierta | Pablo |
| Reparto de permisos de los 8 roles D6 | No se infiere; deny por omisión | Pablo / Seguridad |
| Atribución del rastro en listados | No decidida | Pablo / Cumplimiento |
| Periodo del tablero de sistemas | No decidido | Pablo |

## Procesos
Al cerrar: `dockerd`, contenedores (`dec4-pg`, Prometheus de Testcontainers) y Gradle se detienen; el servidor Angular y los 8 servicios locales ya se detuvieron. El stash `gradlew.bat CRLF preexistente` en `main` no es mío y queda intacto.
