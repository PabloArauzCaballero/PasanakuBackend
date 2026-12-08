# Plan — Implementar las decisiones D1, D2, D3, D4 y D8 de Pablo

- Fecha: 2026-12-08 · Repos afectados: este (rama `claude/impl3-decisiones-rls-20261208`, base `origin/dev` 34bed583a) · Predecesor: `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md` (rama `pablo/plataforma/decisiones-20261208`)
- Resultado observable: (D1) un participante resuelve por alias a quien comparte grupo con él y a nadie más, sin rol de sistema; (D2) ver una billetera ajena exige `BILLETERA_VER_TERCEROS`; (D3) quitar un permiso a un rol cierra su vigencia y no borra la fila; (D4) declarar PEP por otra persona devuelve 404 con códigos existentes; (D8) los GRANT de cada servicio salen del generador y un test lo demuestra.
- Kill-test: `GET /grupos/alias/<alias>` de alguien con quien NO comparto grupo debe seguir sin resolver, y el de un compañero debe resolver con `svc_grupos` real y sin `comoSistema`.

## Alcance
- IN: `docs/Restricciones.md` (fuente de la política RLS) + regenerado de `sql/`; `scripts/generar_ddl.py` y modelo `docs/entidades/01_identidad_usuarios.puml` (vigencia de `rol_permiso`); `servicios/grupos`, `servicios/nucleo-financiero`, `servicios/identidad`, `servicios/cumplimiento` (solo lo necesario por decisión); este directorio de trabajo.
- OUT: los `PLAN.md` de origen (los tocan otras sesiones); D5–D7, D9–D20; rediseño de `beneficiario_final`; el backoffice Angular (la ruta ya exige el permiso); cualquier despliegue, merge o servidor.
- Ambigüedades registradas: ver REPORTE.md (sección Decisiones y ambigüedades).

## H1 — Las cinco decisiones de Pablo (2026-12-08) implementadas
**CA:** Dado `DECISIONES.md`, cuando se aplican D1, D2, D3, D4 y D8, entonces cada una tiene su prueba contra el artefacto real (PostgreSQL real donde toca la base) y la matriz de autorización negativa en cada endpoint tocado.
**DoD:** cada microtarea con su comando y salida en `evidencia/`; gates del módulo; verificación de deriva; un PR a `dev`.
**Estado:** EN CURSO

### H1.S1 — Decisiones
**CA:** una fila por decisión, cada una cita la fila de origen que cierra.
**DoD:** ver cada fila.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | D4 — cierra `ejec6-rls-otros-servicios` H6.S4.M4: declarar PEP por otra persona sin ser privilegiado responde 404 con el cuerpo de código existente `AP-VAL-05`, sin código nuevo y sin tocar la base | Dado un participante B, cuando declara PEP con el `usuarioId` de A, entonces 404 `AP-VAL-05`, A no queda con declaración; el propio sigue en 201; un privilegiado sigue pudiendo | `./gradlew :servicios:cumplimiento:test --tests '*CU03*'` y la matriz web → verde | HECHO |
| H1.S1.M2 | D2 — cierra `campania-cu-principales` H5.S5.M1: saldo y movimientos de una cuenta ajena exigen `BILLETERA_VER_TERCEROS` en el token; sin él, 422 `AP-CU13-01` «no existe» (no revela existencia) | Dado B con `BILLETERA_VER`, cuando pide el saldo de la cuenta de A, entonces `AP-CU13-01`; con `BILLETERA_VER_TERCEROS` en el token, 200; la propia sigue en 200 | `./gradlew :servicios:nucleo-financiero:test --tests '*Billetera*'` + `integrationTest` dirigido → verde || HECHO |
| H1.S1.M3 | D8 — cierra `ejec6-rls-otros-servicios` H3.M2: los GRANT de cada servicio salen de `scripts/generar_ddl.py` (BORRABLES/NO_BORRABLES ya existentes) y un test del generador lo fija; se contrasta con la base real | Dado el generador, cuando se corre, entonces `sql/00_base/03_permisos.sql` coincide con la salida, `componente_score` y `puntaje_reputacion` no tienen DELETE y `rol_permiso` deja de tenerlo (D3) | `python3 scripts/generar_ddl.py` + `git diff --exit-code sql/` + prueba de privilegios contra PostgreSQL || HECHO |
| H1.S1.M4 | D3 — cierra `ejec2-seguridad-rls` H2.S1.M10: `rol_permiso` gana `vigente_hasta`; quitar un permiso hace UPDATE de la vigencia, nunca DELETE; los lectores filtran lo vigente; `rol_permiso` pasa a NO_BORRABLES | Dado un rol con un permiso, cuando CU-135 lo quita, entonces la fila sigue con `vigente_hasta` y el token ya no lo trae; con `svc_identidad` real no hay `permission denied`; volver a darlo lo reabre | `./gradlew :servicios:identidad:integrationTest --tests '*CU135*'` → verde; deriva en verde || HECHO |
| H1.S1.M5 | D1 — cierra `campania-cu-principales` H6.S4.M1 y H3.S6.M1: política RLS de `grupos.participante` que deja leer a quien comparte grupo (función SECURITY DEFINER anti-recursión) y alias resuelto sin `comoSistema` | Dado A y B en un grupo y C fuera, cuando A resuelve el alias de B, entonces 200 con el usuario de B; el alias de C no resuelve; la política no recursiona | `./gradlew :servicios:grupos:integrationTest --tests '*Alias*'` con `svc_grupos` real → verde || HECHO |
| H1.S1.M6 | Cierre: merge de `origin/dev`, gates del módulo, verificación de deriva, REPORTE.md y PR | todo lo anterior en verde y el PR abierto | salidas en `evidencia/` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Gradle/Testcontainers no corren en el entorno | no se sube de `WRITTEN` | probado: Docker y `postgres:16` disponibles en este contenedor |
| Cambio de esquema (D3) rompe lectores de `rol_permiso` | permisos mal calculados | filtro de vigencia en los dos lectores de `AccesosRepositorio` + prueba |
