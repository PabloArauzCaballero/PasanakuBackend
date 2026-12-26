---
tags:
  - arquitectura
  - adr
  - publicidad
titulo: "ADR-087 — Anuncios que gestiona alguien que no es de sistemas"
estado: propuesta
fecha: 2026-12-25
---

# ADR-087 — Anuncios que gestiona alguien que no es de sistemas

> **Pendiente de confirmación** en los puntos marcados.

## Contexto

`publicidad` ya tenía campañas, moderación, entrega y factura (CU-111 a CU-114), pero nadie podía armar un anuncio sin
copiar identificadores: el público y el lugar se pedían como UUID, la imagen como una URL escrita a mano, y crear la
campaña no creaba el anuncio. La app no mostraba ninguno.

Además la entrega tenía tres fallas: un espacio quedaba mudo cuando se habían mostrado tantos anuncios como su cupo, un
conjunto agotado no volvía al día siguiente, y no se miraban ni las fechas ni el público.

## Decisión

1. **Prefijo propio `/anuncios` en `publicidad`.** No es un servicio nuevo (regla 98.7). Reusa CU-111, CU-112 y CU-113: hay
   un solo motor de entrega y una sola cola de revisión.
2. **Lugares: lista cerrada en el código**, `INICIO` y `GRUPOS`. Pagar, retirar, confirmar y la billetera no son lugares de
   anuncio, aunque el catálogo tenga un banner de billetera.
3. **Públicos: solo los que el servicio sabe comprobar.** Todas las personas, Android y iPhone. No hay ciudad ni edad:
   `publicidad` no tiene ese dato y ofrecerlo sería cobrar por algo que no se cumple. Un criterio desconocido no se
   muestra a nadie. Los dos públicos por historial de compras están hechos y **apagados hasta que Legal los confirme**
   (`PUBLICIDAD_PUBLICOS_POR_COMPRAS`).
4. **La imagen se sube como archivo** y se valida por su contenido: JPG o PNG, hasta 2 MB, de 600 a 4096 píxeles. En la
   base va la clave del objeto (ADR-034). La app muestra solo imágenes subidas así.
5. **Tope por persona y por día** en cada conjunto (`tope_por_persona_dia`), además del presupuesto diario y total.
6. **El cupo de un espacio es de anuncios que se turnan**, no de vistas.
7. **El toque abre la página del socio en la tienda**, nunca un enlace externo. Un anunciante sin página no admite toques, y
   entonces no se informa porcentaje ni se puede cobrar por toque.
8. **Con cero vistas el resultado es «sin medición»**, no 0 %. La vista la pide la app cuando el lugar está en pantalla.
9. **A la persona no se le muestra cuánto costó** ni el nombre de otra persona que anuncia: solo el de un socio comercial.

## Motivo

Quien usa la herramienta tiene que poder elegir sin traducir, y quien paga tiene que recibir lo que eligió. Un enlace
externo dentro de una app de dinero es la forma más fácil de llevar a alguien a una página falsa.

## Alternativas descartadas

- **Enlace libre moderado**: la página puede cambiar después de aprobada.
- **Guardar la ciudad en `publicidad`**: sería una segunda copia de un dato personal de `identidad`.
- **Contar la vista al descargar la imagen**: una imagen en caché no se cuenta y una precargada sí.

## Consecuencias

- El precio por mil vistas va de a 10 centavos: con otro paso, cada vista se cobraría redondeada.
- Cobrando por toque, el anuncio deja de salir cuando no queda plata para un toque más ese día.
- Una vista se cuenta al pedir el anuncio con el lugar en pantalla; no se mide cuánto tiempo estuvo a la vista.
- Los conjuntos de antes no tienen tope por persona.

## Cómo se verifica

- `CU183AnuncioTest`, `CU183ImagenDePiezaTest` y `CU113EnLaAppTest`: PostgreSQL real con el rol `svc_publicidad`.
- `CU113CupoTest`, `ImagenDeAnuncioTest`, `DesempenoYPublicoTest` y `AnunciosWebTest`.

## Ver también

[[CU-183 Armar un anuncio y ver su desempeño]] · [[CU-113 Entregar un anuncio y medir su desempeño]] ·
[[CU-112 Moderar una pieza creativa]] · [[CU-114 Liquidar y facturar el gasto publicitario]]
