---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-183
criticidad: alta
actores: [Operador de publicidad, Anunciante, Aprobador de publicidad]
normas: [Regla 91 — dinero; regla 90.1 — autorización por recurso]
---

# CU-183 — Armar un anuncio y ver su desempeño

> **Objetivo.** Que alguien que no es de sistemas suba una imagen, elija dónde, a quién, cuándo y cuánto gastar, y vea
> después qué resultado tuvo, sin copiar ningún identificador.

## Actores y disparador

- **Actor principal:** persona con `PUBLICIDAD_ANUNCIANTES`, `PUBLICIDAD_ADMINISTRAR` o, sobre lo suyo,
  `PUBLICIDAD_CAMPANA_GESTIONAR`.
- **Disparadores:** un anunciante quiere salir en la app.

## Precondiciones

1. El [[anunciante]] tiene su [[cuenta_publicitaria]] `ACTIVA`.

## Flujo principal

1. Se sube la imagen con su título. Queda como [[pieza_creativa]] `PENDIENTE` y la revisa otra persona
   ([[CU-112 Moderar una pieza creativa]]).
2. Con la imagen aprobada se elige el lugar y el público por su nombre, las fechas, lo que se gasta por día y en total, cómo
   se cobra y cuántas veces por día la ve la misma persona.
3. Nacen juntos la [[campana_publicitaria]] `EN_REVISION`, su [[conjunto_anuncios]] y su [[anuncio]].
4. Otra persona la aprueba ([[CU-111 Crear y aprobar una campaña publicitaria]]) y empieza a salir
   ([[CU-113 Entregar un anuncio y medir su desempeño]]).
5. Se ven las vistas, las personas distintas, los toques, su porcentaje y lo gastado. Se puede pausar y reanudar.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El archivo no es JPG o PNG por su contenido, pesa más de 2 MB o es muy chico o muy grande | 422 `IMAGEN_NO_ADMITIDA`; no se guarda nada |
| 1b | El almacén de archivos no responde | 503 `ALMACEN_CAIDO`; no queda imagen y se puede reintentar |
| 2a | La imagen no está aprobada o es de otro anunciante | 422 `IMAGEN_SIN_APROBAR` |
| 2b | Fechas al revés, diario mayor al total, otra moneda o un precio que se redondea | 422 `DATOS_INVALIDOS`, con el motivo en palabras |
| 3a | La misma creación llega dos veces con la misma `Idempotency-Key` | Se devuelve la primera; el presupuesto no se duplica |
| 3b | La misma clave con otro contenido | 409 `CLAVE_DE_OTRO_ANUNCIO` |
| 5a | Se reanuda algo que no estaba pausado | 409 `ESTADO_NO_PERMITE` |
| 5c | Quien anuncia quiere volver a mostrar lo que pausó la plataforma | 422 `PAUSA_DE_LA_PLATAFORMA`; la pausa de la plataforma la levanta la plataforma |
| 5b | Nadie lo vio todavía | «Sin medición», nunca 0 % |

## Postcondiciones

- Ningún anuncio sale sin que otra persona aprobara la imagen y la campaña.
- O existen campaña, conjunto y anuncio, o no existe ninguno.

## Contrato · `openapi/publicidad.yaml`

`/anuncios/lugares`, `/anuncios/publicos`, `/anuncios/imagenes`, `/anuncios/campanas` y sus pasos `pausa` y `reanudacion`.

