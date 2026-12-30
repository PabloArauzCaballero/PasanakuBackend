---
tags:
  - caso-uso
  - modulo/14-publicidad-y-campanas
codigo: CU-186
criticidad: media
actores: [Operador de publicidad, Aprobador de publicidad, Público sin sesión]
normas: [OWASP Unvalidated Redirects and Forwards, OWASP XSS Prevention]
---

# CU-186 — Armar y publicar una pagina de enlaces

> **Objetivo.** Que alguien que no es de sistemas arme una página con títulos, textos y botones, la publique y pueda
> volver a una versión anterior, sin que nadie pueda usarla para mandar a la gente a un sitio falso.

## Actores y disparador

- **Actor principal:** operador con `ENLACES_GESTIONAR`.
- **Actores secundarios:** otra persona con `ENLACES_APROBAR`; cualquiera que abra la página.
- **Disparador:** hace falta juntar varios enlaces en una sola dirección.

## Precondiciones

1. La persona tiene sesión y el permiso de lo que quiere hacer.
2. Para tener dirección, el entorno tiene `ENLACES_URL_PAGINAS`.

## Flujo principal

1. El operador crea la página (`ENLACES_GESTIONAR`) y guarda bloques en el borrador. Lo público no cambia.
2. Publica. El sistema saca una versión con ese contenido.
3. Si todos los destinos están en la lista permitida, queda publicada; si no, espera a otra persona (`ENLACES_APROBAR`).
4. Cualquiera ve lo publicado en `/p/<codigo>`. Los destinos no viajan: cada botón se abre por el identificador de su bloque, que sale del contenido: si el botón cambió, el enlace
   de antes da «no disponible» en lugar de llevar a otro destino.
5. Para volver atrás se restaura una versión anterior: crea una versión nueva con la misma regla.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Un bloque no se admite | 422 `AP-CU186-01` con `posicion` y `razon` |
| 1b | Otra persona cambió la página | 409 `AP-CU186-02` |
| 2a | Vacía o igual a lo publicado | 409 `AP-CU186-06` |
| 3a | Aprueba quien pidió | 422 `AP-CU186-03` |
| 3b | La versión ya se decidió o se reemplazó | 409 `AP-CU186-04` |
| 3c | Rechazo sin motivo | 422 `AP-CU186-05` |
| — | La página o la versión no existe | 404 `AP-CU186-09` |
| — | Sin sesión / sin el permiso | 401 / 403 |

## Postcondiciones

- Lo publicado es una versión que no cambia, aprobada por la lista o por otra persona.
- El código de la página es siempre el mismo.

## Contrato · `openapi/publicidad.yaml` 5.8.0

`listarPaginasDeEnlaces`, `verPaginaDeEnlaces`, `verVersionesDePagina` (`ENLACES_GESTIONAR` o `ENLACES_APROBAR`);
`crearPaginaDeEnlaces`, `guardarBorradorDePagina`, `publicarPaginaDeEnlaces`, `restaurarVersionDePagina`
(`ENLACES_GESTIONAR`); `decidirVersionDePagina` (`ENLACES_APROBAR`); `verPaginaPublica` y `abrirBloqueDePagina` (públicas).

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `Bloque` | Admite o rechaza un bloque |
| Molécula | `PaginaRepositorio` · `VersionDePaginaRepositorio` | Fila bloqueada y versiones |
| Organismo | `CU186AdministrarPaginas` | Borrador, publicar, decidir, restaurar |
| Organismo | `ConsultarPaginas` | Listado y lo que ve el público |
| Página | Backoffice › Páginas y `/p/<codigo>` | Editar, ver antes y mostrar |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (ningún otro servicio lo consume) | — | `ENLACES_GESTIONAR` · `ENLACES_APROBAR` |

## Interfaz

- **Backoffice:** editor de bloques con vista previa, publicar, aprobar e historial de versiones.
- **Público:** los bloques publicados.

## Restricciones aplicables

`R-ENL-05` · `R-ENL-06` · `R-ENL-07`

## Evidencia que deja

`pagina_enlaces` · `version_pagina_enlaces`

## Criterios de aceptación

```gherkin
Dado un destino fuera de la lista permitida
Cuando se publica la página
Entonces sigue visible lo anterior hasta que otra persona la aprueba

Dada una versión publicada
Cuando alguien intenta editarla en la base
Entonces la base lo rechaza

Dado un título con marcas de HTML
Cuando se ve la página
Entonces se lee como texto
```

## Ver también

[[CU-185 Crear y administrar un enlace corto con su QR]] · [[ADR-089 Paginas de enlaces con versiones inmutables]] · [[CU-187 Ver las aperturas de enlaces y paginas]]
