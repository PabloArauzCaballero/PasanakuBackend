# Reporte — Catálogo de datos: la ficha de una tabla

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-ficha-de-tabla-20261225`
- Peldaño de evidencia alcanzado: `TESTED`, con prueba visual. Falta la revisión de otra persona y el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cinco pruebas que muestran los defectos | `playwright test catalogo-ficha` sobre `dev` | 5 en rojo, como se esperaba |
| H1.S1.M2 | Una tabla que no está se nombra, dice qué pudo pasar y ofrece «Volver al catálogo», en la ficha y en «Configurar tabla» | la misma | PASS |
| H1.S1.M3 | Cabecera, pestañas y contenido separados en las dos pantallas | la misma | PASS |
| H1.S1.M4 | Las cinco cifras de «Columnas» llevan icono | la misma | PASS |
| H1.S1.M5 | «Esquemas», «Tablas» y «Configurar tabla» miradas a 360 y 1280, claro y oscuro | capturas | PASS, sin desborde ni contraste |
| H1.S1.M7 | La tabla y la paginación de la lista ya no se tocan | la misma | PASS |
| H1.S1.M6 | Regresión del portal | typecheck, lint, 1945 pruebas, 13 e2e | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
- [evidencia/pruebas.txt](./evidencia/pruebas.txt)
- Capturas: 24, en una página privada que se pasa a quien revisa; no se versionan.

## No cubierto
- Las respuestas del servidor son un doble declarado: no se probó contra auditoría real.
- No se probó con lector de pantalla.

## Desvíos del plan
- Se agregó H1.S1.M7: el mismo defecto apareció en la lista al medirla.
- La prueba del 404 de la ficha esperaba «No encontramos lo que buscabas». Ahora exige el nombre de la tabla, el mensaje nuevo y el botón: pide más que antes.

## Riesgos residuales
- Causa de lo pegado: `ap-estado-de-pantalla` envuelve lo proyectado en un `<div>`, y el espacio puesto en el anfitrión no llega. `cumplimiento/verificaciones/ficha-de-expediente.ts` usa la misma forma y no se tocó, por estar fuera del alcance. No se comprobó si ahí se nota.
- En celular el título de la barra sale cortado; es de la barra común.

## Decisiones y ambigüedades
- El arreglo va en las pantallas y no en el componente compartido, que es de otra rama. Si el componente suma su propio espacio, hay que sacar `.contenido` de acá.
