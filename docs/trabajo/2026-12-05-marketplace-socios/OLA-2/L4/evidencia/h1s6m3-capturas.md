# H1.S6.M3 — Prueba visual (capturas MIRADAS)

Comando (DoD): `CAPTURAS_DIR=.playwright/capturas-v2 yarn workspace @aportaya/portal-socios test:e2e e2e/capturas.e2e.ts`
— «backend simulado» (doble declarado sobre @aportaya/simulado). Capturas FUERA del repo (artifact de CI
`portal-socios-capturas`); `scripts/ci/sin_capturas.sh` rechaza imágenes versionadas.

Matriz: 10 vistas × 3 viewports (360×800, 768×1024, 1280×800) × 2 temas (claro/oscuro, `prefers-color-scheme`) ×
3 niveles (datos, vacío, error 501) = 180, + cajón de producto, revisión de importación, código de retiro (18) y menú
del teléfono abierto (2) = **200 capturas**. Cada combinación además AFIRMA que la página no desborda a lo ancho.

## Corridas

```text
# 1ª corrida (antes de las correcciones): 31 passed (2.4m), 200 capturas — sin chequeo de desborde todavía.
# 2ª corrida (con correcciones + chequeo de desborde horizontal por combinación):
  31 passed (2.5m)
# 3ª corrida dirigida tras ajustar la cabecera de los paneles (-g "analitica · datos"):
  1 passed (17.4s)
```

## Qué se miró y qué se encontró (inspección real, hojas de contacto por viewport)

| Hallazgo (1ª corrida) | Clase | Corrección | Verificado en |
|---|---|---|---|
| Móvil: Productos/Ventas ~570 px y Importar ~415 px de ancho (scroll horizontal de página): filtros de 5 opciones y `<input type=file>` sin encogerse | PRODUCT_BUG | filtros con `overflow-x: auto`; campo de archivo `min-width: 0`; grid `minmax(0, 1fr)` | 2ª corrida: chequeo de desborde verde en 200 combinaciones; hoja móvil mirada |
| Móvil (tarjetas): título/categoría y stock/reservados repartidos a los costados | PRODUCT_BUG | contenido de celda apilado (`.pila`) en Productos y Usuarios | hoja móvil Productos mirada |
| Tendencia en móvil: «16 nov 23 nov» y «11 reseñas12 reseñas» superpuestos | PRODUCT_BUG | rótulos cada N contando desde la última semana | recorte móvil mirado |
| Conmutador «Gráfico/Tabla» tan pesado como el selector de período y bajando de línea | UX | botón liviano «Ver como tabla» con `aria-pressed`; la cabecera se envuelve solo si no entra | escritorio claro/oscuro y móvil mirados |
| Columna de términos angosta («entrega rápida» partido) | UX | columna de etiqueta 3fr | escritorio mirado |
| Tarjetas de analítica apiladas de a una en móvil (página muy larga) | UX | dos columnas desde 9,5rem | móvil mirado |

Mirado sin defectos: Analítica (escritorio claro y oscuro, móvil), Productos/Ventas/Importar móvil claro, estados
vacío (Analítica escritorio, Retirar móvil con saldo cero, Usuarios tablet, Productos móvil oscuro) y error 501
(Productos escritorio oscuro, Billetera móvil oscuro): mensaje humano, código de seguimiento y «Volver a intentar».

## No cubierto por la inspección

- No se abrieron una por una las 200 imágenes: se miraron las hojas indicadas arriba; el resto queda cubierto solo por
  el chequeo automático de desborde y por axe (claro y oscuro, nivel datos).
- «Choose File / No file chosen»: es la interfaz nativa del Chromium de prueba (en inglés); un navegador en español la
  muestra en su idioma.
- Billetera en error muestra tres veces el mismo aviso 501 (saldos, movimientos, retiros): correcto pero repetitivo.
