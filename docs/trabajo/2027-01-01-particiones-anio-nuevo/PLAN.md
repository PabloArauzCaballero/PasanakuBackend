# Plan — El esquema no se puede aplicar desde el 1 de enero de 2027

> **AVANCE: 2 / 3 — 66,7 %.**

- Fecha: 2027-01-01 · Repos afectados: este · Predecesor: `2027-01-01-prueba-anio-nuevo`
- Resultado observable: el esquema se vuelve a aplicar sobre una base que ya tiene las particiones del año anterior.
- Kill-test: el bloque de particiones con fecha 2027-01-01 sobre meses cortados a la medianoche de La Paz da `would overlap partition`.

## Alcance
- IN: el bloque mensual de `scripts/generar_ddl.py`, los tres `.sql` generados y su prueba en CI.
- OUT: mover los cortes de las particiones que ya existen; `fn_webhook_mantener_particiones`.
- Ambigüedades registradas: ninguna.

## H1 — El esquema se aplica en enero
**CA:** Dada una base con los 24 meses del año anterior cortados a la medianoche de La Paz o en UTC, cuando se aplica el esquema dos veces, entonces crea los 12 meses nuevos sin solaparse ni dejar huecos.
**DoD:** `test_particiones_de_anio_nuevo.sh` en verde, en rojo sin el cambio, y el esquema aplicado en TEST.
**Estado:** A MEDIAS

### H1.S1 — Corte entre años
**CA:** el de H1. **DoD:** el de H1. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Cada mes empieza donde termina el anterior si ya existe | 36 meses, 0 filas en el desborde | `bash scripts/ci/test_particiones_de_anio_nuevo.sh` → `TODO BIEN` | HECHO — [prueba.txt](evidencia/prueba.txt) |
| H1.S1.M2 | La prueba corre en CI y falla sin el cambio | 12 MAL con el código anterior | el mismo comando sobre el SQL anterior | HECHO — [sin-el-cambio.txt](evidencia/sin-el-cambio.txt) |
| H1.S1.M3 | El esquema se aplica en TEST | contenedor `esquema` termina en 0 | registro del despliegue | A MEDIAS — anda la prueba; en TEST el esquema frenó el 2027-01-01 10:58 sin tocar la base; falta instalar este cambio |
