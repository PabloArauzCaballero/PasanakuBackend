# Plan — Los tópicos y las colas muertas que no se creaban (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-control-referencias`
- Resultado observable: en TEST, un mensaje que falla no detiene el chat en vivo, los avisos de mensajes ni los avisos de
  acceso de operadores; y los avisos de incidentes de seguridad, riesgo operativo y planes vencidos se publican.
- Kill-test: con un broker sin creación automática y los tópicos de `listar_topicos.py`, mandar un mensaje ilegible a cada
  uno de los tres oyentes. Si el siguiente no se procesa, el defecto sigue.

## Alcance
- IN: `scripts/listar_topicos.py`, su prueba y su paso en el CI.
- OUT: los oyentes, `crear-topicos.sh` y el broker de TEST (los tópicos se crean al correr ese guion en el pase).
- Ambigüedades registradas: ninguna.

## H1 — Todo tópico que se escucha tiene su cola muerta
**CA:** Dado un oyente escrito de cualquier forma, cuando se listan los tópicos, entonces sale su cola muerta; y si no se
puede leer, el guion falla en vez de omitirlo.
**DoD:** `test_listar_topicos.py` en verde y en el CI; reproducción con broker real. **Estado:** HECHO

### H1.S1 — Leer los oyentes por constante
**CA:** el del hito. **DoD:** los de cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Resolver constantes, sumas, constantes de otra clase y arreglos mixtos | la lista suma tres colas muertas y nada más | `python3 -I scripts/test_listar_topicos.py` → OK | HECHO |
| H1.S1.M2 | Lo que no se puede leer corta con error | salida 2 y nada en la salida normal | oyente con `topics = tema()` | HECHO |
| H1.S1.M3 | La prueba corre en el CI | paso 6b4 | `.github/workflows/ci.yml` | HECHO |
| H1.S1.M4 | Reproducción con los tres oyentes reales | antes detenidos, después avanzan | prueba temporal, `evidencia/broker.txt` | HECHO |
| H1.S1.M5 | Lo que se emite con un prefijo que no es un servicio también tiene tópico | la lista suma los seis de cumplimiento | `python3 -I scripts/test_listar_topicos.py` → OK | HECHO |
