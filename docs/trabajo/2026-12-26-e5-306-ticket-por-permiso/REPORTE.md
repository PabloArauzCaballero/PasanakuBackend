> **AVANCE: 7 / 7 — 100 %.**

# Reporte — El ticket vencido que nadie tomó avisa por permiso (condición 306)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-306-ticket-permiso-20261226`
- Peldaño: servidor `VERIFIED` contra PostgreSQL real; backoffice `TESTED` (el navegador se probó con backend simulado).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El vencido sin operador crea un aviso para `TICKET_ATENDER`, uno solo aunque el evento se repita; el que tiene operador avisa solo a esa persona | `:servicios:notificaciones:integrationTest` | PASS, 401 pruebas |
| H1.S1.M2 | Quien no trae el permiso no lo ve, no lo cuenta ni lo marca | mismo comando, `CU80TicketVencidoSinTomarTest` con `svc_notificaciones` | PASS, 2 |
| H1.S1.M3 | Las tres rutas de la campana: con permiso 200, sin permiso 403, sin sesión 401 | `:servicios:notificaciones:webTest` | PASS, 109 |
| H1.S1.M4 | Contrato 1.7.1 y generados al día | `bash scripts/regenerar.sh` | «Todo al dia» |
| H1.S1.M5 | `rutas-por-rol.txt` no cambia por esta condición | `:plataforma:comun-pruebas:contractTest` | PASS, 78 (5 de `RutasPorRolContratoTest`) |
| H1.S2.M1 | La campana aparece con `TICKET_ATENDER` | `ng test` del shell y vecinas | PASS, 48 |
| H1.S2.M2 | El aviso se ve en la campana y abre el ticket | `playwright test e2e/soporte` | PASS, 11 |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [`evidencia/notificaciones.txt`](./evidencia/notificaciones.txt), [`evidencia/esquema-y-generados.txt`](./evidencia/esquema-y-generados.txt), [`evidencia/backoffice.txt`](./evidencia/backoffice.txt).
- Capturas: miradas la campana abierta (1280 claro), la bandeja a 360 oscuro y a 768 claro. No hay artifact publicado: no se versionan.

## Seguridad
- Amenaza: abrir la campana a otra población podía mostrarle avisos ajenos.
- Control: el servidor filtra cada consulta por la persona, el rol y los permisos del token (`AvisosInternosController`, `AvisoInternoRepositorio`).
- Prueba: `CU80TicketVencidoSinTomarTest` y `CampanaDeQuienAtiendeWebTest`, casos negativos incluidos.
- El aviso lleva solo el código del ticket, sin datos de la persona.

## No cubierto
- Las pruebas del backoffice (48 y 11) corrieron antes de unir la primera tanda; no se repitieron después.
- El recorrido con conversaciones, Kafka y notificaciones levantados a la vez. El navegador usó un doble.
- La campana abierta en móvil, tablet y tema oscuro. La suite entera del backoffice y las suites de los demás servicios.

## Desvíos del plan
- La tarea de Gradle se llama `webTest`, no `apiTest`.
- Se agregó H1.S2.M2: las pruebas de soporte no cubrían la campana.
- El contrato quedó en 1.7.1: une la 1.6.1 de la primera tanda con la 1.7.0 de esta rama.
- Una corrida intermedia dio 10 fallas en las pruebas de push: `regenerar.sh` reescribía `sql/60_semillas/` mientras las pruebas leían esa carpeta (`NoSuchFileException`). Repetida sin nada en paralelo, pasó entera.

## Riesgos residuales
- El aviso es uno para todo el equipo: quien lo marca leído, o usa «Marcar leídos», lo da por leído para todos. `leidoPor` guarda quién fue. El ticket sigue vencido en la bandeja.
- Los tickets que vencieron sin operador antes del despliegue no generan aviso retroactivo.

## Decisiones y ambigüedades
- No se tocó la estructura de la base: `rol_destinatario` ya se compara con el rol y con los permisos del token, y ningún código es rol y permiso a la vez. En `sql/` cambia solo un comentario de tabla, generado desde la ficha.
- Las rutas de la campana aceptan ahora `TICKET_ATENDER`: antes daban 403 a quienes atienden soporte, incluso para el ticket a su nombre.
