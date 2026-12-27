# Plan — Controles que daban verde sin haber mirado

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: #1069 (de ahí salen varios de estos controles)
- Resultado observable: cada control del repositorio da rojo con la falla que busca, y también si no encontró nada que mirar.
- Kill-test: vaciar la carpeta que recorre un control; si da verde, esto no está hecho.

## Alcance
- IN: `.github`, `scripts`, `despliegue` y `gradle`: `| grep -q` y `| head` que deciden algo, `|| true` que tapa un error, pasos que terminan en verde sin mirar; un solo comparador de esquemas; un solo sentido por número de alarma; los ejemplos contra su contrato en `antes_de_subir.sh`.
- OUT: agregar reglas nuevas a los controles, cambiar topes, los guiones de evidencia bajo `docs/`.
- Ambigüedades registradas: ninguna.

## H1 — Un verde quiere decir que se miró
**CA:** Dado un control, cuando se le pone una falla o se le vacía lo que mira, entonces da rojo y dice cuál.
**DoD:** `python3 scripts/test_controles_en_rojo.py` y `bash scripts/ci/test_esquema_comparar.sh`.
**Estado:** HECHO

### H1.S1 — Encontrar, corregir y dejar la prueba
**CA:** los que mentían quedan corregidos y CI los vuelve a probar en cada corrida.
**DoD:** los mismos dos comandos, corridos por CI.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Revisar cada uso que decide algo | hay una lista de los que mienten | tabla del reporte | HECHO |
| H1.S1.M2 | Corregirlos | cada uno da rojo con su falla | `python3 scripts/test_controles_en_rojo.py` → 0 sin ver | HECHO |
| H1.S1.M3 | Un solo comparador de esquemas | ve cada clase de diferencia | `bash scripts/ci/test_esquema_comparar.sh` → todo PASS | HECHO |
| H1.S1.M4 | Un número de alarma, un solo sentido | dos nombres para un número da rojo | `contractTest --tests '*AlarmasConUnSoloNombre*'` | HECHO |
| H1.S1.M5 | `antes_de_subir.sh` corre todos los controles y los ejemplos | un ejemplo roto da rojo antes de subir | `bash scripts/antes_de_subir.sh` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un control nuevo entra sin su falla | vuelve el problema | el encabezado de la prueba lo pide; no se exige solo |
