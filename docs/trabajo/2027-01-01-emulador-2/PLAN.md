# Plan — segunda tanda del emulador

- Fecha: 2027-01-01 · Rama: `claude/f1-emulador-2-20270101` (desde `origin/dev` 54e1d62333) · Predecesor: `../2026-12-31-emulador-nube/`
- Resultado observable: en el emulador de GitHub Actions, contra la pila local, la cámara muestra la vista previa de un grupo y las casillas de la matriz que se pueden ejercitar quedan con su corrida anotada.
- Kill-test: una casilla o fila marcada sin línea `FILA|…|PASS` o captura de una corrida que la respalde.

## Alcance
- IN: `scripts/emulador/`, `scripts/puente_telefono.py`, `apps/movil/integration_test/emulador/`, `t01` y `t10` de `integration_test/telefono/`, la prueba de widget de 429/503, `emulador-android.yml`, la matriz de t2 y las filas que cita.
- OUT: `despliegue/`, `docs/trabajo/2026-12-25-d1-pases/`, producto, goldens, PR ajenos, TEST, teléfono físico.
- Decisión del dueño (2027-01-01, por clic; me la transmitió la sesión coordinadora): ver una pantalla o un QR en el emulador Android de la nube vale donde la tarea pide teléfono real, declarando que fue en emulador. No vale para iPhone, rendimiento ni prueba de rostro. Reemplaza el límite inicial «las filas que piden teléfono físico no se cierran».
- Ambigüedades: «publicar el grupo» — no hay operación de publicar: el grupo pasa solo a `ABIERTO_A_INSCRIPCION` cuando `tarifas` congela el precio (`grupos.yaml`, CU-20). Supuesto: esperar ese estado antes de invitar.

## H1 — Lo que quedó a medias y no pide teléfono
**CA:** Dado el emulador y la pila local, cuando corre el workflow, entonces cada afirmación tiene su línea literal.
**DoD:** corrida de `emulador-android.yml` en verde, capturas miradas, pruebas de widget y `dart analyze` en verde.
**Estado:** HECHO

### H1.S1 — Código
**CA:** cada cambio ejercitado. **DoD:** el de cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La prueba de recarga distingue 429 de 503 | cada estado exige su texto | `flutter test test/widget/dinero_con_limite_o_servicio_caido_test.dart` | HECHO — [pruebas.txt](evidencia/pruebas.txt) |
| H1.S1.M2 | `t01` y `t10` usan los botones que Inicio muestra hoy | pasan enteras en el emulador | job `pago` | HECHO — [emulador.txt](evidencia/emulador.txt) |
| H1.S1.M3 | Vista previa del grupo leída por la cámara | la tarjeta del grupo aparece tras escanear, sin unirse | job `grupo` | HECHO — [emulador.txt](evidencia/emulador.txt) |
| H1.S1.M4 | Grupo lleno en pantalla | el enlace de un grupo sin cupos lo dice y no ofrece pedir unirse | job `grupo` | HECHO — [emulador.txt](evidencia/emulador.txt) |
| H1.S1.M5 | Tienda: lista con y sin resultados, ficha de negocio, calificar sin comprar, servicio apagado | cada caso con su línea y captura | job `tienda` | HECHO — [emulador.txt](evidencia/emulador.txt) |

| H1.S1.M6 | Mis cobros por reclamar en el emulador (novena-dinero H1.S1.M23) | vacío contra el servicio; cargando, error y datos con doble declarado, claro y oscuro | job `pago` | HECHO — [emulador.txt](evidencia/emulador.txt) |

### H1.S2 — Documentos
**CA:** ninguna casilla cambia sin corrida. **DoD:** `grep` sobre la matriz y `plan_status.py`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Matriz: cada casilla «sin probar» con su corrida o su motivo | las 22 líneas revisadas | `grep -n -i "sin probar"` sobre la matriz | HECHO — ver REPORTE |
| H1.S2.M2 | Filas de origen al día (emulador-nube H2.S1.M2, rediseño H6.S2.M10, t2 H3.S5.M10, cierre H1.S2.M10, rediseño H6.S3.M5, alta-atlas H10.S2.M2, dec3-alta-atlas H1.S1.M4, novena-dinero H1.S1.M23) | estado según evidencia | `plan_status.py --path <plan>` | HECHO — ver REPORTE |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El runner no aguanta seis servicios y el emulador | el job `grupo` no termina | APK antes del emulador, intercambio de 8 GB, solo esos servicios |
| `flutter drive` no engancha con la VM | la prueba no empieza | se clasifica `ENVIRONMENT` y se repite el job una vez, declarado |
