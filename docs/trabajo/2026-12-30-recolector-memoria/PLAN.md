# Plan — el recolector de métricas rechaza datos por memoria

- Fecha: 2026-12-30 · Repos afectados: Pasanaku · Predecesor: E6 (tableros)
- Resultado observable: con la misma memoria, el recolector acepta las métricas de los 17 servicios sin responder 503.
- Kill-test: bajo la carga sintética, la configuración nueva sigue rechazando datos.

## Alcance
- IN: configuración del recolector de Coolify y su bloque en `scripts/generar_compose.py`; sus pruebas.
- OUT: subir memoria sin medir; el servidor; el recolector local con trazas y logs.
- Ambigüedades registradas: no hay datos del servidor (cuántas series llegan, si el reinicio fue por memoria); se piden al coordinador.

## H1 — El recolector no rechaza las métricas
**CA:** Dado el recolector con 256 MiB, cuando reciben las series de 17 servicios durante varios pasos, entonces no rechaza ninguna ni se reinicia.
**DoD:** carga sintética en Docker local antes y después; `test_generar_compose.py`; verificadores.
**Estado:** HECHO

### H1.S1 — Causa y corrección
**CA:** el de H1. **DoD:** el de cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Capturar lo que envía un servicio real | nombres y puntos de métrica reales | salida del recolector en `evidencia/` | HECHO |
| H1.S1.M2 | Reproducir el rechazo con la configuración actual | aparecen rechazos | guion de carga → conteo de 503 | HECHO |
| H1.S1.M3 | Corregir la causa sin subir memoria | 0 rechazos, 0 reinicios, lo que lee Prometheus no cambia | guion de carga y comparación de nombres | HECHO |
| H1.S1.M4 | Prueba que la sostenga y verificadores | en verde | `python3 scripts/test_generar_compose.py`, `verificar_*.py` | HECHO |
| H1.S1.M5 | Medir el margen con los servicios reales de TEST (antes: 22 copias en local, no se corrió) | 0 rechazos | `evidencia/test-en-vivo.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La carga sintética no es la del servidor | el margen real puede ser otro | declararlo y pedir las cifras |
