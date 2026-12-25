# Plan — Una persona puede abrir su segundo factor con el rol real de la base

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`servicios/identidad`) · Predecesor: `2026-12-25-e1-dinero-servidor`
- Rama: `claude/e1-dinero-servidor-20261225-h4`, desde `dev`
- Resultado observable: con `svc_identidad`, una persona abre y verifica su segundo factor, y la espera después de reinscribirlo se le aplica.
- Kill-test: con `SET ROLE svc_identidad`, `CU04StepUp.abrir("RETIRO", <participante>)` falla con «violates row-level security policy».

## Hechos
| # | Hecho | Dónde |
|---|---|---|
| D1 | La política de fila de `desafio_step_up` solo admite al sistema o a un rol privilegiado; `CU04StepUp` la lee y la escribe con el rol de la sesión | `sql/40_reglas/restricciones.sql` (`fn_seg_aplicar_rls`), `CU04StepUp.abrir` y `verificar` |
| D2 | `solicitud_recuperacion_acceso` tiene la misma política: a una persona le devuelve cero filas y la espera (AP-CU04-11) no se aplica | `AccesoRepositorio.factorReinscritoDesde` |
| D3 | El patrón de la casa para esto es `Datos.comoSistema` solo lo que dura la sentencia | `CodigosDeDesafioEnBase` |

## Alcance
- IN: `CU04StepUp.java` y pruebas de identidad. OUT: políticas de fila, contrato, textos de correo, propósitos nuevos (van en otro PR).
- Ambigüedades: ninguna. La espera ya estaba decidida (ADR-038 §5); acá empieza a cumplirse.

## H1 — Segundo factor con el rol real
**CA:** Dada una persona con su factor activo, cuando abre y verifica un desafío con `svc_identidad`, entonces obtiene una evidencia que sirve una vez; y nadie más puede usar su desafío.
**DoD:** pruebas con `svc_identidad` en verde y regresión de identidad. **Estado:** HECHO

### H1.S1 — Corrección y pruebas
**CA:** la persona sale siempre de la sesión. **DoD:** pruebas negativas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Abrir y verificar como sistema solo durante la sentencia | El recorrido entero pasa con `svc_identidad` | `:servicios:identidad:integrationTest --tests '*CU04StepUpDePersonaConRolReal*'` PASS | HECHO (`evidencia/despues.txt`) |
| H1.S1.M2 | La espera tras reinscribir se aplica a la persona | AP-CU04-11 con `svc_identidad` | idem | HECHO (`evidencia/despues.txt`) |
| H1.S1.M3 | Un desafío ajeno no se lee ni se quema; el rol de sistema se suelta aunque falle la sentencia | Pruebas negativas PASS | idem | HECHO (`evidencia/despues.txt`) |
| H1.S1.M4 | Regresión de identidad | 0 fallas | `test`, `webTest`, `testBarrido`, `integrationTest` | HECHO (`evidencia/despues.txt`) |
| H1.S1.M5 | PR a `dev` y aviso a R1 | PR abierto | URL | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Escribir como sistema saltea la política | Alguien podría tocar desafíos ajenos | El repositorio filtra por `usuario_id`, que sale de la sesión; pruebas negativas |
| La espera empieza a aplicarse | Quien reinscribió su factor hace menos de 24 h no puede confirmar | Es lo decidido; el mensaje lo explica |
