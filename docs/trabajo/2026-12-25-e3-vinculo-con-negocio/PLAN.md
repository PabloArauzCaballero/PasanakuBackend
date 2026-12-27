# Plan — E3 · Saber si alguien es o fue parte de un negocio (condición 188)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (publicidad) · Predecesor: `2026-12-25-e3-reverso-de-compra`
- Resultado observable: núcleo pregunta si una persona es o fue parte de un negocio en los últimos meses, y con eso decide si puede firmar la liberación de un retiro.
- Kill-test: sacar a una persona del negocio y preguntar por ella: si la respuesta es «no vinculada», no está hecho.

## Alcance
- IN: la fecha de la baja en `representante_socio_comercial`; la consulta interna para núcleo; contrato 4.2.0.
- OUT: la firma y su rechazo (E1); cruzar beneficiarios finales por documento. No es para TEST: es condición de PRODUCCIÓN.
- Ambigüedades registradas: ¿la condición alcanza a beneficiarios finales y a representantes legales anteriores? Supuesto: no todavía; se declara el límite. Confirmar con: E1 y la orquestadora.

## H1 — Núcleo sabe quién no puede firmar
**CA:** Dada una persona que es parte de un negocio o dejó de serlo hace menos de 12 meses, cuando núcleo pregunta, entonces la respuesta es «vinculada»; ante una duda, también. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H1.S1 — Dato y consulta
**CA:** ver H1. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La baja guarda su fecha | revocar la escribe una vez; repetir no la cambia; reactivar no la borra | `:servicios:publicidad:integrationTest --tests '*CU145Vinculo*'` → verde | HECHO |
| H1.S1.M2 | La consulta responde bien en los bordes | activo, sin rol, representante legal, 11 meses y sin fecha → sí; 12 meses justos, ajeno → no; negocio inexistente → 404 | mismo comando → verde | HECHO |
| H1.S1.M3 | Solo núcleo puede preguntar | persona y otro servicio 403, sin token 401, `meses` fuera de 1 a 60 da 400 | `webTest --tests '*VinculoConElNegocio*'` → verde | HECHO |
| H1.S1.M4 | El esquema se aplica sobre dev sin deriva | aplicar dos veces, salida 0 | `deriva.sh origin/dev` → «SIN DERIVA» | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Bajas anteriores sin fecha | esa persona no puede firmar por ese negocio | a propósito: ante la duda, no firma |
