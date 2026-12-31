# Plan — dev en verde: dos causas

- Fecha: 2026-12-30 · Repo: AportaYa · Rama: `claude/f1-dev-verde-20261230` · Predecesor: la unión de los lotes (#1269, #1271).
- Resultado observable: la prueba de humo da 0 problemas y el guardado de archivos corta en su plazo.
- Kill-test: un `FALLA` en la prueba de humo sobre una base nueva, o un guardado que tarda más que el plazo más un segundo.

## Alcance
- IN: la cifra de R-AUD-01 y `AlmacenS3Adaptador.guardar` con sus pruebas.
- OUT: `pr1219`, cambiar plazos, reintentos.

## H1 — Las dos causas, resueltas
**CA:** dado `dev`, cuando corre la prueba de humo y la prueba del almacén, entonces las dos pasan.
**DoD:** `revisar_humo.py` con 0 problemas; `AlmacenColgadoTest` en verde, también con la CPU cargada.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Sellos: identificar, confirmar y corregir la cifra | 203 de 203 OK | prueba de humo sobre base nueva | HECHO |
| H1.S1.M2 | El plazo es de todo el guardado | corta antes de plazo + 1 s | prueba nueva en rojo antes y en verde después | HECHO |
