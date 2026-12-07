# Reporte — Chat lado SOCIO: permiso de ruta para el usuario de socio

> **AVANCE: 5 / 6 — 83,3 %.**

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/chat-lado-socio-permiso` (PR a `dev`, sin merge)
- Peldaño de evidencia alcanzado: **TESTED** (web + integración contra PG16 local). No `VERIFIED`: no se ejercitó el camino real con sesión TOTP ni el portal.

## Causa (reproducida)
`GuardiaDePermiso` solo deja pasar si el rol o los permisos del token traen el código de `@Permiso`. Todas las rutas del chat exigían `PARTICIPANTE`; un usuario de socio (rol ANUNCIANTE, permiso PORTAL_SOCIO) no lo tiene → 403 antes de llegar a `AccesoPorBase`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Test web que reproduce el 403 | `gradlew :servicios:conversaciones:webTest --tests '*LadoSocioPermisoWebTest*'` (antes del arreglo) | FAIL esperado: `50 tests completed, 25 failed` — [01](evidencia/01-antes-del-arreglo.txt) |
| H1.S1.M2 | Matriz negativa web (sin token 401; SOPORTE y sin-permisos 403 en las 23 operaciones; `iniciarConversacion` 403 para PORTAL_SOCIO; cliente igual) | idem | pasa ya antes del arreglo (no regresa nada) |
| H1.S2.M1 | `@PermisoAlternativo("PORTAL_SOCIO")` en 23 operaciones del lado SOCIO (no en `iniciarConversacion` ni `listarMisConversaciones`; moderación del backoffice intacta) | `gradlew :servicios:conversaciones:check -x integrationTest` | PASS (webTest: 122 tests, 0 fallos) — [04](evidencia/04-gates-check.txt) |
| H1.S2.M2 | `conversaciones.yaml`: descripción del 403 ahora dice "Sin rol de participante ni PORTAL_SOCIO…" en las 23 operaciones; contrato sin cambios de forma | idem (generador + compilación) | PASS |
| H1.S4.M1 | Hallazgos, gates, reporte, PR | `gh api` | PR abierto, sin merge |

## A medias
### H1.S3.M1 — Acceso por objeto con base real
- Qué anda: `AccesoDelLadoSocioRepositorioTest` (3 casos) pasa contra PostgreSQL 16 real con el esquema de `sql/aplicar.sql`: miembro ADMIN envía con lado SOCIO; miembro de OTRO socio, VENTAS, miembro inactivo y sin membresía reciben 404 al enviar/ver y no dejan mensajes; bandeja y carpetas de VENTAS, de otro socio y del cliente dan 404. Salida: [03](evidencia/03-integracion-contra-pg-local.txt).
- Qué no anda: no corrió por el corredor estándar (Testcontainers): el contenedor no tiene Docker. Se corrió con un override **temporal y no commiteado** de `BaseDelChat` hacia un PG local en 5433.
- Qué falta exactamente: que el CI corra `:servicios:conversaciones:integrationTest` (Testcontainers) con esta clase.
- Dónde quedó: commit pusheado, compila.

## Pendiente
Ninguno.

## Evidencia
Ver `evidencia/01..04`. Verificación de deriva de esquema: no aplica (sin cambio de esquema).

## No cubierto
- Sesión real con TOTP y portal-socios/chat-socios de punta a punta (E2E).
- `integrationTest` completo del servicio por falta de Docker; solo la clase nueva y `AccesoYListasRepositorioTest` (2/2) contra PG local.
- Rutas de tiempo real (WebSocket): el boleto se abre a PORTAL_SOCIO; el handshake con boleto no se re-probó.
- Seguridad (regla 90.6): amenaza = abrir acceso por permiso de ruta; control = `PermisoAlternativo` + `AccesoPorBase` por objeto (404); test negativo = matriz de `LadoSocioPermisoWebTest` y `AccesoDelLadoSocioRepositorioTest`; riesgo residual = cuenta con PORTAL_SOCIO que sea miembro ADMIN/ATENCION de un socio ve todo el chat de ese socio (por diseño D14).

## Hallazgo (no arreglado, fuera de alcance)
`servicios/publicidad/.../web/RutasDeResenasYSugerencias.java`: `responderResena`, `listarSugerenciasDelSocio` y `marcarSugerenciasLeidas` son operaciones del lado socio con `@Permiso("PARTICIPANTE")` → mismo 403 para un usuario de socio. `nucleo-financiero` (`BilleterasDeSocioController`) ya usa `PORTAL_SOCIO`; no se encontró el patrón roto allí.

## Desvíos del plan
- Test de integración renombrado a `AccesoDelLadoSocioRepositorioTest` para calzar el patrón del corredor `integrationTest`.
- Se levantó un PG local descartable (fuera del repo) para que jOOQ generara clases y para correr la integración.

## Riesgos residuales
Las 3 rutas de publicidad del hallazgo siguen rotas para el portal.

## Decisiones y ambigüedades
- Supuesto: denunciar, boleto de tiempo real y preferencias globales también las usa el lado SOCIO → abiertas a PORTAL_SOCIO. Confirmar con el dueño del portal si alguna sobra.
- VENTAS → 404 según D14 (`RolDeSocio.atiendeChats`), sin cambios.
