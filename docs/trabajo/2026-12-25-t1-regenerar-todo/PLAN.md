# Plan — Un solo comando para regenerar todo lo generado (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: rojos de #1006, #995 y #1029 por generados viejos
- Resultado observable: quien va a subir corre un comando y sabe qué archivo generado estaba viejo.
- Kill-test: cambiar un OpenAPI y correrlo. Si no nombra el cliente Dart, no sirve.

## Alcance
- IN: `scripts/regenerar.sh` y `scripts/antes_de_subir.sh`. OUT: los generadores y los pasos de CI.
- Ambigüedades registradas: ninguna de negocio.

## H1 — Regenerar y decir qué cambió
**CA:** Dado un generado viejo, cuando se corre el comando, entonces lo regenera, lo nombra y sale con 1.
**DoD:** corrida limpia y corrida con un OpenAPI cambiado. **Estado:** HECHO

### H1.S1 — El comando
**CA:** usa los mismos generadores que CI compara. **DoD:** las dos corridas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Todo al día | No nombra nada y sale 0 | `bash scripts/regenerar.sh` sobre dev → 0 | HECHO |
| H1.S1.M2 | Un OpenAPI cambiado | Nombra Postman, catálogos y cliente Dart, y sale 1 | lo mismo con `tarifas.yaml` cambiado → 1 | HECHO |
| H1.S1.M3 | Un solo comando antes de subir: generados, formato y reglas sobre todo el código | Cada falla sale en una línea con su arreglo | `bash scripts/antes_de_subir.sh` limpio → 0; con tres roturas → 1 y las nombra | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un generador nuevo en CI que no se sume acá | Vuelve el rojo | Queda escrito en el encabezado que copia los de CI |
