> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Una persona puede abrir su segundo factor con el rol real de la base

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h4`, desde `dev`
- Peldaño de evidencia: `REGRESSION_VERIFIED` en `identidad`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Con `svc_identidad`, una persona abre y verifica su segundo factor y recibe su evidencia, que sirve una vez | `:servicios:identidad:integrationTest --tests '*CU04StepUpDePersonaConRolReal*'` | PASS (`evidencia/despues.txt`) |
| H1.S1.M2 | La espera después de reinscribir el factor se le aplica a la persona | idem | PASS |
| H1.S1.M3 | Un desafío ajeno no se usa ni se quema, y el rol de sistema se suelta aunque falle la sentencia | idem | PASS |
| H1.S1.M4 | Regresión de `identidad` | `check webTest integrationTest jacocoTestCoverageVerification` | PASS (`evidencia/despues.txt`) |
| H1.S1.M5 | PR abierto y avisado a R1 | — | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Qué pasaba
- **P0.** La política de fila de `desafio_step_up` solo admite al sistema o a un operador, y `CU04StepUp` usaba el rol de la persona. Con `svc_identidad` la base rechazaba la fila: nadie podía confirmar un retiro ni un cambio de cuenta (`evidencia/rls-step-up-antes.txt`). Está así desde el 2026-12-10.
- **P1.** La espera después de reinscribir el factor (ADR-038 §5) no se aplicaba nunca: la consulta le devolvía cero filas a la persona.
- Las pruebas no lo veían porque corrían como dueño de la base o como operador.

## Qué ve ahora la persona
Si reinscribió su factor hace menos de 24 horas y quiere confirmar un retiro o un cambio de cuenta, recibe AP-CU04-11: «Tu factor se acaba de reinscribir. Esta accion se habilita pasado el plazo de seguridad.» El texto y el plazo ya existían. El mensaje no dice a qué hora se habilita: queda anotado.

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Actuar a nombre de otra persona | El `usuario_id` sale siempre de `ctx`, que arma el token; ningún parámetro de `abrir` ni de `verificar` lo recibe | `recorridoEntero` comprueba la dueña de la fila y el `sub` de la evidencia |
| Usar o quemar un desafío ajeno | El `UPDATE` exige `usuario_id` igual al de la sesión | `desafioAjeno` |
| Que se abra la política de fila | No se tocó ninguna: con su rol, la persona no lee ni escribe desafíos | `laPoliticaNoCambio` |
| Que el rol de sistema quede puesto | `Datos.comoSistema` lo devuelve al terminar, también si falla | `elRolSeSuelta`: éxito, excepción en Java y sentencia que falla |
| Reusar una evidencia | El `jti` se consume una vez | `recorridoEntero`, con el rol `svc_nucleo_financiero` |

Riesgo residual: quien edite `CU04StepUp` tiene que seguir tomando la persona de la sesión. La política ya no lo cubre en esas dos sentencias, como en los códigos del segundo factor.

## No cubierto
- `identidad` y `nucleo-financiero` corriendo juntos: el consumo se probó con una copia de su sentencia, sobre la misma base y con su rol.
- El factor real (TOTP o correo): es un doble que acepta un código fijo.
- El servidor de TEST: no se tocó.

## Desvíos del plan
Siete pruebas unitarias simulaban la base con un valor nulo y dejaban de correr. Ahora comparten `ContextoSinBase`; sus aserciones no cambiaron.

## Riesgos residuales
Puede haber otros casos iguales en `identidad`: una tabla que la persona no puede leer y un código que toma el vacío como «no hay». Lo está revisando T1.

## Decisiones y ambigüedades
¿El mensaje de AP-CU04-11 debería decir desde cuándo se habilita? A confirmar con el usuario.
