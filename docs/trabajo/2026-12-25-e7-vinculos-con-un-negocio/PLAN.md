# Plan — Quién es o fue parte de un negocio, con una sola pregunta (condición 190)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: [alta de proveedores](../2026-12-25-e7-kyp-proveedores/PLAN.md)
- Resultado observable: quien firma o decide un retiro, un reverso o un bloqueo de un negocio es ajeno a ese negocio, aunque su vínculo sea ya pasado o figure solo por su documento.
- Kill-test: una persona que fue dueña declarada y ya no figura firma un retiro de ese negocio.

## Hechos
- E3 publica `consultarVinculoConElNegocio` (`GET /socios/interno/{socioId}/vinculos/{usuarioId}?meses=12`) y contesta solo `{"vinculado": sí/no}`. La
  usan E1 (188) y E5 (128). Cubre a quien tiene o tuvo acceso al portal.
- `publicidad` conserva a los dueños ya reemplazados (`beneficiario_final_socio.sustituido_en`), con su documento.
- Del representante legal guarda el actual y los que pasaron por un control en listas (`cribado_de_socio.representante_id`). **Uno reemplazado antes de su
  primer control no queda registrado.**
- `PartesDelNegocio` (R-PUB-35) ya compara a quien decide con todos los dueños, también los reemplazados, pero por nombre: abre un caso que resuelve otra persona.
- El documento de una persona vive en `kyc`, cifrado y con una huella (`documento_identidad.hash_numero`). `publicidad` no lo tiene ni lo va a tener.

## Diseño
1. **Una sola operación.** Los consumidores siguen llamando a `consultarVinculoConElNegocio` y no cambian nada. Por dentro suma: lo de E3; lo que ya sabe
   `PartesDelNegocio`; y la comparación por documento.
2. **La comparación la hace `kyc`, que es el dueño del documento.** Operación interna nueva, `compararDocumento`: `POST /usuarios/{usuarioId}/documento/comparacion`, solo
   para el servicio de `publicidad`. Recibe en el cuerpo los documentos declarados de ese negocio (20 como máximo por pedido) y contesta `COINCIDE`, `NO_COINCIDE` o `SIN_DOCUMENTO`. No dice cuál.
   Normaliza de los dos lados con una sola función: mayúsculas, sin espacios, puntos ni guiones, y el complemento separado del número. `kyc` calcula la huella con su
   clave, así que `publicidad` no recibe ni la huella ni el documento.
3. **Los documentos declarados viajan en el cuerpo**, nunca en la URL ni en un registro (regla 90.2). Ya son de `publicidad`; `kyc` no los guarda.
4. **Representantes reemplazados:** cada cambio de representante deja una fila nueva que no se borra. Al desplegar se cargan los que se conocen; los anteriores que nunca se
   controlaron no se pueden recuperar y se declara.
5. **Qué contesta:** `COINCIDE` → vinculado. `NO_COINCIDE` → no por esta vía. `SIN_DOCUMENTO` → decide el nombre, como hoy: igual sin resolver es vinculado; parecido
   abre un caso. `kyc` o `identidad` sin respuesta → 503 y no se firma.
6. **Rastro:** cada consulta deja quién preguntó, por quién, por qué negocio y el resultado. Sin nombres ni documentos.

## Alcance
- IN: la comparación en `kyc`, la suma dentro de la operación de E3, el registro de representantes reemplazados, el rastro y sus pruebas.
- OUT: `nucleo-financiero` (E1, E5); la pantalla de casos, que ya existe.

## Preguntas para R4
| Pregunta | Supuesto | Confirma |
|---|---|---|
| ¿`meses=12` vale también para dueños y representantes? | No: un dueño reemplazado cuenta siempre, como hoy en R-PUB-35 | Cumplimiento |
| ¿Un operador sin documento cargado puede firmar? | Sí, si el nombre no se parece; queda en el rastro que faltó el documento | Cumplimiento |
| ¿Extranjeros y pasaportes? | Se compara el número normalizado, sin mirar tipo ni país: puede dar un falso «vinculado», nunca lo contrario | R4 |

## H1 — Una sola respuesta sobre los vínculos con un negocio
**CA:** Dado un negocio con dueños o representantes ya reemplazados, cuando uno de ellos quiere firmar, entonces la respuesta es «vinculado» y no se firma. **DoD:** suites, recorrido real y revisión de R4. **Estado:** TODO

### H1.S1 — La comparación y su registro
**CA:** la coincidencia por documento se resuelve sin que ningún documento salga de su dueño. **DoD:** suites de `kyc` y `publicidad`, testBarrido. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `kyc` compara el documento de una persona contra una lista | Coincide con otro formato; no dice cuál; otro servicio 403 | `:servicios:kyc:check` e `integrationTest` | TODO |
| H1.S1.M2 | Cada representante legal reemplazado queda registrado y no se borra | El reemplazado antes del primer control figura | `:servicios:publicidad:integrationTest` | TODO |
| H1.S1.M3 | La operación de E3 suma dueños y representantes, por documento y por nombre | Dueño reemplazado → vinculado; `kyc` caído → 503 | `:servicios:publicidad:integrationTest` | TODO |
| H1.S1.M4 | Rastro de cada consulta, sin nombres ni documentos | Una fila por consulta | `:servicios:publicidad:integrationTest` | TODO |
| H1.S1.M5 | Con servicios reales: quien fue dueño no firma un retiro | 403 en núcleo | recorrido sobre la unión con E1 y E3 | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La operación de E3 todavía no está subida | No hay dónde sumar | Se empieza por M1 y M2, que no dependen de ella |
| Un documento declarado con un error de tipeo no coincide | Pasa por la comparación de nombre | El nombre sigue abriendo un caso |
