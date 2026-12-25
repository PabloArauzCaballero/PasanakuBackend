> **AVANCE: 6 / 6 — 100,0 %.**

# Reporte — El negocio ve sus chats (condición 120)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Base: #977 (`449bf7264`)
- Peldaño: `VERIFIED` en local, con servicios y Kafka reales. En TEST no se probó.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Cada cambio de acceso sale una vez, y los vínculos que ya existían se avisan solos al arrancar | `:servicios:publicidad:integrationTest` | PASS |
| H1.S1.M4–M5 | El chat aplica el aviso sin duplicar ni retroceder; otro negocio no ve nada | `:servicios:conversaciones:integrationTest` | PASS |
| H1.S1.M6 | Alta, puesta al día (0,9 s), baja (0,7 s con la misma sesión) y repetido | `recorrido/recorrido_miembros.py` | 15 de 15 · `evidencia/01-recorrido.txt` |

## A medias
ninguna.

## Pendiente
ninguna.

## Evidencia
```text
$ gradlew :servicios:{publicidad,conversaciones}:{test,webTest,integrationTest,testBarrido}   -> BUILD SUCCESSFUL in 5m 45s
```
- Artifact de capturas: ninguno, sin cambio visual.

## Entre servicios (regla 98.8)
- **Saltos:** publicidad escribe el vínculo y su versión → outbox → Kafka → conversaciones guarda su copia. Sin llamadas sincrónicas.
- **Tema:** `aportaya.publicidad.miembro_de_socio_actualizado`; cola de fallos, el mismo nombre con `.DLT`. Grupo `conversaciones-miembros-de-socio`. Los dos salen de `scripts/listar_topicos.py`.
- **Pacto:** `contratos/pactos/publicidad-conversaciones-miembro-de-socio.json`, probado de los dos lados.
- **Duplicado:** todos los avisos repetidos contra Kafka real; la copia no cambió.
- **Qué queda inconsistente:** con Kafka o `publicidad` caídos, el chat sigue con el último acceso conocido hasta que vuelvan.

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Leer los chats de otro negocio | la copia se consulta por negocio y persona; 404 | `otroNegocioYBaja`, recorrido |
| Seguir leyendo después de perder el acceso | versión creciente (R-PUB-22) y revisión cada segundo | recorrido, 0,7 s |
| Que un aviso viejo devuelva el acceso | solo se aplica una versión mayor | `elViejoNoPisa` |
| Datos personales en el aviso | cinco campos: dos identificadores, rol, activo y versión | recorrido |

## No cubierto
- TEST.
- Kafka caído durante una baja: no se ejercitó.
- Las conexiones abiertas en vivo al momento de la baja: las cubren las pruebas que ya existían (`CU153SocketRevalidacionTest`), no este recorrido.

## Desvíos del plan
- La versión de un vínculo nuevo empieza en 1 y no en 0. Se ajustaron ocho líneas de dos pruebas que la escribían a mano; ninguna comprobación cambió.

## Riesgos residuales
- Una persona vinculada sin rol, de antes de los roles, no se avisa: tampoco entra al portal.
- Si el aviso cae en la cola de fallos, hay que reprocesarlo: el trabajo ya lo dio por avisado.

## Decisiones y ambigüedades
| Pregunta | Supuesto | Confirma |
|---|---|---|
| ¿Quién atiende? | Administración y Atención; a medida, con el permiso de chat; nadie si el paquete no incluye chat | Ya decidido en CU-145 y CU-175 |