```ts
export const ErroresCU183 = {
  IMAGEN_NO_ADMITIDA: 'AP-CU183-01',
  IMAGEN_SIN_APROBAR: 'AP-CU183-02',
  DATOS_INVALIDOS: 'AP-CU183-03',
  ANUNCIO_INEXISTENTE: 'AP-CU183-04',
  ESTADO_NO_PERMITE: 'AP-CU183-05',
  CLAVE_DE_OTRO_ANUNCIO: 'AP-CU183-06',
  ALMACEN_CAIDO: 'AP-CU183-07',
  PAUSA_DE_LA_PLATAFORMA: 'AP-CU183-08',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `IMAGEN_NO_ADMITIDA` | El archivo no es una imagen que se pueda usar |
| `IMAGEN_SIN_APROBAR` | La imagen no está aprobada o no es de ese anunciante |
| `DATOS_INVALIDOS` | Fechas, importes, moneda, lugar o público no se pueden usar |
| `ANUNCIO_INEXISTENTE` | No existe, o no es de quien pregunta (404) |
| `ESTADO_NO_PERMITE` | Se pausa o reanuda desde un estado que no corresponde |
| `CLAVE_DE_OTRO_ANUNCIO` | La clave ya creó un anuncio distinto |
| `ALMACEN_CAIDO` | No se pudo guardar o leer la imagen (503) |
| `PAUSA_DE_LA_PLATAFORMA` | Lo pausó la plataforma y lo quiere reanudar quien anuncia |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `ImagenDeAnuncio` | Tipo y medidas por contenido; puro |
| Átomo | `Desempeno` | Porcentaje o «sin medición»; puro |
| Molécula | `AnunciosRepositorio` | El anuncio entero con lo medido |
| Organismo | `CU183GestionarAnuncio` | Campaña, conjunto y anuncio en una transacción |
| Página | `AnunciosController` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.campana_pausada` · `publicidad.campana_reanudada` | — | `PUBLICIDAD_ANUNCIANTES` · `PUBLICIDAD_ADMINISTRAR` · `PUBLICIDAD_CAMPANA_GESTIONAR` sobre lo suyo |

## Interfaz

- **App:** Una tarjeta marcada «Publicidad» en Inicio y en la lista de grupos.
- **Backoffice:** Publicidad › Anuncios: lista con resultados, armado con vista previa y ficha.

## Restricciones aplicables

`R-PUB-04` · `R-PUB-05`

## Evidencia que deja

[[pieza_creativa]] · [[campana_publicitaria]] · [[conjunto_anuncios]] · [[anuncio]]

## Criterios de aceptación

```gherkin
Dado un archivo que no es una imagen aunque se llame «foto.png»
Cuando se lo sube
Entonces responde 422 IMAGEN_NO_ADMITIDA y no queda nada guardado

Dada una imagen que nadie aprobó
Cuando se arma un anuncio con ella
Entonces responde 422 IMAGEN_SIN_APROBAR y no se crea la campaña

Dado un anuncio aprobado que nadie vio
Cuando se mira su desempeño
Entonces dice «sin medición» y no muestra ningún porcentaje

Dado los lugares y públicos de la app
Cuando se arma un anuncio
Entonces se eligen por su nombre, y los de compras solo si están habilitados

Dado un anuncio que vieron dos personas y tocó una
Cuando se mira su desempeño
Entonces dice 50 % y lo gastado al centavo

Dado un anuncio que está saliendo
Cuando se lo pausa y después se lo reanuda
Entonces deja de verse y vuelve a verse

Dado un anuncio que pausó la plataforma
Cuando quien anuncia quiere volver a mostrarlo
Entonces responde 422 PAUSA_DE_LA_PLATAFORMA y sigue en pausa

Dado un anuncio que pausó quien anuncia
Cuando lo quiere volver a mostrar
Entonces puede, salvo que la plataforma también lo haya pausado

Dado un anuncio de antes, sin autor, que está saliendo
Cuando se lo mira, se lo pausa y se lo reanuda
Entonces sigue saliendo hasta que se pausa, no vuelve a salir, y su copia sí se puede aprobar

Dada una imagen JPG o PNG
Cuando se la sube
Entonces queda pendiente de revisión y se la puede volver a ver

Dado un público que se puede medir
Cuando se lo elige
Entonces dice cuántas personas distintas son, aproximado y de los últimos 30 días

Dado un público que no se mide, o de menos de 20 personas
Cuando se lo elige
Entonces no dice un tamaño

Dado un lugar con todos sus anuncios
Cuando se aprueba uno más
Entonces su ficha dice que espera lugar, y deja de decirlo cuando se libera uno
```

## Ver también

[[ADR-087 Anuncios que gestiona alguien que no es de sistemas]] · [[CU-111 Crear y aprobar una campaña publicitaria]] ·
[[CU-113 Entregar un anuncio y medir su desempeño]]
