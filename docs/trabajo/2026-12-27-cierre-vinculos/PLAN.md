# Plan — Cierre de vínculos con un negocio, proveedores y cribado

- Fecha: 2026-12-27 · Repo: PasanakuBackend · Base: `dev` `01862b914`, unida a `claude/f1-cierre-erp-20261227` y a la quinta tanda · Predecesor: [vínculos con un negocio](../2026-12-25-e7-vinculos-con-un-negocio/PLAN.md)
- Resultado observable: quien es o fue dueño o representante de un negocio figura como vinculado cuando se pregunta si puede firmar su retiro.
- Kill-test: un dueño ya reemplazado, con su documento escrito de otra forma, recibe `vinculado: false`.

## Alcance
- IN: `2026-12-25-e7-vinculos-con-un-negocio` H1.S1.M1 a M8; `2026-12-25-e7-kyp-proveedores` H5.S8.M13 y M14; `2026-12-25-e18-cribado-personas` H3.S2.M15.
- OUT: el ERP, que lo hace otra sesión; unir las ramas enteras de alta de proveedores y de cribado.

## Hechos
- Las ramas `e7-kyp-proveedores` (68 commits) y `e18-cribado-personas` (42) no están en `dev`. En `dev` no existen el freno de un negocio, el cribado de personas ni el
  caso de «posible vínculo».
- De esas ramas se copian, sin cambios de forma, solo las piezas que hacen falta: `DocumentoNormalizado`, `HuellasDeDocumento`, las tres huellas de
  `documento_identidad`, `NombreDePersona` y `representante_legal_anterior`. Copiadas igual, la unión posterior no las contradice.
- Quien llama a `consultarVinculoConElNegocio` es `nucleo-financiero`, que llegó con la quinta tanda.
- La rama de proveedores no se fusiona entera: su `PARTICION.md` la divide en siete entregas, cada una con su revisión. M13 y M14 dependen de la 4, la 5 y la 6.

## H1 — La respuesta sobre los vínculos cubre dueños y representantes
**CA:** dado un negocio con dueños o representantes reemplazados, cuando uno quiere firmar, entonces la respuesta es «vinculado». **DoD:** pruebas de `kyc`, `identidad` y `publicidad` en verde. **Estado:** A MEDIAS: 8 de 9

### H1.S1 — Comparación, registro y rastro
**CA:** ningún documento sale de su dueño. **DoD:** `integrationTest` y `webTest` de los tres servicios. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Huellas del documento al cargarlo (de E18) | Quedan las tres o ninguna; nunca el número | `:servicios:kyc:integrationTest --tests '*CompararDocumento*'` | HECHO |
| H1.S1.M2 | `kyc` compara el documento de una persona contra una lista (vínculos M1) | Tres escrituras del mismo número coinciden; sin huella → `SIN_COMPARAR`; otro servicio 403 | el mismo y `webTest` | HECHO |
| H1.S1.M3 | Representante reemplazado registrado (de E7) | Una fila por reemplazo; no se borra | `:servicios:publicidad:integrationTest --tests '*Vinculo*'` | HECHO |
| H1.S1.M4 | La operación suma dueños y representantes (vínculos M3) | Dueño reemplazado → vinculado; dígito cambiado y mismo nombre → vinculado; más de 20; `kyc` lento → 503 a tiempo | el mismo | HECHO |
| H1.S1.M5 | Rastro de cada consulta (vínculos M4) | Una fila por consulta, sin nombres ni documentos | el mismo | HECHO |

### H1.S2 — Lo que lee una persona
**CA:** Cumplimiento sabe qué efecto tiene una designación y cuántas personas alcanza la regla. **DoD:** documento y consulta corrida. **Estado:** A MEDIAS: 3 de 4

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Cuántas personas que firman necesitan documento o declaración (vínculos M7) | Un número por cargo, sin nombres | la consulta corre sobre el esquema con datos sintéticos | HECHO |
| H1.S2.M2 | El procedimiento dice el efecto permanente de una designación (vínculos M8) | Figura en `docs/operacion/` | `grep` | HECHO |
| H1.S2.M3 | Declaración de no tener relación con un negocio (vínculos M6) | Vence al año y al cambiar los representantes | pruebas y capturas | BLOQUEADO (DECISION_REQUIRED): la confirma Cumplimiento |
| H1.S2.M4 | Con servicios reales, quien fue dueño no firma un retiro (vínculos M5) | 422 AP-CU11-24 en núcleo, que es lo que fija su contrato | `recorrido/quien_fue_parte_no_firma.py` | HECHO |

## H2 — Lo que depende del freno y del cribado
**CA:** Cumplimiento ve y resuelve lo que quedó cruzado. **DoD:** pruebas de cada pieza. **Estado:** BLOQUEADO

### H2.S1 — Piezas sobre el freno
**CA:** cada una sobre el código al que se agrega. **DoD:** pruebas. **Estado:** BLOQUEADO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Retiros que salieron después de confirmar (proveedores M13) | Figura con su hora; sin ninguno, lo dice | specs y capturas | BLOQUEADO: falta la entrega 6 de la partición de proveedores (F1 y R4) |
| H2.S1.M2 | Liberar una sola devolución (proveedores M14) | Sale esa y el negocio sigue frenado | pruebas de cumplimiento | BLOQUEADO (DECISION_REQUIRED): la confirma Cumplimiento; falta además la rama de proveedores |
| H2.S1.M3 | Causa común de punta a punta (cribado M15) | Las tres causas no se distinguen | prueba sobre las tres | BLOQUEADO: faltan la partición de proveedores y la rama de cribado (F1 y R4) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Los documentos de antes no tienen huella | No se comparan por número | Se dice `SIN_COMPARAR` y se sigue por el nombre |
| Un falso «vinculado» por cédula repetida | Esa persona no firma ese negocio | Firma otra; el caso para resolverlo llega con la rama de proveedores |
