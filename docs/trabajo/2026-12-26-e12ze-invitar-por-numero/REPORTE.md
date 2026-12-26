> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Invitar por número a quien creó el grupo (condición 302)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h33`
- Peldaño de evidencia alcanzado: `VERIFIED` en el entorno propio. No es `REGRESSION_VERIFIED`: falta el CI del PR y TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Invita y revoca solo quien administra ese grupo, tenga el rol que tenga | `./gradlew :servicios:grupos:build :servicios:grupos:integrationTest` | PASS, 919 pruebas, 0 fallas, 0 salteadas |
| H1.S1.M2 | grupos llama con su identidad de servicio y dice quién invita; un 401/403 queda como error propio | la misma | PASS |
| H1.S1.M3 | identidad emite y revoca a nombre de esa persona solo si llama grupos | `./gradlew :servicios:identidad:build :servicios:identidad:integrationTest` | PASS, 1.360 pruebas, 0 fallas |
| H1.S1.M4 | notificaciones cuenta el tope por la persona que invita | `./gradlew :servicios:notificaciones:build :servicios:notificaciones:integrationTest` | PASS, 707 pruebas, 0 fallas |
| H1.S1.M5 | Generados, contratos, barrido y guardias al día | `scripts/regenerar.sh`, `contractTest`, `testBarrido`, guardias de bóveda | PASS en los tres servicios y en las guardias. `RutasPorRolContratoTest` falla en esta rama sola y pasa unida a `6d8dae675` (E5) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- Recorrido con los tres servicios encendidos: [evidencia/recorrido.txt](./evidencia/recorrido.txt)
- Artifact de capturas: ninguno, sin cambio visual.

### Seguridad (regla 90.6)
- Amenaza: que la identidad de servicio de grupos sirva para actuar en un grupo ajeno, o para que alguien actúe a nombre de otra persona.
- Control: `CU69Invitar.exigirQueAdministre` antes de toda llamada; `EmisorDeInvitacion` (identidad) y `QuienPregunta` (notificaciones) aceptan a la persona solo con el token de grupos. Con la sesión de una persona, el campo da 403, aunque nombre a la misma persona.
- Pruebas: `InvitarSoloQuienAdministraWebTest`, `CU69InvitarAjenoTest`, `UsuariosInvitacionesKycWebTest`, `AutorizacionNegativaWebTest`, `HechosEmisionDeInvitacionTest`, `HechosSupresionPorCuerpoTest`, `CU69CuentaDeServicioTest` (token emitido por identidad de verdad; falla si el controlador no reconoce la cuenta de servicio), y el pacto `grupos-notificaciones-supresion.json`, que cumplen las dos partes.
- Tope por persona: 30 consultas por minuto en notificaciones y el tope diario de emisiones en identidad.
- Sin permisos nuevos en la semilla y sin abrir la consulta de supresión a PARTICIPANTE.

### Orden de despliegue
| Combinación | Qué pasa |
|---|---|
| grupos anterior con identidad y notificaciones nuevas | Igual que hoy: los campos nuevos son opcionales |
| grupos nuevo con identidad o notificaciones anteriores | Invitar contesta 503 AP-CU69-20, no crea nada y queda un error en el registro de grupos. Revocar contesta 422 y la invitación sigue vigente. Se arregla al subir el otro servicio |

Conviene subir primero identidad y notificaciones, y después grupos.

## No cubierto
- TEST y el CI del PR.
- La cuenta de servicio de grupos de TEST: en el recorrido el token lo firmó un doble con la forma del real (rol BACKOFFICE, SERVICIO_GRUPOS en permisos). R5 informó que lo probó por HTTP con una cuenta de servicio real.
- La respuesta a un número que pidió no recibir se probó con un doble, no contra la lista real.
- tarifas, cumplimiento y transparencia fueron dobles.

## Desvíos del plan
- El PLAN se escribió después del primer borrador del código, no antes como pide la regla 20.
- El recorrido mostró que una falla al buscar el teléfono en identidad salía como 500. Ahora es el mismo 503 AP-CU69-20.
- Dos pruebas de caída esperaban la excepción de red o de integración y ahora esperan `ServicioNoDisponible` AP-CU69-20: cambió la respuesta, no lo que se exige (no se crea nada y la petición no sale).
- `ClienteDeServicio.propagarTraza` pasó a público, sin cambiar lo que hace.

- El primer recorrido usó un token de servicio con el rol mal puesto y dio verde sin probar lo que importaba. Lo encontró R5. Se corrigió, se repitió el recorrido y se agregó la prueba con el token real.

## Riesgos residuales
- identidad guarda la IP y el agente de la petición, que ahora son los de grupos y no los de quien invita (R4, para después).
- La búsqueda por teléfono en identidad tiene un tope por hora común a todo el servicio de grupos (600). No cambió; sigue en la condición 307, «límites de las invitaciones por número».
- Si quien invitó deja de administrar el grupo, ya no puede revocar esa invitación, y quien lo reemplaza tampoco: vence sola.

## Decisiones y ambigüedades
- Quien no administra recibe 422 `AP-CU69-07`, como dice el contrato vigente; F1 pidió 403. A R5 le parece bien; confirma F1.
- CU-69 decía que invita cualquier participante activo; ahora dice que invita quien administra. Lo pidieron F1 y R5; lo confirma el dueño.
- El 201 neutro de un número suprimido o que ya participa no trae enlace, como antes. Sigue en la condición 308, «respuestas de las invitaciones por número».
