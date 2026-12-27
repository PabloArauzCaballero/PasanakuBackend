> **AVANCE: 7 / 12 — 58,3 %.**

# Reporte — Cierre de vínculos con un negocio, proveedores y cribado

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-vinculos-20261227`, sobre `dev` `01862b914`
- De las 11 tareas asignadas quedaron **6 hechas y 5 bloqueadas**. El plan suma una de apoyo: guardar las huellas del documento.
- Peldaño: `TESTED`. Cada servicio se probó contra su base real; entre servicios, contra el pacto. Falta el recorrido con los servicios reales.
- Lo revisa otra persona.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Al cargar un documento quedan sus huellas con clave, nunca el número (de la rama de cribado) | `:servicios:kyc:integrationTest` | PASS |
| H1.S1.M2 · vínculos M1 | `kyc` dice si un documento declarado es de una persona, sin decir cuál; reconoce el mismo número con otra escritura | `:servicios:kyc:integrationTest`, `webTest` | PASS |
| H1.S1.M3 · vínculos M2 | Cada representante legal reemplazado deja una fila que no se edita ni se borra | `:servicios:publicidad:integrationTest` | PASS |
| H1.S1.M4 · vínculos M3 | Haber sido dueño o representante cuenta siempre, por documento o por nombre; más de 20 dueños se comparan todos; si `kyc` no contesta, 503 antes de los 2 segundos | el mismo y `contractTest` | PASS |
| H1.S1.M5 · vínculos M4 | Cada respuesta deja una fila de rastro, sin nombres ni documentos | los mismos | PASS |
| H1.S2.M1 · vínculos M7 | Consulta de cuántas personas que firman tienen documento comparable, y si a algún negocio no le queda quien firme | [consulta-m7.txt](evidencia/consulta-m7.txt) | PASS, con datos sintéticos |
| H1.S2.M2 · vínculos M8 | El procedimiento avisa que una designación equivocada es para siempre | [procedimiento](../../operacion/designar-representantes-y-duenos.md) | escrito |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M4 · vínculos M5, recorrido real con núcleo | BLOQUEADO | Unir la quinta tanda, que trae a núcleo preguntando por el vínculo (F1). Esta rama se une a ella sin conflictos |
| H1.S2.M3 · vínculos M6, declaración de no tener relación | BLOQUEADO | **Cumplimiento** confirma la regla y el texto que se firma |
| H2.S1.M1 · proveedores M13, retiros que salieron después de confirmar | BLOQUEADO | Unir `claude/e7-kyp-proveedores-20261225` (F1): el freno de un negocio no existe en `dev` |
| H2.S1.M2 · proveedores M14, liberar una sola devolución | BLOQUEADO | **Cumplimiento** confirma la regla; además, la misma rama |
| H2.S1.M3 · cribado M15, causa común de punta a punta | BLOQUEADO | Unir esa rama y `claude/e18-cribado-personas-20261225` (F1) |

## Despliegue, en este orden
1. **Variable `DOCUMENTO_HUELLA_CLAVE`**, de 32 caracteres o más y la misma en `identidad` y `kyc`. Se pone antes que nada: los documentos cargados mientras falte
   quedan sin huella. Sin ella, `kyc` contesta 503 y nadie puede firmar por un negocio con dueños declarados.
2. **Base:** `sql/aplicar.sql`. Suma la tabla `publicidad.representante_legal_anterior` con su disparador y tres columnas opcionales en
   `kyc.documento_identidad`. No borra ni cambia nada.
3. **`kyc`** (contrato 2.1.0) y después **`identidad`**.
4. **`publicidad`** (contrato 5.7.0). Lee `URL_KYC`, que el compose ya trae.

Volver atrás: los tres servicios a la versión anterior; lo agregado en la base puede quedar.

## Evidencia
- Pruebas: [pruebas.txt](evidencia/pruebas.txt) · Esquema aplicado dos veces y sus controles: [esquema.txt](evidencia/esquema.txt)
- Artifact de capturas: ninguno: sin cambio visual.

## Seguridad y datos personales
| Amenaza | Control | Prueba |
|---|---|---|
| Otro servicio o una persona usa `kyc` para averiguar documentos | Solo `SERVICIO_PUBLICIDAD`; no dice cuál coincidió | `ComparacionDeDocumentoPactoWebTest`: 403, 401 y 400 |
| Un documento queda en un registro o en un mensaje | Va en el cuerpo; no se guarda ni se repite en un error | la misma y `CompararDocumentoRepositorioTest` |
| No poder comparar se toma por un «no» | 503, o se sigue por el nombre | `CU145DuenosDeclaradosTest`, `DocumentosEnKycPorHttpContratoTest` |

Riesgo residual: un documento cargado antes de esta versión no tiene huella; a esa persona se la compara por el nombre hasta que lo vuelva a cargar.

## No cubierto
- Los servicios reales hablando entre sí: `publicidad` se probó contra un doble de `kyc` que responde el pacto, en sus tres niveles, y `kyc` contra el mismo pacto.
- La consulta de quiénes firman no se corrió con datos reales. La corre quien administra la base.
- Los representantes reemplazados antes de esta versión no se pueden recuperar.

## Desvíos del plan
- La ruta es `POST /kyc/documentos/comparacion`, con la persona en el cuerpo, como las otras internas de `kyc`.
- `CU145VinculoConElNegocioTest` esperaba que un representante dejara de contar a los 12 meses. Ahora espera que cuente siempre: es lo que decide la condición 190, y
  es más estricto.
- `CU175VinculosEnOrdenTest` falló una vez en dos corridas completas, sin relación con este cambio: el trabajo que difunde los miembros, vivo en la misma JVM desde una
  prueba de arranque, tomaba los mismos vínculos. Se corrigió su preparación, sin tocar lo que comprueba.
- No se regeneraron las notas de `docs/Modelos`: `dev` las tiene atrasadas y salían unas 200 ajenas. Solo se actualizaron las cifras que citan los planes.

## Riesgos residuales y deuda
- Unir después las ramas de proveedores y de cribado da conflictos, que ya tenían en parte con `dev`. Las piezas copiadas son iguales; en `R-PUB-35` gana el texto de la
  rama de proveedores.
- Un falso «vinculado» se resuelve por ahora firmando otra persona. El caso para aclararlo llega con la rama de proveedores.

## Decisiones y ambigüedades
| Decisión | Quién la confirma |
|---|---|
| Haber sido dueño o representante cuenta siempre, sin plazo | Cumplimiento |
| Cuentan también los documentos rechazados o anteriores | Cumplimiento |
| Firman quienes tienen permiso de retiros, reversos o bloqueos de autoridad (la lista de la consulta) | Cumplimiento |
