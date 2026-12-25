# Plan — Cumplimiento resuelve la apelación de un incumplimiento

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e4-descargo-por-mora`
- Rama: `claude/e16-resolver-apelacion-20261225`, desde `3d06cb021` · Origen: condición 214 de TEST
- Resultado observable: una persona de Cumplimiento ve en el portal las apelaciones que esperan respuesta, con su antigüedad y su
  plazo; abre el caso, lee lo que alegó la persona y la resuelve con un motivo. Quien rechazó el descargo no puede hacerlo y lo sabe antes de escribir.
- Kill-test: entrar con `INCUMPLIMIENTO_RESOLVER` a `/cumplimiento/apelaciones` con una apelación PRESENTADA en la base. Si no se ve o no se puede resolver, no está hecho.

## Hallazgos
- Hecho: `resolverApelacion` existe y exige otra persona (AP-CU25-09, AP-CU25-05; disparador R-GAR-17 en la base). `ApelacionDelDescargo.java`.
- Hecho: ninguna operación lista las apelaciones pendientes y `consultarExpediente` no trae la apelación. Solo la persona imputada la lee (`MiExpediente`).
- Hecho: `EntradaResolucionApelacion.resolucion` admite texto vacío: el servidor aceptaba resolver sin motivo.
- Hecho: el portal tiene la bandeja y la ficha de descargos para reusar (`rutas/cumplimiento/descargos`).

## Alcance
- IN: contrato de `garantia` (lista de pendientes, apelación en el expediente, motivo no vacío), su lectura en el servidor, la pantalla del portal, pruebas y derivados.
- OUT: `packages/ui`, esquema de base, reglas de quién resuelve (ya existen), app móvil, contrato de cumplimiento, tableros.
- Ambigüedades registradas: ninguna. F1 asignó 5.3.0 (la 5.2.0 es de la condición 185).

## H1 — Cumplimiento resuelve una apelación desde el portal
**CA:** Dado un descargo rechazado y apelado, cuando otra persona de Cumplimiento lo abre y decide con un motivo, entonces la apelación queda resuelta y sale de la lista; si es quien rechazó el descargo, no puede y se le dice por qué.
**DoD:** suites de garantía y portal en verde · E2E con capturas miradas · recorrido con servicios reales · REPORTE.
**Estado:** HECHO

### H1.S1 — El servidor deja leer la apelación
**CA:** Dado una apelación abierta, cuando la consulta quien tiene el permiso, entonces la recibe con su argumento, su plazo y si puede resolverla.
**DoD:** `./gradlew :servicios:garantia:check :servicios:garantia:integrationTest` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato de garantía 5.3.0 | Tiene la lista de pendientes, la apelación en el expediente y el motivo obligatorio | `python3 scripts/verificar_contratos_limites.py` → 0 | HECHO |
| H1.S1.M2 | Lista de pendientes | La más antigua primero; las resueltas no salen; dice si quien pregunta puede resolverla | `CU25LecturaDeApelacionesTest` → verde | HECHO |
| H1.S1.M3 | Apelación en el expediente | Trae argumento, plazo y resolución; nulo si no hay | `CU25LecturaDeApelacionesTest` → verde | HECHO |
| H1.S1.M4 | Permisos de la lista | Sin el permiso 403, sin sesión 401, y no se lee nada | `LecturaDeApelacionesWebTest` → verde | HECHO |
| H1.S1.M5 | Motivo obligatorio | Vacío o solo espacios es 400 y no llega al caso de uso | `LecturaDeApelacionesWebTest` → verde | HECHO |
| H1.S1.M6 | Rastro de lectura | La lista deja una fila por persona leída, sin importes | `CU25LecturaDeApelacionesTest` → verde | HECHO |
| H1.S1.M7 | Derivados del contrato al día | Los verificadores no marcan diferencias | verificadores de `scripts/` → 0 | HECHO |

### H1.S2 — La pantalla
**CA:** Dado el permiso, cuando se entra a «Apelaciones por resolver», entonces se listan, se abren y se resuelven, con sus cuatro estados.
**DoD:** `yarn typecheck && yarn lint && yarn test:front --watch=false` en verde y capturas miradas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Lista con antigüedad y plazo | Muestra hace cuántos días espera y si el plazo venció, con palabras | `bandeja-de-apelaciones.spec` → verde | HECHO |
| H1.S2.M2 | Ficha del caso | Se leen el expediente, el descargo, por qué se rechazó y lo que alegó al apelar | `pantalla-de-apelacion.spec` → verde | HECHO |
| H1.S2.M3 | Resolver con motivo y confirmación | Sin motivo no envía; con confirmación envía una sola vez | `pantalla-de-apelacion.spec` → verde | HECHO |
| H1.S2.M4 | Misma persona que decidió | Antes de escribir se le dice que la resuelve otra persona; si el servidor lo rechaza, también | `pantalla-de-apelacion.spec` → verde | HECHO |
| H1.S2.M5 | Menú, ruta y permiso | Entra solo quien tiene `INCUMPLIMIENTO_RESOLVER` | `menu-y-guardias.spec` → verde | HECHO |
| H1.S2.M6 | Accesibilidad | axe sin fallas; con teclado se llega, se confirma y el foco no se pierde | specs a11y y E2E → verde | HECHO |
| H1.S2.M7 | Capturas 360/768/1280, claro y oscuro | Las cuatro situaciones y el rechazo se ven bien | E2E `apelaciones` y mirarlas | HECHO |

### H1.S3 — Prueba de verdad
**CA:** Dado los servicios encendidos, cuando se recorre el caso entero, entonces la base guarda lo decidido.
**DoD:** salida del recorrido en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Recorrido con garantía real | La misma persona recibe AP-CU25-09 y otra la resuelve, desde el portal | recorrido con `mora_ciclo.py` u otro equivalente → salida pegada | HECHO |
| H1.S3.M2 | Regresión | Suites de garantía, portal, simulado y verificadores en verde | salidas pegadas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La 5.2.0 de garantía entra antes, por otra rama | Choque de texto en el contrato al unir | 5.3.0 asignada por F1; queda por encima |
| `mora_ciclo.py` no está en las ramas subidas | No hay recorrido armado | Pedido a A1; si no llega, se arma con garantía y base reales |
