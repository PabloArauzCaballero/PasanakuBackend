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
- **El número de documento de una persona no se puede recuperar.** `kyc` guarda solo una huella con pimienta (`documento_identidad.hash_numero`), calculada sobre
  el texto tal como se escribió, sin normalizar; `numero_cifrado` es esa misma huella (lo encontró R4). Con lo guardado no se puede «normalizar de los dos lados».

## Diseño (segunda versión, con lo que pidió R4)
1. **Una sola operación.** Los consumidores siguen llamando a `consultarVinculoConElNegocio` y no cambian nada. Por dentro suma: lo de E3; lo que ya sabe
   `PartesDelNegocio`; y la comparación por documento.
2. **La comparación la hace `kyc`.** Operación interna `compararDocumento`: `POST /usuarios/{usuarioId}/documento/comparacion`, solo para el servicio de
   `publicidad`. Contesta `COINCIDE`, `NO_COINCIDE`, `SIN_DOCUMENTO` o `NO_SE_PUDO_COMPARAR`, sin decir cuál. Usa la pimienta que `kyc` ya tiene.
   - **Altas nuevas:** una segunda huella, normalizada (mayúsculas; sin espacios, puntos ni guiones), que se calcula en el alta, el único momento en que se conoce el número.
   - **Filas viejas:** se prueba un conjunto fijo de formas de cada documento declarado: como está, mayúsculas, minúsculas, sin separadores, con y sin complemento.
     Si ninguna coincide, `NO_SE_PUDO_COMPARAR`. **Nunca `NO_COINCIDE`:** pudo escribirse de otra manera.
   - Se compara con **todos** los documentos de la persona: también los vencidos, rechazados y anteriores.
   - Sin mirar tipo ni país. No se usa `documentoParaCotejar`, que descarta letras y no sirve para pasaportes.
3. **Los documentos declarados viajan en el cuerpo**, nunca en la URL, un registro ni el mensaje de un error de validación. `kyc` no los guarda. De a 20 por pedido;
   si hay más, varios pedidos. Si uno falla, 503: la lista no se recorta.
4. **El nombre se compara siempre que el documento no dé `COINCIDE`**, igual que hoy: igual sin resolver es vinculado; parecido abre un caso. Un documento con un
   dígito cambiado y el mismo nombre no firma.
5. **Representantes reemplazados:** cada cambio deja una fila que no se borra, escrita por la base. Los reemplazados antes de este cambio y antes de su primer control
   no se pueden recuperar.
6. **Un falso «vinculado» tiene salida:** la cédula se repite entre departamentos. La coincidencia por documento abre también un caso, que resuelve otra persona.
7. **Tiempo:** `nucleo-financiero` espera 2 s. Los plazos de `kyc` e `identidad`, sumados, tienen que entrar; sin respuesta, 503 y no se firma.
8. **Rastro** en `publicidad` y en `kyc`: quién preguntó, por quién, por qué negocio y el resultado. Sin nombres ni documentos.

## Alcance
- IN: la comparación en `kyc`, la suma dentro de la operación de E3, el registro de representantes reemplazados, el rastro y sus pruebas.
- OUT: `nucleo-financiero` (E1, E5); la pantalla de casos, que ya existe.

## Decisiones
| Pregunta | Respuesta | Quién |
|---|---|---|
| ¿`meses=12` vale para dueños y representantes? | No: cuentan siempre. Los 12 meses quedan solo para el acceso al portal | R4 de acuerdo; confirma Cumplimiento |
| ¿Extranjeros y pasaportes? | Se compara el número sin mirar tipo ni país; un falso «vinculado» se resuelve con un caso | R4 |
| ¿Quien no tiene documento cargado puede firmar? | **Abierta.** Es el caso normal del personal: sin resolverla, la comparación casi no actúa. R4 recomienda exigir documento cargado o una declaración escrita de ser ajeno al negocio | Cumplimiento |

## H1 — Una sola respuesta sobre los vínculos con un negocio
**CA:** Dado un negocio con dueños o representantes ya reemplazados, cuando uno de ellos quiere firmar, entonces la respuesta es «vinculado» y no se firma. **DoD:** suites, recorrido real y revisión de R4. **Estado:** TODO

### H1.S1 — La comparación y su registro
**CA:** la coincidencia por documento se resuelve sin que ningún documento salga de su dueño. **DoD:** suites de `kyc` y `publicidad`, testBarrido. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `kyc` compara el documento de una persona contra una lista, con huella normalizada en las altas nuevas | «1234567-1a», «1.234.567» y «1234567-1A»; fila vieja sin coincidencia → no se pudo comparar; otro servicio 403 | `:servicios:kyc:check`, `:servicios:identidad:check` y sus `integrationTest` | TODO |
| H1.S1.M2 | Cada representante legal reemplazado queda registrado y no se borra | El reemplazado antes del primer control figura | `CU143RepresentanteReemplazadoTest` | HECHO |
| H1.S1.M3 | La operación de E3 suma dueños y representantes, por documento y por nombre | Dueño reemplazado → vinculado; un dígito cambiado y mismo nombre → no firma; más de 20 declarados; `kyc` congelado → 503 a tiempo | `:servicios:publicidad:integrationTest` | TODO |
| H1.S1.M4 | Rastro de cada consulta, sin nombres ni documentos | Una fila por consulta | `:servicios:publicidad:integrationTest` | TODO |
| H1.S1.M5 | Con servicios reales: quien fue dueño no firma un retiro | 403 en núcleo | recorrido sobre la unión con E1 y E3 | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La operación de E3 todavía no está subida | No hay dónde sumar | Se empieza por M1 y M2, que no dependen de ella |
| Un documento declarado con un error de tipeo no coincide | Pasa por la comparación de nombre | El nombre sigue abriendo un caso |
