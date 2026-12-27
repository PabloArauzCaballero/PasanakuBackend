# Plan — La identidad de la persona no puede quedar en la conexión (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ensayo de E10 con PgBouncer
- Resultado observable: un cambio que fije la identidad fuera de la transacción queda en rojo en CI.
- Kill-test: agregar un `set_config` de sesión en un servicio. Si CI sigue en verde, no sirve.

## Alcance
- IN: `scripts/verificar_identidad_local.py` y su paso de CI. OUT: el código de los servicios: hoy no hay ninguno que lo haga.
- Ambigüedades registradas: ninguna de negocio.

## H1 — El control
**CA:** Dado código Java, configuración o SQL, cuando fija la identidad en la sesión, entonces CI falla y dice dónde.
**DoD:** `--self-test` y corrida sobre dev en verde; rojo en un servicio real. **Estado:** HECHO

### H1.S1 — Leer y decidir
**CA:** reconoce lo prohibido aunque esté partido en líneas. **DoD:** `--self-test`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El control con sus casos | Los 26 casos dan lo esperado | `verificar_identidad_local.py --self-test` → 0 | HECHO |
| H1.S1.M2 | El paso 6b6 | Verde sobre dev | `verificar_identidad_local.py` → 0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Una sentencia armada con variables | No se ve | Si `set_config(` queda a la vista con un alcance variable, falla |
