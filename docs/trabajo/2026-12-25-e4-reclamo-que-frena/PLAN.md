# Plan — garantia sabe si un reclamo frena una restricción

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: `2026-12-25-e4-descargo-por-mora` (el hueco apareció al recorrerlo)
- Resultado observable: con los permisos reales, `garantia` restringe a quien tiene la deuda firme y ningún reclamo abierto, y no restringe a quien tiene uno.
- Kill-test: con la cuenta de servicio real y la semilla del repo, restringir a alguien sin reclamos. Hoy da 422 `AP-CU27-07`.

## Hechos
- `EfectoDeReclamosPorHttp` pregunta con el token de quien llama; a esa ruta solo llega `SERVICIO_GARANTIA`, que no tiene `RECLAMO_VER`: `cumplimiento` responde 403 y se frena siempre.
- `/reclamos/usuarios/{id}/efecto` devuelve cada caso con su rastro: es demasiado para esta pregunta.
- El ensayo de integración lo tapaba con una persona inventada con los dos permisos (`h14.py`).
- `organizador` (CU-93) no tiene el problema: lo llama una persona de Operaciones que ya tiene `RECLAMO_VER`.

## Alcance
- IN: ruta de solo sí o no en `cumplimiento`, permiso propio, rastro, el adaptador de `garantia`, el pacto y el ensayo.
- OUT: `/efecto`, `organizador`, `RECLAMO_VER`, la regla de qué reclamo frena, quién dispara la restricción.
- Ambigüedades: hoy nada llama a la restricción (CU-27 dice «el sistema»; no hay tarea ni pantalla). Se avisa a la orquestadora.

## H1 — La pregunta se contesta con el permiso justo
**CA:** Dada una deuda firme, cuando `garantia` restringe con su cuenta real, entonces procede sin reclamos, y con uno abierto o sin respuesta de `cumplimiento` no.
**DoD:** suites de `cumplimiento` y `garantia`, contrato, y recorrido con los servicios levantados.
**Estado:** A MEDIAS

### H1.S1 — cumplimiento contesta sí o no
**CA:** la cuenta de `garantia` recibe un booleano y nada más; cualquier otra identidad, 403. **DoD:** `:servicios:cumplimiento:check integrationTest contractTest`. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ruta `frena-deuda` y su permiso | 200 con dos campos; `/efecto` sigue en 403 para esa cuenta | `FrenoDeReclamoPactoWebTest` | HECHO |
| H1.S1.M2 | Cada consulta deja rastro | una fila por consulta; sin rastro no hay respuesta | `CU52FrenoDeReclamoTest` | HECHO |

### H1.S2 — garantia pregunta con su cuenta
**CA:** todo lo que no sea un «no frena» de esa persona frena. **DoD:** `:servicios:garantia:check integrationTest`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Adaptador con credencial de servicio | correcto, límite e inválido contra el pacto | `EfectoDeReclamosPorHttpTest` | HECHO |
| H1.S2.M2 | El ensayo usa la cuenta real | sin persona inventada | lectura de `h14.py` y recorrido | HECHO (2026-12-27): `recorridos.py reclamos` con los servicios juntos, 10 PASA y 0 FALLA; restringe una cuenta con solo el rol `SERVICIO_GARANTIA` ([salida](../2026-12-27-cierre-recorridos/evidencia/reclamo-que-frena.txt)) |

### H1.S3 — Recorrido real
**CA:** con los permisos de la semilla: sin reclamo restringe, con reclamo no, con `cumplimiento` apagado no. **DoD:** `evidencia/recorrido-real.txt`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Los tres casos con servicios reales | 201, 422 y 422 | `evidencia/recorrido-real.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La política de fila esconde los reclamos ajenos y se lee «no frena» | restringe a quien reclama | se lee como sistema y se prueba con el rol real de la base |
| Bases existentes sin el permiso | sigue frenando siempre | la semilla lo agrega; se prueba sobre una base ya sembrada |
