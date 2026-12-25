> **AVANCE: 3 / 4 — 75,0 %.** (solo las 4 filas de este trabajo; los planes de origen: recarga 22/55, plan-correcciones 13/70 sin cambio de conteo)

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec2-correcciones-resto-20261209`
- Peldaño de evidencia alcanzado: `TESTED` (pruebas web y unitarias con colaboradores mockeados). Nada llegó a `VERIFIED`: no hay prueba de punta a punta ni de la app.

Esta sesión cubrió una fracción pequeña del alcance pedido (≈62 filas abiertas en cuatro planes). Lo demás quedó sin tocar, con su estado original.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (H2.S1.M7 parcial, D28) | `cobrarAporte` responde 410 `AP-CU21-11` sin efecto; contrato, mock, Postman y catálogo regenerados | `./gradlew :servicios:aportes:spotlessApply :servicios:aportes:webTest :servicios:aportes:test` | PASS: test 97/0, webTest 116/0 · `evidencia/M7-cobrarAporte-410-D28.txt` |
| H1.S1.M2 (recarga H4.S1.M1) | El contrato de recarga genera y compila | `./gradlew :servicios:nucleo-financiero:generateJooq --rerun :servicios:nucleo-financiero:generarServidorOpenApi :servicios:nucleo-financiero:compileJava` | PASS, exit 0 · `evidencia/h4s1m1-contrato.txt` |
| H1.S1.M3 (ejec15) | Las 4 filas H7 contaban TODO por formato | `plan_status.py` | origin/dev ya traía el arreglo: 33/33; se tomó su versión |

Gates de CI a mano tras `git merge origin/dev`: `verificar_criterios.py` sin divergencias; generadores (`generar_ddl`, `catalogo_de_datos --escribir`, `inyectar_metadata`, `generar_catalogo_operaciones`, `generar_postman`, `generateOpenApiClients`) sin diff; `testBarrido` + `spotlessCheck` BUILD SUCCESSFUL (exit 0).

## A medias
### H1.S1.M4 (H0.S1.M2) — stack local con healthchecks
- Qué anda: dockerd arranca; el compose se genera y parsea; postgres y kafka se descargan.
- Qué no anda: `quay.io/minio/minio` responde 401 por el proxy del entorno (ENVIRONMENT).
- Qué falta exactamente: en una máquina con acceso a quay.io, `docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml --profile todo up -d --build --wait`, `docker compose ps` y `curl /actuator/health` por servicio.
- Dónde quedó: sin cambios de código; evidencia en `evidencia/h0s1m2-stack-local-2026-12-09.txt`.

### H2.S1.M7 (plan-correcciones) — sigue A MEDIAS
- Qué anda: el 410 de `cobrarAporte` (D28).
- Qué no anda: `pago.es_manual`, estados `REPORTADO_POR_USUARIO`/`EN_VERIFICACION`, pantalla «declarar aporte».
- Qué falta: quitarlos del modelo, DDL, volumen y app; regenerar.
- Dónde quedó: esta rama, compila.

## Pendiente
Todas las demás filas abiertas de los cuatro planes quedan en su estado previo (no se tocaron en esta sesión): plan-correcciones H1.*, H2.S1.M1/M3/M4/M5/M8/M9, H3.* (salvo las excluidas por la tarea); recarga H4.S3.M3, H4.S4.M1, H5.*, H6.S2.M2, H7.S2.M3/M4; cierre-tanda2 H1.S1.M2–M5. Bloqueos de entorno comprobados: no hay Flutter/Dart (filas H5 de recarga y H1.S4.M1), `quay.io` inalcanzable (H0.S1.M2).

## Evidencia
Ver `evidencia/` (copias de las pegadas en cada plan de origen).

## No cubierto
- 410 de `cobrarAporte` no ejercitado contra la app móvil real ni contra base real (tests web con casos de uso mockeados).
- Clientes Dart/Angular no regenerados fuera de `generateOpenApiClients` (sin diff).
- Compatibilidad de clientes viejos con el contrato de recarga no ejercitada.

## Desvíos del plan
Plan creado después de la primera edición de código (el `PLAN.md` maestro `2026-11-21-plan-correcciones` ya existía en disco, así que el candado no bloqueó); se deja constancia.

## Riesgos residuales
Retirar `cobrarAporte` rompe la app desplegada anterior por decisión de Pablo (D28); el mensaje pide actualizar.

## Decisiones y ambigüedades
- D28 aplicada. `estado` de `SalidaRecarga` queda string (no enum) para no romper clientes: confirmar con Pablo si quiere el enum.
- Código de error nuevo `AP-CU21-11`: sin confirmar numeración con Pablo.
