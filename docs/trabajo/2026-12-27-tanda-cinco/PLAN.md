# Plan — Quinta tanda hacia dev

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-27-tanda-cuatro`
- Resultado observable: `dev` tiene, en una sola unión, todo lo pendiente que está terminado y no contradice una decisión.
- Kill-test: buscar en la rama el código propio de cada PR de la lista; si falta y el reporte no dice por qué, no está hecho.

## Alcance
- IN: #1118, #1125, #1181, #1185, #1172, #1119 (solo su aviso), #1110, #1100, #985; las ramas `claude/f1-cierre-*` con SHA aprobado.
- OUT: #1139 (espera a Contabilidad); #1060, #1149, #1197; `1e8b4b37d`, `3e5991fe2`, `f4ba6eaa7`, `0c9c8e696`; #1003, #1011, #1020,
  #972 y dependabot; `test` y `main`. No se enciende ningún interruptor: proveedor del banco y pago automático siguen apagados.
- Base: la punta de la cuarta tanda, `af3986e70`.

## H1 — La unión
**CA:** Dada la cuarta tanda, cuando se suma cada pendiente, entonces su código y sus pruebas están y lo de la cuarta sigue igual.
**DoD:** pruebas de los módulos tocados, `verificar_*.py` y CI completa en verde. **Estado:** A MEDIAS

### H1.S1 — Sumar de a uno
**CA:** cada pendiente está adentro, o afuera con su motivo. **DoD:** los comandos de abajo. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Clasificar los PR abiertos | Cada PR hacia `dev` tiene destino | tabla en `REPORTE.md` | HECHO |
| H1.S1.M2 | #1118, #1125 y #1181, por su unión `ae358b3fe` | Adentro, con sus 4 rojos corregidos | `:servicios:nucleo-financiero` completo → verde | A MEDIAS (unido y compila; falta terminar la integración entera, que corre en la CI sobre el SHA final) |
| H1.S1.M3 | #1185 | Adentro | el mismo → verde | A MEDIAS (unido y compila; falta terminar la integración entera, que corre en la CI sobre el SHA final) |
| H1.S1.M4 | #1119, solo `9dd5dbf7e` | El aviso apura y no acredita | `*CU10AvisoDeRecarga*` → verde | A MEDIAS (unido y compila; falta terminar la integración entera, que corre en la CI sobre el SHA final) |
| H1.S1.M5 | #1172 | Adentro | `comun-mensajeria`, `*Atrasados*` → verde | A MEDIAS (unido y compila; falta terminar la integración entera, que corre en la CI sobre el SHA final) |
| H1.S1.M6 | #1110 | Adentro | `:servicios:identidad:integrationTest`, `verificar_rol_real.py` → verde | DESCARTADO (la cuarta tanda trae ese trabajo ya terminado; comparado por contenido) |
| H1.S1.M7 | #1100 | Adentro o reemplazado | `probar_reconstruir.sh`, pruebas de archivos → verde | DESCARTADO (la cuarta tanda trae ese trabajo ya terminado; comparado por contenido) |
| H1.S1.M8 | #985 o `cierre-links` | Entra una sola versión | `:servicios:publicidad`, backoffice → verde | DESCARTADO (va en la sexta tanda, con `cierre-links`; lo pidió la coordinadora) |
| H1.S1.M9 | Ramas `f1-cierre-*` | Entran con SHA aprobado | `git merge-base --is-ancestor` → 0 | DESCARTADO (van en la sexta tanda; lo pidió la coordinadora) |
| H1.S1.M10 | Tres menores de la revisión de la cuarta (A1, A2 y A3) | La clave vieja no repite la plata; el diagnóstico ve lo mismo que el trabajo; el procedimiento pide listar repetidos | `*CU24EntregaEnBilletera*`, `*CU24CoberturaEnBilletera*`, `*CU24DiagnosticoDeBilleteras*` → verde | HECHO |
| H1.S1.M11 | Seis arreglos de la primera revisión | Los avisos tienen tope en Kong; los procedimientos dicen qué se duplica, quién aprueba, en qué orden y cómo se vuelve | `test_generar_gateway.py`, Kong 3.9.1 → 413 y 429 | HECHO |
| H1.S1.M12 | Arreglos de la segunda revisión | El freno se mira en cada envío; con los retiros de negocio apagados no se reenvía ninguno; la fixtura no depende del orden | `*CU149NegocioFrenado*`, `*CU149DespachoDeNegocio*`, `*CU11DespachoDeRetiros*` → verde, y rojo sin el arreglo | HECHO |
| H1.S1.M13 | Pantalla para firmar la liberación de retiros | Las dos operaciones de liberar tienen pantalla | `liberar-retiros.spec.ts`, `tareas-por-rol.spec.ts`, E2E visual → verde | HECHO |

### H1.S2 — Comprobar y entregar
**CA:** la unión la revisa otra persona y la CI completa da verde. **DoD:** los comandos de abajo. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Generados y controles | Sin divergencia | `regenerar.sh`, `verificar_*.py` → 0 | HECHO |
| H1.S2.M2 | Pruebas de los módulos tocados | Sin fallas ni salteadas | Gradle y yarn → verde | A MEDIAS (sin rojos conocidos; la suite entera corre en la CI sobre el SHA final) |
| H1.S2.M3 | CI completa | Todos los trabajos en verde | `workflow_dispatch` de `ci.yml` | TODO |
| H1.S2.M4 | PR a `dev` y fusión | Con visto sobre el SHA y CI en verde | REST con `sha` exacto | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La cuarta tanda cambia su punta | Hay que volver a unirla | Unir la punta nueva antes de la CI |
| Las ramas de cierre llegan tarde | La tanda espera | Se corta lo que esté aprobado y el resto va después |
