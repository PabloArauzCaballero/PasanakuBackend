# Plan — El CI de dev compara contra la última corrida verde (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: hallazgo de F1 en 971a29d0a
- Resultado observable: lo que una corrida cancelada no llegó a probar lo prueba la siguiente.
- Kill-test: dos fusiones canceladas y una tercera que solo toca documentos. Si la tercera omite lo de las otras, sigue mal.

## Alcance
- IN: `scripts/ci/base_del_ci.py`, el escaneo de secretos de la corrida a mano, sus pruebas, los tres pasos de `ci.yml` que comparan y `sin_capturas.sh`.
- OUT: `cancel-in-progress`, el mapa de impacto y los demás flujos.
- Ambigüedades registradas: ninguna de negocio.

## H1 — Ningún cambio queda sin probar
**CA:** Dado un push a dev, cuando hay corridas canceladas antes, entonces se compara contra la última verde de confianza; si
no se sabe cuál es, corre todo.
**DoD:** la prueba con historia real de git y la comparación sobre 971a29d0a. **Estado:** HECHO

### H1.S1 — Elegir la base
**CA:** nunca corre menos de lo debido. **DoD:** `test_base_del_ci.py`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El guion y su prueba | Los 18 casos dan lo esperado | `python3 -I scripts/ci/test_base_del_ci.py` → 0 | HECHO |
| H1.S1.M2 | Los pasos de CI que comparan lo usan | Clasificar, portal del socio y capturas | YAML válido; `grep event.before` | HECHO |
| H1.S1.M4 | En un PR, la base es la punta de dev que ya trae la fusión de prueba | Lo de dev no cuenta como propio; un cambio propio en la app dispara iOS | la misma prueba, con el clasificador real | HECHO |
| H1.S1.M3 | Capturas nuevas en un push a dev | Una captura agregada da rojo | `sin_capturas.sh` antes y después | HECHO |

### H1.S2 — La corrida a mano puede terminar en verde
**CA:** escanea lo que lleva ese commit, sin excepciones nuevas. **DoD:** `test_escanear_secretos.sh`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Escanear desde la última historia revisada completa | Un hallazgo nuevo frena; sin punto de partida, falla | `bash scripts/ci/test_escanear_secretos.sh` → 0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Tomar por buena una corrida verde parcial | Vuelve el hueco | Solo sirve si su `ci.yml` ya usaba el guion, o si corrió todo |
