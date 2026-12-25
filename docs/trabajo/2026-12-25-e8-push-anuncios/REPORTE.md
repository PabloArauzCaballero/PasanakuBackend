> **AVANCE: 8 / 29 — 27,6 %.**

# Reporte — E8: push que dice lo que pasó, campañas con medición y anuncios

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e8-push-anuncios-20261225`
- Peldaño alcanzado: H1 en `TESTED` contra un proveedor de push doble. Nada llegó a un teléfono. H2 a H4, sin empezar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cada hecho del catálogo con push tiene texto propio, sin cifras ni variables; deuda y sanciones van en neutro | `gradlew :servicios:notificaciones:test` | PASS · `evidencia/h1.txt` |
| H1.S1.M2 | El push sale con el texto y la pantalla de su hecho | `integrationTest --tests '*PushDelChat*' --tests '*PushPorHecho*'` | PASS |
| H1.S1.M3 | La bandeja guarda la misma pantalla en `url_accion` | `PushDelChatResilienciaTest` | PASS |
| H1.S1.M4 | La franja de envío rige en hora de La Paz | `VentanaDeEnvioTest` | PASS |
| H1.S1.M5 | Lo mismo con el rol `svc_notificaciones` | `PushPorHechoRolRealResilienciaTest` | PASS |
| H1.S2.M1 | Crear y listar campañas aceptan el permiso de quien gestiona | `:servicios:publicidad:webTest` | PASS |
| H1.S2.M2 | El administrador ve Publicidad; no aprueba ni modera | `matriz-de-roles.spec` + siembra dos veces | PASS |
| H1.S2.M3 | Quien crea ve sus campañas, sin «Revisar» | `pantalla-de-campanas.spec` | PASS |

## A medias
### H1.S1.M6 — La app abre los destinos de los avisos
- Qué anda: el servidor manda la ruta y una prueba cierra la lista de destinos posibles.
- Qué no anda: `rutaDelAviso` solo acepta cuatro destinos; los demás, incluido el chat, se descartan y el toque solo abre la app.
- Qué falta exactamente: sumar los destinos en `apps/movil/lib/navegacion/ruta_del_aviso.dart` y su prueba.
- Dónde quedó: pedido a E2, dueña del archivo. Sin cambios en la app.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2, H3, H4 (20 microtareas) | TODO | nada externo; siguen en esta rama y en PR separados |

## Evidencia
- `evidencia/h1.txt`. Artifact de capturas: ninguno; el cambio visual es una lista que ahora ve un rol más y un botón que se oculta.

## No cubierto
- FCM y APNs reales y un teléfono: no hay credenciales.
- La lista de campañas con el permiso nuevo no se miró en capturas.
- El orden entre el push y la bandeja en la app: la app todavía no lee la bandeja del servidor (H4.S1.M4).

## Desvíos del plan
- Los clientes generados y `packages/simulado` se construyeron en el contenedor; no se versionan.

## Riesgos residuales
- Un evento nuevo sin texto seguro sale con el general. La prueba contra el catálogo lo detecta en CI.
- Con el horario corregido, los avisos no obligatorios entre las 17:00 y las 21:00 salen en el día y los de 4:00 a 8:00 esperan. Es lo que la configuración ya decía.

## Decisiones y ambigüedades
- `ADMIN_PLATAFORMA` y `SUPER_ADMIN` reciben `PUBLICIDAD_ANUNCIANTES`, que también habilita el alta de socios comerciales. Confirmar con el usuario.
- Los avisos de deuda, sanción o restricción no lo dicen en la pantalla bloqueada. Confirmar con el usuario.
