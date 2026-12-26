# Plan — Invitar por número a quien creó el grupo (condición 302)

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend (grupos, identidad, notificaciones) · Predecesor: ninguno
- Resultado observable: quien administra un grupo, con el rol PARTICIPANTE, invita, vuelve a invitar y revoca por número.
- Kill-test: con la sesión de quien creó el grupo, sin otro rol, `POST /grupos/{id}/invitaciones` no contesta 201.

## Alcance
- IN: control de administrador de ESE grupo antes de toda llamada; identidad de servicio de grupos para consultar la supresión, emitir y revocar; la persona que invita como emisora, dueña del tope y del rastro; registro propio de un 401/403 al servicio.
- OUT: permisos y semillas; abrir la consulta de supresión a PARTICIPANTE; contratos que consumen las apps.
- Ambigüedades registradas: F1 pidió 403 para quien no administra; hoy el contrato dice 422 AP-CU69-07 y se conserva (supuesto; confirma F1). El 201 neutro de un número suprimido no trae enlace y se conserva (confirman F1 y R5).

## H1 — Quien administra el grupo invita por número
**CA:** Dado quien creó un grupo con rol PARTICIPANTE, cuando invita, reinvita o revoca, entonces anda; quien no administra ese grupo no llega a ningún otro servicio.
**DoD:** suites de los tres servicios en verde, contratos y guardias de bóveda.
**Estado:** EN CURSO

### H1.S1 — Los tres servicios
**CA:** cada servicio decide por sí mismo a nombre de quién actúa grupos.
**DoD:** suites de los tres servicios.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | grupos exige administrar ese grupo al invitar y al revocar | miembro y administrador de otro grupo rechazados sin llamadas | `./gradlew :servicios:grupos:build :servicios:grupos:integrationTest` → verde | EN CURSO |
| H1.S1.M2 | grupos llama con su identidad de servicio y anota un 401/403 como error propio | cabecera de servicio y persona en cada llamada; sin credencial no sale nada | `./gradlew :servicios:grupos:test` → verde | TODO |
| H1.S1.M3 | identidad emite y revoca a nombre de la persona solo si llama grupos | con token de persona el campo da 403 | `./gradlew :servicios:identidad:build :servicios:identidad:integrationTest` → verde | TODO |
| H1.S1.M4 | notificaciones cuenta el tope por la persona que invita | con token de persona el campo da 403 | `./gradlew :servicios:notificaciones:build :servicios:notificaciones:integrationTest` → verde | TODO |
| H1.S1.M5 | generados, contratos y guardias al día | sin diferencias | `scripts/regenerar.sh` y guardias de bóveda → 0 rojos | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Orden de despliegue: grupos nuevo con identidad o notificaciones viejas | invitar da 503 hasta que suban | campos opcionales; primero identidad y notificaciones, después grupos |
