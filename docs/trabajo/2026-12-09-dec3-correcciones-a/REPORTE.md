> **AVANCE: 8 / 10 — 80,0 %.** (plan de esta sesión; plan maestro de correcciones: 19 / 70 — 27,1 %, antes 14 / 70)

# Reporte — Correcciones H0–H2 abiertas, tercera ronda (dec3-correcciones-a)

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-correcciones-a-20261209`
- Peldaño de evidencia alcanzado: `TESTED` por área con suites contra base real (PostgreSQL 16 en Testcontainers) y `RUNS` para los typechecks; `VERIFIED_FUNCTIONAL_ONLY` en lo visual (no se tocó UI). No se declara `REGRESSION_VERIFIED`: no se corrió la regresión completa del monorepo.
- Entorno nuevo de esta sesión: Flutter 3.44.9 / Dart 3.12.2 descargado de `storage.googleapis.com` (no estaba instalado) y Docker con `sudo dockerd`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `CampoMonto` interpreta «12.50»→12.50 y «1.250,50»→1250.50 con los 37 vectores compartidos | `flutter test` (diseno_flutter, sin `test/capturas`) | PASS 466/466, `evidencia/h1s4m1-diseno-flutter.txt` |
| H1.S1.M2 | `flutter analyze` de `diseno_flutter` y `apps/movil` | `flutter analyze` | PASS 0 problemas, `evidencia/h1s4m1-movil-analyze.txt` |
| H1.S1.M4 | Doble envío con base real en entregas (30), garantia (137), nucleo-financiero (129 + 13 de pago al aliado) | `./gradlew ...integrationTest` | PASS 0 fallos, `evidencia/h1s1m4-resumen.txt` |
| H1.S1.M5 | `pago.es_manual` y estados manuales de la obligación fuera de modelo, DDL, semillas, contrato y código | `aplicar.sql` x2 + humo + `aportes` test/webTest/integrationTest | PASS: humo 163 OK/0 FALLA; 101/124/272 sin fallos, `evidencia/h2s1m7-*.txt` |
| H1.S1.M6 | Clientes, mocks, postman y catálogos regenerados sin respaldo | `generateOpenApiClients`, `yarn typecheck`, `yarn test:front`, `flutter analyze` | PASS rc=0; backoffice 1687/1687, `evidencia/h2s1m4-*.txt` |
| H1.S1.M8 | `garantia` 3.0.0 sin las 6 rutas `/garantia/respaldo/*` | webTest + integrationTest + grep | PASS garantia 69/65/137, entregas 233, nucleo 145/165, `evidencia/h2s1m1-*.txt` |
| H1.S1.M9 | `tarifas` 2.0.0 sin `EntradaPublicacion.aprobadoPor` (400 AP-VAL-02) | `:servicios:tarifas:test webTest` | PASS 77/66, `evidencia/h1s2m1-aprobadopor.txt` |
| H1.S1.M10 | BOLA real corregido: `CU18.disponibilidad` revelaba la cuenta de otra persona | `AislamientoDeCuentaDestinoTest` (fallaba antes, pasa después) + `*CU18*` | PASS 51/51, `evidencia/h1s2m3-entregas-cu18.txt` |

Filas del plan maestro cerradas (con D donde aplica): H1.S1.M4, H1.S2.M1 (D28 y regla 96.2.2), H2.S1.M1, H2.S1.M4, H2.S1.M7 (D28, D17).

## A medias
### H1.S2.M3 — matriz negativa de autorización (plan maestro) / H1.S1.M3 (este plan)
- Qué anda: `scripts/verificar_matriz_negativa.py` (self-test en tres niveles, puerta en `ci.yml` paso 6b2, tope por servicio en `docs/auditoria-produccion/matriz-negativa-tope.json`) y `docs/auditoria-produccion/matriz-negativa.md`: 176 endpoints con `{id}` con prueba negativa, 117 huecos después del merge con dev. Un BOLA real encontrado y corregido (H1.S1.M10).
- Qué no anda: es estática (no ejecuta); 117 endpoints con identificador de recurso sin método de prueba que afirme 401/403/404 (garantia 10, grupos 11, identidad 16, publicidad 27, conversaciones 16 …).
- Qué falta exactamente: escribir la prueba de cada hueco contra base real y bajar el tope con `--bajar-tope`; empezar por los de dinero y datos de persona (garantia, grupos, identidad).
- Dónde quedó: rama `claude/dec3-correcciones-a-20261209`, compila, gates en verde.

### H1.S4.M1 — `CampoMonto`
- Qué anda: unidad, widget y goldens de `diseno_flutter` 466/466, `flutter analyze` 0 en `diseno_flutter` y `apps/movil`, 1161 pruebas de `apps/movil` en `test/pasanaku`, `test/widget`, `test/billetera`, `test/unidad`.
- Qué no anda: nada observado.
- Qué falta exactamente: la prueba en dispositivo (iPhone de Pablo; no es de esta sesión).
- Dónde quedó: sin cambios de código en Flutter; solo evidencia.

### H0.S1.M2 — stack local con healthchecks
- Qué anda: Docker, Postgres 16 en 5433 y `aplicar.sql` x2 en base nueva (usados para jOOQ y para las suites).
- Qué no anda: `quay.io/minio/minio` da 401 por el proxy; no se construyeron las 17 imágenes ni se hicieron healthchecks.
- Qué falta exactamente: `docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml --profile todo up -d --build --wait`, luego `docker compose ps` y `curl /actuator/health` por servicio, en una máquina con quay.io o con un espejo de minio.
- Dónde quedó: sin cambios; `evidencia/F0/h0s1m2-stack-local-2026-12-09.txt` de la sesión anterior.

### H1.S2.M2, H2.S1.M3, H2.S1.M5, H2.S1.M6 (sin cambios de código)
- H1.S2.M2: faltan `diasMora`/`montoInvolucrado`/disolución (garantia) y `deducciones` (entregas); sus fuentes (aportes, mayor) las construye H3.S2/H3.S3 de la otra sesión.
- H2.S1.M3: la cuenta lógica `RESERVA_RESPALDO` (9.x) es hoy la del recargo por mora; renombrarla es de H3.S3.M4 y de una decisión de contabilidad.
- H2.S1.M5: `DROP COLUMN` en TEST/producción con respaldo verificado (lo aplica Pablo) y regenerar la bóveda.
- H2.S1.M6: CU-90/91/92, tablas y rol en `servicios/organizador`, consumo de `publicidad`; depende de decidir CU-93 y el destino de `publicidad`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M8 | TODO | Cada aprobación eliminable se retira cuando exista su sustituto de F3 (entrega, fondeo y desembolso automáticos): sesión dec3-correcciones-b |
| H2.S1.M9 | TODO | H3.S3.M4 (modelo A: el recargo por mora usa hoy `FONDO_GARANTIA` y `monto_cubierto_garantia`) |

## Evidencia
Índice en `evidencia/`: `h1s4m1-*`, `h1s1m4-*`, `h1s2m1-*`, `h1s2m3-*`, `h2s1m1-*`, `h2s1m4-*`, `h2s1m7-*`, `gates-a-mano.txt`.
```text
$ python3 scripts/verificar_criterios.py
Sin divergencias entre la boveda y el codigo.
$ ./gradlew testBarrido --no-parallel   -> BUILD SUCCESSFUL in 3m 8s
$ ./gradlew spotlessCheck               -> rc=0
$ python3 scripts/verificar_matriz_negativa.py -> TOTAL con=176 huecos=117
generadores (generar_ddl, catalogo_de_datos --escribir, inyectar_metadata, matriz_de_pruebas, generateOpenApiClients): sin diff nuevo
```

## No cubierto
- Prueba en dispositivo de `CampoMonto`; goldens de `test/capturas` de `diseno_flutter` (comparan contra PNG que no están versionados: 58 fallan igual en `dev`).
- Los suites completos de `grupos`, `identidad`, `cumplimiento`, `notificaciones`, etc.: no se tocaron sus fuentes.
- `DROP COLUMN pago.es_manual` y `DROP` de las columnas de aval en TEST/producción; consulta de asientos 9.x en TEST.
- La matriz negativa no ejecuta endpoints.
- No se corrió la regresión completa del monorepo (peldaño 6).

## Desvíos del plan
- La fila H1.S2.M1 pedía 422 por campo no declarado; se siguió el patrón del repo, 400 AP-VAL-02 (`PagoConSaldoWebTest`).
- El test del BOLA se nombró `AislamientoDeCuentaDestinoTest` y no `CU18…`: `verificar_criterios.py` exige que toda prueba `CU18*` tenga su criterio en la bóveda.

## Riesgos residuales
- `garantia` 3.0.0 y `tarifas` 2.0.0 son cambios incompatibles de contrato; se verificó por búsqueda que ningún cliente del monorepo los usa, pero una app móvil desplegada antes no se puede verificar desde aquí. D30 (beta cerrada) acota el riesgo.
- 117 endpoints sin prueba negativa de objeto ajeno: el tope impide que crezcan, no que sigan existiendo.

## Decisiones y ambigüedades
- Se retiraron ya las rutas de respaldo y `aprobadoPor` con versión mayor y fecha de retiro = esta versión, porque el producto no está en producción (D30) y nadie las consume. Confirmar con Pablo si prefiere conservar la convivencia hasta 2027-02-28 (la fecha que había declarado F1.L5.M28).
- Flutter se instaló en `/opt/flutter-dl` fuera del repo; no se commiteó nada de él.
