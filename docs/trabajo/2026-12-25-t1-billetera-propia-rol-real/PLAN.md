# Plan — La persona opera su propia billetera con el rol real del servicio (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: condición 115 (TEST)
- Resultado observable: una persona emite su extracto y pide el cierre de su billetera, con el servicio desplegado.
- Kill-test: pedir las dos por HTTP con `svc_nucleo_financiero`. Con el código de antes, las dos se niegan.

## Alcance
- IN: `CU15EmitirExtracto.emitir`, `CU16CerrarBilletera.solicitar` y sus pruebas.
- OUT: soltar una retención (`CU13RetenerSaldo.cerrar`), que sale de este plan y va aparte; permisos y políticas de la base; las pruebas viejas que siguen con el dueño; certificado de saldo (sin ruta HTTP).
- Ambigüedades registradas: ninguna de negocio.

## H1 — Las dos operaciones andan, y los frenos del cierre también
**CA:** Dada una persona con su billetera, cuando pide cualquiera de las dos, entonces funciona; cuando hay un bloqueo de
autoridad, saldo retenido o un retiro en curso, entonces el cierre se rechaza; y nadie opera la billetera de otra persona.
**DoD:** integración completa de nucleo-financiero en verde y sabotajes en rojo. **Estado:** HECHO

### H1.S1 — Código y pruebas por HTTP
**CA:** titular primero; consultas y escritura como sistema en la misma transacción. **DoD:** las seis microtareas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir con el rol real | Fallan con el código de dev | pruebas nuevas sobre dev → 8 rojas | HECHO |
| H1.S1.M2 | Cerrar la propia retención | — | Sacada de este plan: la retención la tiene que cerrar quien la puso | DESCARTADO |
| H1.S1.M3 | Pedir el cierre, con sus frenos | Un freno por prueba, con su mensaje | el mismo comando, y dos sabotajes en rojo | HECHO |
| H1.S1.M4 | Emitir el propio extracto | Coincide con el cierre del día | `--tests '*CU15ExtractoConRolReal*'` | HECHO |
| H1.S1.M6 | La persona no suelta ninguna retención | Embargo, antifraude, inversión y las demás siguen retenidas | `--tests '*CU16CierreConRolReal*'` | HECHO |
| H1.S1.M5 | Sin regresiones | Integración y check en verde | `:servicios:nucleo-financiero:integrationTest` y `check` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Al pasar a sistema la política de fila ya no frena a un ajeno | Operar la billetera de otra persona | Titular exigido antes, con prueba negativa |
| E15 trae un extracto nuevo | Conflicto en `CU15EmitirExtracto` | Avisada, con las líneas |
