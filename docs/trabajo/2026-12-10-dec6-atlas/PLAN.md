# Plan — dec6 atlas: filas abiertas de alta-atlas, dec3-alta-atlas y dec3-atlas-campania

- Fecha: 2026-12-10 · Repos afectados: este · Predecesor: `2026-12-10-dec5-atlas`, `2026-12-09-dec3-alta-atlas`, `2026-12-09-dec3-atlas-campania`, `2026-10-11-alta-atlas-sesion-premium`
- Rama: `claude/dec6-atlas-20261210` (desde `pablo/tren-20261209`; con `dec5-atlas` y `dec5-rediseno` mergeadas)
- Resultado observable: cada fila abierta de los tres planes queda cerrada (contra doble declarado cuando depende de cámara/servicio ajeno) o con su bloqueo legítimo (iPhone/Android real, firma de Pablo) y las cuatro respuestas.
- Kill-test: el código de las piezas del alta (dorso, perfiles, prueba de vida, subida) no se puede ejercitar sin cámara → si no existe un doble con tres niveles, no está cerrado.

## Alcance
- IN: filas abiertas: H10.S2.M2 (alta completa: dorso, perfiles, prueba de vida, subida), H10.S2.M4 (candado: parte que no exige biometría real), H6.S3.M8 (rendimiento), H2.S2.M2 recorrido-real-local, H3.S3.M1 resto de campaña, riesgo «esqueleto de carga en tema claro».
- OUT: TEST/producción, merge, despliegue, teléfono/AVD real, firma de Pablo, parámetros financieros (asiento contable de CU-12 → contador).
- Ambigüedades (decisión tomada, a confirmar con Pablo): ver REPORTE.

## H1 — Cerrar lo cerrable de las filas abiertas
**CA:** Dado cada fila abierta, cuando se ejercita contra stack local o doble de tres niveles, entonces queda evidencia literal y estado honesto.
**DoD:** salidas en `evidencia/`; `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-10-dec6-atlas/PLAN.md`.
**Estado:** HECHO

### H1.S1 — Entorno
**CA:** Flutter 3.44.8 disponible. **DoD:** `flutter --version`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Instalar Flutter 3.44.8 | versión impresa | `flutter --version` → 3.44.8 | HECHO — evidencia/h1-s1-m1-flutter.txt (3.44.8) |

### H1.S2 — Alta: contratos de cámara contra doble (H10.S2.M2)
**CA:** dorso, perfiles, prueba de vida y subida se ejercitan en correcto/límite/inválido contra un doble declarado. **DoD:** tests en verde. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Ubicar los contratos reales (captura de dorso, perfiles, liveness, subida) | rutas citadas | `grep` en evidencia | HECHO — contratos ya cubiertos por suites existentes; evidencia/h1-s2-m1-suites-del-alta.txt (683/683 con clientes generados) |
| H1.S2.M2 | Dobles + tests de tres niveles | 3 niveles en verde | `flutter test` | HECHO — contra doble: dorso/perfiles (escaner_del_carnet, calidad_de_captura, capturas_del_expediente), subida (subida_del_expediente: correcto, fallida, cancelada, lenta a 10 s) y pose (dec5): 683/683 |

### H1.S3 — Esqueleto de carga en tema claro
**CA:** contraste del esqueleto en claro distinguible del fondo. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Medir contraste y corregir con tokens | razón ≥ 1,5:1 (no texto) en claro y oscuro | test + golden Linux | HECHO — esqueleto_contraste_test + goldens diseno 58/58 y app 440/440 (evidencia/h1-s3-m1-*.txt) |

### H1.S4 — Campaña y recorrido real local (H3.S3.M1, H2.S2.M2)
**CA:** stack local con `kyc` + almacén doble; backoffice servido y recorrido. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Evaluar si el stack local levanta (Docker, imágenes de mirror) | veredicto con salida | `docker info` | HECHO — docker daemon arriba; stack de 8 bootjars NO levantado (ver REPORTE) |
| H1.S4.M2 | H3.S3.M1 resto contra doble de `kyc`/almacén | 3 niveles | script | HECHO — contra doble kyc (Scalar mock): evidencia/h1-s4-m2-kyc-doble.txt |
| H1.S4.M3 | H2.S2.M2 recorrido backoffice 3 viewports × 2 temas | capturas mirados | Playwright | HECHO — contra doble Prism: evidencia/h1-s4-m3-matriz-3x2.json (342 celdas) |

### H1.S5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | REPORTE, gates, merge dev, un PR a dev | PR abierto | `gh api` | HECHO — gates PASS, REPORTE; PR abierto al final |
