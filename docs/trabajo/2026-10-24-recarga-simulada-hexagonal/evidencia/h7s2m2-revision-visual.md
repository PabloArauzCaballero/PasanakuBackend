# Revisión visual — bandeja y ficha de recargas del backoffice (CU-10)

- Corrida: `yarn playwright test e2e/visual-recargas.e2e.ts` → **42 passed** (`h7s2m2-visual.txt`). 3 viewports (390 / 834 / 1440) × 2 temas × estados: bandeja (datos, vacío, error) y ficha (datos con discrepancia, acreditada con asiento, no existe, error). Consola sin errores inesperados en cada caso (el spec lo exige).
- **Etiqueta honesta:** backend simulado con `page.route` y datos sintéticos (`VistaDeRecargaOperada`, `PaginaRecargas`). Prueba diseño, estados y consola; no el comportamiento del servicio (eso lo prueban `CU10BandejaDeRecargasTest` y el resto de `CU10*`).
- Las 42 capturas están en `.playwright/backoffice/visual/recargas/` (gitignored); en `capturas/` van 7 representativas.

## Lo que se miró (captura por captura) y lo que se encontró

| Captura | Qué se vio |
|---|---|
| `datos.tablet.light.png` | Tabla con estado como chip con texto (no solo color), importes con «Bs», columna Acciones con «Ver» (ícono + nombre). Sin recorte. |
| `datos.movil.dark.png` | La tabla colapsa a tarjetas; no se pierde ningún dato ni la acción «Ver». Tema oscuro legible. El título de la barra superior sale cortado («Recargas de sa…»): es del shell, no de esta pantalla (se anota, no se toca). |
| `ficha-datos.movil.dark.png` / `ficha-datos.escritorio.light.png` | Tres tarjetas (orden, asiento, discrepancias): una columna en móvil, tres en escritorio. Ids en monoespaciada con quiebre. La discrepancia se lee en llano. |
| `ficha-acreditada.*` | **Defecto encontrado y corregido:** el chip «Enlazado» quedaba pegado al id del asiento. Se le dio `gap` y se repitió la corrida; la captura final muestra el chip y el id separados. |
| `ficha-no-existe.escritorio.dark.png` | El vacío orienta: dice que no se encontró y qué hacer. |
| `ficha-error.movil.light.png` | Error accionable con código de seguimiento y «Volver a intentar»; no muestra el mensaje crudo del backend. |

## No cubierto
- Contra el backend real (la ficha con datos reales de `nucleo-financiero`): no se ejercitó en el navegador.
- Lector de pantalla: solo axe automático (`ficha-de-recarga.a11y.spec.ts`, 3 casos sin violaciones) y teclado por los componentes compartidos; no hubo prueba con lector real.
