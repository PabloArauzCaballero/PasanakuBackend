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
2. **La comparación la hace `kyc`, con lo que ya escribió E18** (`claude/e18-cribado-personas-20261225`): `DocumentoNormalizado`, sus huellas calculadas en el alta y
   su comparación, que distingue `IGUAL`, `MISMO_NUMERO`, `DISTINTO` y «sin comparar». Misma normalización y misma huella: ni otra clave ni otra columna.
   - Operación interna `compararDocumento`: `POST /usuarios/{usuarioId}/documento/comparacion`, solo para el servicio de `publicidad`, sin decir cuál coincidió.
   - `IGUAL` y `MISMO_NUMERO` son un posible vínculo. «Sin comparar» **nunca** es «no vinculado»: sigue por el nombre.
   - Se compara con **todos** los documentos de la persona: también los vencidos, rechazados y anteriores. Sin mirar tipo ni país.
3. **Los documentos declarados viajan en el cuerpo**, nunca en la URL, un registro ni el mensaje de un error de validación. `kyc` no los guarda. De a 20 por pedido;
   si hay más, varios pedidos. Si uno falla, 503: la lista no se recorta.
4. **El nombre se compara siempre que el documento no coincida**, igual que hoy: igual sin resolver es vinculado; parecido abre un caso. Un documento con un
   dígito cambiado y el mismo nombre no firma.
5. **Representantes reemplazados:** cada cambio deja una fila que no se borra, escrita por la base. Los reemplazados antes de este cambio y antes de su primer control
   no se pueden recuperar.
6. **Un falso «vinculado» tiene salida:** la cédula se repite entre departamentos. La coincidencia por documento abre también un caso, que resuelve otra persona.
7. **Tiempo:** `nucleo-financiero` espera 2 s. Los plazos de `kyc` e `identidad`, sumados, tienen que entrar; sin respuesta, 503 y no se firma.
8. **Rastro** en `publicidad` y en `kyc`: quién preguntó, por quién, por qué negocio y el resultado. Sin nombres ni documentos.

## Alcance
- IN: la comparación en `kyc`, la suma dentro de la operación de E3, el registro de representantes reemplazados, el rastro y sus pruebas.
- Desvío: la ruta quedó `POST /kyc/documentos/comparacion`, con la persona en el cuerpo, como las otras internas de `kyc`.
- OUT: `nucleo-financiero` (E1, E5); la pantalla de casos, que ya existe.

## Decisiones
| Pregunta | Respuesta | Quién |
|---|---|---|
| ¿`meses=12` vale para dueños y representantes? | No: cuentan siempre. Los 12 meses quedan solo para el acceso al portal | R4 de acuerdo; confirma Cumplimiento |
| ¿Extranjeros y pasaportes? | Se compara el número sin mirar tipo ni país; un falso «vinculado» se resuelve con un caso | R4 |
| ¿Quien no tiene documento cargado puede firmar? | Solo con una declaración firmada y fechada de no tener relación con ese negocio. Queda en la bitácora y vence al año o al cambiar los representantes. Sin documento ni declaración no firma, y la pantalla dice cómo completarla | **Provisorio**, orquestadora; confirma Cumplimiento |
| ¿Los documentos rechazados cuentan? | Sí para esta regla. La consulta de E18 los deja afuera y no se cambia, porque el control de personas depende de ella: acá va una propia | R4 lo pide; E18 avisó |

## H1 — Una sola respuesta sobre los vínculos con un negocio
**CA:** Dado un negocio con dueños o representantes ya reemplazados, cuando uno de ellos quiere firmar, entonces la respuesta es «vinculado» y no se firma. **DoD:** suites, recorrido real y revisión de R4. **Estado:** A MEDIAS: falta la revisión de R4 que pide su DoD

### H1.S1 — La comparación y su registro
**CA:** la coincidencia por documento se resuelve sin que ningún documento salga de su dueño. **DoD:** suites de `kyc` y `publicidad`, testBarrido. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `kyc` compara el documento de una persona contra una lista, sobre lo de E18 | «1234567-1a», «1.234.567» y «1234567-1A»; fila sin comparar → no es «no vinculado»; otro servicio 403 | `CompararDocumentoRepositorioTest`, `ComparacionDeDocumentoPactoWebTest` | HECHO |
| H1.S1.M2 | Cada representante legal reemplazado queda registrado y no se borra | El reemplazado antes del primer control figura | `CU145DuenosDeclaradosTest` | HECHO |
| H1.S1.M3 | La operación de E3 suma dueños y representantes, por documento y por nombre | Dueño reemplazado → vinculado; un dígito cambiado y mismo nombre → no firma; más de 20 declarados; `kyc` congelado → 503 a tiempo | `CU145DuenosDeclaradosTest`, `DocumentosEnKycPorHttpContratoTest` | HECHO |
| H1.S1.M4 | Rastro de cada consulta, sin nombres ni documentos | Una fila por consulta | `CU145DuenosDeclaradosTest` | HECHO |
| H1.S1.M5 | Con servicios reales: quien fue dueño no firma un retiro | 422 AP-CU11-24 en núcleo, que es lo que fija su contrato (antes decía 403) | `docs/trabajo/2026-12-27-cierre-vinculos/recorrido/quien_fue_parte_no_firma.py`: 20 de 20 | HECHO |
| H1.S1.M6 | Declaración de no tener relación con un negocio, para quien no tiene documento | Vence al año y al cambiar los representantes; sin ella ni documento no firma y la pantalla dice cómo seguir | suites, specs y capturas | HECHO · 2026-12-30: `CU145DeclaracionSinVinculoTest` 4/4, `declaracion-de-sin-relacion.spec.ts`, capturas en 3 anchos y 2 temas; apagada, provisoria hasta Cumplimiento (`../2026-12-27-cierre-vinculos/evidencia/cierre-2026-12-30.txt`) |
| H1.S1.M7 | Cuántas personas que hoy firman necesitan documento o declaración, y si algún negocio se queda sin quien firme | Un número por cargo, sin nombres | `docs/operacion/quienes-firman-y-su-documento.sql` | HECHO |
| H1.S1.M8 | El procedimiento de Cumplimiento dice que una designación equivocada deja a esa persona afuera de ese negocio para siempre | Figura en el procedimiento | `docs/operacion/designar-representantes-y-duenos.md` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La rama de E18 todavía no está unida | M1 no puede empezar | Coordinar con E18 y F1 |
| La operación de E3 todavía no está subida | No hay dónde sumar | Se empieza por M1 y M2, que no dependen de ella |
| Un documento declarado con un error de tipeo no coincide | Pasa por la comparación de nombre | El nombre sigue abriendo un caso |
