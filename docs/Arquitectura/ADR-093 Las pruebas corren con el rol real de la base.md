---
tags:
  - arquitectura
  - adr
  - pruebas
  - seguridad
titulo: "ADR-093 — Las pruebas de integración corren con el rol real de la base"
estado: propuesta
fecha: 2026-12-25
---

# ADR-093 — Las pruebas de integración corren con el rol real de la base

> El código bajo prueba se conecta con el rol `svc_*` de su servicio. El dueño de la base queda solo para sembrar datos y
> mirar el resultado. Un control de CI lo exige por operación.

## Contexto

Cada servicio corre en producción con su rol `svc_*`, y la base le aplica permisos por tabla y políticas de fila (RLS). Las
pruebas de integración entraban con el usuario del contenedor, que es superusuario y **omite las dos cosas**. Por eso una
operación podía estar en verde y fallar siempre en TEST: el pago por QR (E1) y la compra en el marketplace (E3) son dos
casos, y el relevamiento de este trabajo encontró más.

Hay además fallos que no dan error. Un `UPDATE` que la política no admite cambia cero filas y sigue: al retirarse de un
grupo, la persona quedaba activa y su liquidación se emitía igual.

## Decisión

1. **Dos conexiones, una sola clase.** `ComoElServicio` (en `plataforma/comun-pruebas`) da `conRol("svc_x")` para el código
   bajo prueba y `dueno()` para las fixturas y las verificaciones. El rol viaja en el arranque de la conexión, así que
   ninguna conexión nueva se escapa y un `RESET ROLE` no devuelve al dueño.
2. **La sesión también es la real.** Una operación de una persona se prueba con `PARTICIPANTE`; una del personal o de una
   cuenta de servicio, con `BACKOFFICE` (`ComoElServicio.operador`), que es lo que `identidad` emite; un consumidor o un
   trabajo programado, con `sistema`. Quien organiza un grupo es una persona: entra como `PARTICIPANTE`.
3. **La persona lee lo suyo y el servicio escribe como sistema**, después de validar que el recurso es de ella (criterio ya
   vigente desde F1.L4.M08). Un rechazo de la política no se arregla con permisos amplios, apagando la política ni usando
   el dueño.
4. **Sin `FOR UPDATE` sobre tablas append-only.** PostgreSQL exige el permiso `UPDATE` para bloquear una fila y esas tablas
   no lo dan. Se usa un candado consultivo por agregado (`pg_advisory_xact_lock`), como ya hacía `garantia`.
5. **Control en CI.** `scripts/verificar_rol_real.py` falla si una operación nueva no tiene prueba con su rol real, o si una
   prueba abre su propia conexión. La deuda que ya existía está en `rol-real-tope.json` y solo puede bajar.

## Motivo

Es el cambio más chico que prueba lo mismo que corre desplegado, sin reescribir las suites: los casos existentes pasan a
ejercitar permisos y políticas por el solo hecho de cambiar la conexión.

## Alternativas descartadas

- **Una prueba aparte por operación con `SET LOCAL ROLE`:** es lo que había. Depende de acordarse, y no se acordó nadie en
  las operaciones que fallaban.
- **Roles `svc_*` con contraseña en el contenedor:** igual de fiel, pero cambia el esquema generado (son `NOLOGIN`) para
  algo que resuelve una opción de conexión.
- **Un E2E por operación:** más fiel y mucho más lento; no reemplaza la prueba del caso de uso.

## Consecuencias

- Una prueba que olvida la sesión falla enseguida, en vez de pasar por ser superusuario.
- Las pruebas de restricciones (`rechazaLaBase`) siguen con el dueño: prueban la regla de la tabla, no el permiso.
- El control es estático: dice que la prueba existe y con qué rol corre. Que pase lo dice `integrationTest`.
- No prueba el ingreso a la base (contraseña, PgBouncer) ni los datos reales de TEST.

## Cómo se verifica

`python3 scripts/verificar_rol_real.py --self-test`, `python3 scripts/verificar_rol_real.py` y
`./gradlew integrationTest`.

## Ver también

[[Pruebas]] · [[Seguridad]] · [[Restricciones]] · [[_Arquitectura]]
