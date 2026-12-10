> **AVANCE: 5 / 11 — 45,5 %.**

# Reporte — Correcciones H3.S6, H3.S7 y H3.S8 (rama `claude/dec6-corr-h3d-20261210`)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Plan de origen: `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md`
- Rama: `claude/dec6-corr-h3d-20261210`, desde `origin/pablo/tren-20261209` + `dec5-correcciones-impares` + `origin/dev`.
- Peldaño de evidencia alcanzado: **TESTED** en backend (`garantia`, `transparencia`, `tarifas`: pruebas dirigidas y regresión de cada módulo en verde contra Postgres real). Textos: **RUNS** (`apps/web` 18/18) y **WRITTEN** en la app Flutter (no hay SDK en el entorno). No hay peldaño VERIFIED: no se ejercitó ningún servicio levantado de punta a punta ni se miró consola y red.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S6.M1 | Sin FIRME no hay sanción: `Firmeza` (pura, reloj por argumento) y compuerta en CU-27 (`AP-CU27-08`) | `./gradlew :servicios:garantia:integrationTest --tests '*CU27FirmezaTest'` y `:test --tests '*FirmezaTest'` | PASS, 6/6 y 7/7 · `evidencia/regresion-garantia-transparencia-tarifas.txt` |
| H3.S6.M2 | Apelación del descargo rechazado resuelta por otra persona; ni imputado ni quien resolvió el descargo (caso de uso + trigger `R-GAR-17`); ajeno = 404 | `integrationTest --tests '*CU25ApelacionTest'` y `webTest --tests '*ApelacionDelDescargoWebTest'` | PASS, 9/9 y 8/8 |
| H3.S7.M2 (contra doble) | Porcentaje del fondo por nivel al iniciar el ciclo; falla cerrado | `:servicios:garantia:test --tests '*PorcentajeDelFondoDelCicloTest'` | PASS, 7/7 · declarado contra un doble de `transparencia` |
| H3.S8.M1 | Seis textos sin «el fondo cubre la entrega» / «una persona revisa…» | `grep -rniE "el fondo cubre la entrega\|una persona revisa" …` | sin resultados · `evidencia/h3-s8-m1-grep-frases-prohibidas.txt`; `ng test` 18/18 |
| H3.S8.M4 (registro) | Un grupo en curso conserva lo congelado; cuatro ojos y autorización negativa | `:servicios:tarifas:integrationTest --tests '*CU132*'`, `webTest --tests '*ParametrosWebTest'` | PASS, 5/5 + 10/10 y 9/9 |

## A medias
### H3.S7.M1 — Calificación solo con hechos
- Qué anda: puntaje determinista (3/3, dec5); reseñas entre personas retiradas con 410 `AP-CU76-07` (`ResenaRetiradaWebTest` 2/2; no alimentaban ningún factor).
- Qué no anda: el participante no puede reclamar un error de calificación; `CU52AtenderReclamo.ingresar` existe sin ruta HTTP.
- Qué falta exactamente: `POST /reclamos/propios` en `cumplimiento` (usuario del token, categoría SERVICIO, idempotente) y su matriz negativa.
- Dónde quedó: en la rama, compila, tests en verde.

### H3.S7.M3 — Rachas y «Grupo perfecto»
- Qué anda: `RachaDePuntualidad` y `GrupoPerfecto` (clave determinista por grupo y ciclo), `RachaYGrupoPerfectoTest` 9/9.
- Qué no anda: el logro no se persiste ni se devuelve el fondo antes.
- Qué falta exactamente: tabla del logro de grupo con `UNIQUE(clave_idempotencia)` (se define en el modelo y se genera con `generar_ddl.py`), consumidor del cierre del ciclo y evento hacia `garantia` (CU-29).
- Dónde quedó: dominio puro en la rama, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S7.M4 | TODO | SDK de Flutter en el entorno y la API de racha/nivel/avance (S7.M2–M3) |
| H3.S8.M2 | TODO | Endpoint de lectura entre servicios con credencial de servicio y cliente con circuito en `garantia`/`entregas` |
| H3.S8.M3 | TODO | Retirar descuento/promoción/exención de `CU36ResolverPrecio` y verificar la línea aparte del QR |
| H3.S8.M5 | TODO | Dato de `grupos` (no iniciados) tras un contrato y pantalla con capturas |
| H3.S8.M7 | BLOQUEADO | Externa: no se tocó (firma de Cumplimiento) |

## Evidencia
- `evidencia/regresion-garantia-transparencia-tarifas.txt`: recuento de pruebas por corredor (garantia 93 unit / 160 integración / 76 web / 6 contrato; transparencia 44 / 184 / 72 / 4), todo sin fallos.
- `evidencia/h1-garantia-regresion.txt`: regresión previa de garantia.
- `evidencia/h3-s8-m1-grep-frases-prohibidas.txt` y `evidencia/h3-s8-m1-web-spec.txt`.

## No cubierto
- Ninguna prueba ejercitó un servicio levantado ni la consola y la red.
- La apelación no tiene pantalla (ni web ni app); solo contrato HTTP y casos de uso.
- Contra los colaboradores reales: `transparencia` real para el nivel (S7.M2); nada se probó contra Kafka.
- Prueba visual de los textos (regla 95.7): no se tomaron capturas; los textos de la app no se compilaron (sin Flutter).
- La reputación no baja desde `garantia` en ningún camino hoy (no hay consumidor); la compuerta cubre la sanción (restricción), no un evento de reputación inexistente.

## Desvíos del plan
- El plan listaba S7.M1 con reclamo; quedó A MEDIAS por falta del endpoint.
- `generar_ddl.py` regeneró `docs/Modelos` con deriva ajena a este trabajo; no se incluyó. Sí se incluyeron las salidas de `generar_postman.py` y `generar_catalogo_operaciones.py` de los dos servicios tocados.

## Riesgos residuales
- `plazo-de-apelacion` (P5D) vive en `application.yml`, igual que `plazo-de-descargo`; H3.S8.M2 pide moverlos al registro.
- El texto del fondo (`landing`, `apps/web`) promete la devolución al cierre, que depende de H3.S3.M6 (sesión de impares).
- Se retiró la publicación de reseñas (410): cualquier cliente que la usara recibe 410; no se encontró ninguno en `apps`.

## Decisiones y ambigüedades (supuestos a confirmar con Pablo)
- **A1** «FIRME» = plazo de descargo vencido sin descargo; o descargo rechazado y plazo de apelación vencido; o apelación rechazada. Se mide con el reloj inyectado.
- **A2** La apelación la resuelve otra persona con `INCUMPLIMIENTO_RESOLVER`; aceptada → `SUBSANADO`; plazos de apelación y de resolución P5D.
- **A3** Los textos de S8.M1 se aplicaron como propuesta de Claude, sin aprobación aún de Pablo.
- **A4** Las reseñas entre personas se retiran (410, mismo patrón que D13), sin borrar lo guardado.
- **A5** Parámetros S7.M2 contra una tabla sintética de prueba; los valores reales los carga el registro (D32).
