---
tags:
  - arquitectura
  - adr
  - publicidad
titulo: "ADR-089 — Paginas de enlaces con versiones inmutables"
estado: propuesta
fecha: 2026-12-27
---

# ADR-089 — Paginas de enlaces con versiones inmutables

> **Pendiente de confirmación:** el dominio del sitio público y quiénes administran y aprueban.

## Contexto

La página de enlaces (CU-186) se comparte con la marca. Cambiar un botón después de repartida tiene el mismo riesgo que
cambiar el destino de un QR (ADR-088).

## Decisión

1. Se edita un **borrador**; publicar saca una **versión** que no se edita ni se borra (R-ENL-05).
2. Misma regla de aprobación que los enlaces: fuera de la lista permitida, otra persona (R-ENL-07).
3. **Bloques tipados en JSON**, texto plano. La pantalla lo escribe como texto: no hay HTML que sanear.
4. El público no recibe los destinos: abre cada botón por su posición, y así se cuenta el clic.
5. La página pública vive en `apps/web` (`/p/<codigo>`), dibujada en el navegador, sin caché ni indexado.
6. Restaurar es pedir de nuevo el contenido viejo, no mover un puntero hacia atrás.

## Motivo

Lo repartido con la marca tiene que poder corregirse sin que una sola persona pueda apuntarlo a otro lado, y tiene que
quedar constancia de qué vio el público.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| HTML libre | Abre XSS y depende de sanear bien para siempre |
| Editar lo publicado en su lugar | No se puede demostrar qué vio el público |
| Dibujar en el servidor | La vista se contaría con el agente del servidor, no con el de quien mira |

## Consecuencias

- Cada publicación deja una fila más; el historial crece y no se poda.
- Sumar estilos o imágenes exige un tipo de bloque nuevo, no una opción libre.

## Cómo se verifica

`CU186Test` con el rol `svc_publicidad` y `PaginasDeEnlacesWebTest`.

## Ver también

[[CU-186 Armar y publicar una pagina de enlaces]] · [[ADR-088 Motor de enlaces dentro de publicidad]]
