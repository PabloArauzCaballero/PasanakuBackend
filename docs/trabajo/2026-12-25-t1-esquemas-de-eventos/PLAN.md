# Plan — Los esquemas de los eventos dicen lo que se publica

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: `2026-12-25-t1-controles-que-mienten`
- Resultado observable: cada archivo de `contratos/esquemas-eventos` coincide con lo que el código publica, y CI lo exige.
- Kill-test: `python3 scripts/registrar_esquemas.py extraer --verificar` con deriva y CI en verde.

## Alcance
- IN: el extractor, los esquemas viejos, el control en CI y en los guiones de antes de subir, quién oye lo que cambia.
- OUT: subir esquemas a un registro, validar eventos al publicarlos o consumirlos, darle esquema a los 52 tipos que no lo tienen.
- Ambigüedades registradas: ninguna.

## H1 — Ningún esquema miente
**CA:** Dado un evento, cuando el código cambia lo que publica, entonces CI da rojo hasta que el esquema lo diga.
**DoD:** `extraer --verificar` sin deriva y dos fallas puestas a propósito, vistas.
**Estado:** HECHO

### H1.S1 — Poner al día y no volver a atrasarse
**CA:** ningún evento que se siga emitiendo pierde su esquema.
**DoD:** los comandos de la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Listar quién oye lo que cambia | cada cambio que no sólo agrega tiene sus oyentes | tabla del reporte | HECHO |
| H1.S1.M2 | El extractor conserva lo escrito a mano | regenerar no borra un evento vivo ni afloja un tipo | `python3 -I scripts/test_registrar_esquemas.py` | HECHO |
| H1.S1.M3 | Regenerar | 0 con deriva | `python3 scripts/registrar_esquemas.py extraer --verificar` | HECHO |
| H1.S1.M4 | Exigirlo en CI | un dato nuevo sin esquema da rojo | `python3 scripts/test_controles_en_rojo.py esquemas` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otras ramas cambian eventos | rojo al unir | `regenerar.sh` lo arregla solo; el mensaje dice cuál |
