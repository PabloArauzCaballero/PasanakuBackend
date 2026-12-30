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
**CA:** dado un negocio con dueños o representantes reemplazados, cuando uno quiere firmar, entonces la respuesta es «vinculado». **DoD:** pruebas de `kyc`, `identidad` y `publicidad` en verde. **Estado:** HECHO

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
**CA:** Cumplimiento sabe qué efecto tiene una designación y cuántas personas alcanza la regla. **DoD:** documento y consulta corrida. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Cuántas personas que firman necesitan documento o declaración (vínculos M7) | Un número por cargo, sin nombres | la consulta corre sobre el esquema con datos sintéticos | HECHO |
| H1.S2.M2 | El procedimiento dice el efecto permanente de una designación (vínculos M8) | Figura en `docs/operacion/` | `grep` | HECHO |
| H1.S2.M3 | Declaración de no tener relación con un negocio (vínculos M6) | Vence al año y al cambiar los representantes | pruebas y capturas | HECHO · 2026-12-30: `CU145DeclaracionSinVinculoTest`, specs y capturas; `socios/aplicacion/DeclararSinVinculo.java`; apagada con `SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA`, provisoria hasta Cumplimiento (`evidencia/cierre-2026-12-30.txt`) |
| H1.S2.M4 | Con servicios reales, quien fue dueño no firma un retiro (vínculos M5) | 422 AP-CU11-24 en núcleo, que es lo que fija su contrato | `recorrido/quien_fue_parte_no_firma.py` | HECHO |

## H2 — Lo que depende del freno y del cribado
**CA:** Cumplimiento ve y resuelve lo que quedó cruzado. **DoD:** pruebas de cada pieza. **Estado:** A MEDIAS: falta M3

### H2.S1 — Piezas sobre el freno
**CA:** cada una sobre el código al que se agrega. **DoD:** pruebas. **Estado:** A MEDIAS: falta M3

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Retiros que salieron después de confirmar (proveedores M13) | Figura con su hora; sin ninguno, lo dice | specs y capturas | HECHO · 2026-12-30: ya estaba en `dev` (`cumplimiento/coincidencias/retiros-tras-confirmar.ts`): `CU149RetirosEnviadosTest` y su spec en verde (`evidencia/cierre-2026-12-30.txt`) |
| H2.S1.M2 | Liberar una sola devolución (proveedores M14) | Sale esa y el negocio sigue frenado | pruebas de cumplimiento | HECHO · 2026-12-30: `CU14PermisoDeDevolucionTest` 5/5 y recorrido real; `aplicacion/LiberarDevolucion.java`; apagado con `SOCIOS_DEVOLUCION_UNICA_HABILITADA`, provisorio hasta Cumplimiento (`evidencia/cierre-2026-12-30.txt`) |
| H2.S1.M3 | Causa común de punta a punta (cribado M15) | Las tres causas no se distinguen | prueba sobre las tres | A MEDIAS · 2026-12-30: anda la causa común de CU-134 y del cribado (`CuentasRestringidasRepositorioTest`, `SalidasPorOrigenRepositorioTest`); falta la condición 107 (diligencia vencida), que `identidad` todavía no emite |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Los documentos de antes no tienen huella | No se comparan por número | Se dice `SIN_COMPARAR` y se sigue por el nombre |
| Un falso «vinculado» por cédula repetida | Esa persona no firma ese negocio | Firma otra; el caso para resolverlo llega con la rama de proveedores |
