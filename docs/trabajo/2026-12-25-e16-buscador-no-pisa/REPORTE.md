# Reporte — El buscador no cancela el clic, y lo buscado no deja rastro (condición 176)

> **AVANCE: 9 / 9 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-buscador-no-pisa-20261225`, desde `dev` `b5a47bbe8`
- Peldaño de evidencia alcanzado: `TESTED`
- R6 rechazó la versión anterior (`79510d0b5`): lo buscado quedaba en el historial del navegador, también después de «Salir».

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Escribir y tocar una fila enseguida abre la ficha, aunque tarde en bajar | `yarn ng test` en `packages/ui` | PASS; sin el arreglo, falla. [pruebas.txt](./evidencia/pruebas.txt) |
| H1.S1.M2 | Si la salida no ocurre, la búsqueda se aplica igual | mismo comando | PASS |
| H1.S1.M3 | En el catálogo de datos, al volver atrás la búsqueda está aplicada, una sola vez | mismo comando | PASS |
| H1.S1.M4 | El catálogo lo cumple en el navegador, con datos de prueba | `tableros-por-rol.e2e.ts` completo | PASS |
| H2.S1.M1 | Al salir, lo pendiente se descarta; en el catálogo queda en memoria hasta volver o cerrar la sesión | `yarn ng test` en `packages/ui` | PASS |
| H2.S1.M2 | Admisiones, que busca por postulante, y Grupos ya no escriben en la dirección | `yarn test:front` | PASS |
| H2.S1.M3 | Las búsquedas recientes de la cabecera viven en memoria y se van al salir | `yarn test:front` | PASS |
| H2.S1.M4 | La barra de chips compartida no ofrece buscador | `yarn test:front` | PASS |
| H2.S1.M5 | 45 pantallas con buscador, y el recorrido de R6: buscar, abrir la ficha, salir, volver atrás dos veces | `buscadores-sin-rastro.e2e.ts` | PASS; con el código anterior fallan las tres pruebas |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt). Artifact de capturas: ninguno, sin cambio visual.

### Seguridad
- **Amenaza:** en una máquina compartida, otra persona o un script de la página lee qué nombre, teléfono o correo se buscó.
- **Control:** `packages/ui/src/barra-de-filtros/recuerdo-de-busqueda.ts` y `busqueda-demorada.ts`; lo vacía `Sesion.cerrar()`. Los campos de búsqueda piden al navegador que no recuerde lo escrito (`autocomplete="off"`).
- **Prueba:** `apps/backoffice/e2e/buscadores-sin-rastro.e2e.ts` mira la dirección, el estado de cada entrada del historial, el título, los dos almacenamientos y los pedidos a la red.

## No cubierto
- Los E2E usan respuestas simuladas.
- Que el navegador no guarde el campo en disco al restaurar pestañas: se le pide, no se comprobó.
- El detalle de un catálogo operativo, las solicitudes de un grupo y las columnas de una tabla también buscan, con el mismo componente en memoria; no están en el recorrido porque necesitan un identificador.
- Si se sale con «atrás» del navegador con algo a medio escribir en el catálogo, ese texto se pierde.

## Desvíos del plan
- H2 se agregó por el rechazo de R6.
- Dos pruebas cambiaron porque cambió el requisito: Admisiones y Grupos comprobaban que la búsqueda se leyera de la dirección. Ahora comprueban que filtre y que la dirección no la lleve. La de la barra de chips pasó a comprobar que no haya buscador.

## Riesgos residuales
- El catálogo de datos y el centro de ayuda siguen con la búsqueda en la dirección: buscan tablas y guías. Si alguien escribe ahí el nombre de una persona, queda.
- En `identidad`, `GET /usuarios/por-telefono` y `GET /usuarios-internos?busqueda=` reciben el dato en la dirección, que llega a los registros de acceso. El backoffice no los usa para buscar. Fuera de este alcance.
- Un clic en los milisegundos en que la búsqueda del catálogo ya aplicada todavía navega la cancela: la ficha abre, y ese texto se pierde.

## Decisiones y ambigüedades
- En los buscadores de personas se pierde la búsqueda al volver atrás: lo decidió la orquestadora.
- «Personas» se tomó en sentido amplio: todos los listados descartan, salvo el catálogo de datos.
