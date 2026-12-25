# H6 — Autorrevisión `ui-quality-review` del alta (paso 1 y clave al final)

Capturas (no versionadas, `evidencia/capturas/`, se regeneran con
`flutter test test/capturas/corr_b_alta_capturas_test.dart --update-goldens`): 4 estados
(`paso1`, `paso1-no-coinciden`, `clave-al-final`, `clave-al-final-no-coinciden`) × móvil 360×740 /
tablet 768×1024 / escritorio 1280×900 × claro/oscuro, texto al 130 %. 24 capturas, `+24: All tests
passed!` (`capturas-2.txt`). Miradas: `paso1-movil-claro`, `paso1-movil-oscuro`,
`paso1-no-coinciden-movil-claro`, `paso1-no-coinciden-escritorio-oscuro` (primera tanda),
`paso1-escritorio-claro`, `clave-al-final-movil-claro`, `clave-al-final-no-coinciden-tablet-oscuro`
(segunda tanda).

## Hallazgos de la primera mirada y qué se hizo

| Sev. | Dimensión | Dónde | Hallazgo | Fix |
|---|---|---|---|---|
| Mayor | 6 Densidad | `pantalla_registro.dart`, móvil | La cabecera fija (fase + título + barra + intro) ocupaba ~230 de 740 px: con el teclado abierto quedaba muy poco formulario. | La intro pasa al área que se desplaza. **Hecho.** |
| Mayor | 2 Alineación / 6 Densidad | escritorio y tablet | Campos de 1250 px de ancho; la intro fija se pegaba al contenido desplazado. | Columna de 560 dp centrada (`anchoDelAlta`). **Hecho.** |
| Mayor | 1 Jerarquía | `bloque_clave_de_cuenta.dart` | El botón primario y la alerta vivían dentro de la tarjeta de campos: «Continuar» parecía un campo más. | La tarjeta queda solo con los campos; alerta y botón debajo. **Hecho.** |
| Menor | 1 Jerarquía | AppBar | «Crear cuenta» (barra) + «Tu cuenta» (título de fase) son dos títulos; en escritorio la barra no se alinea con la columna. | No se tocó: la barra es de Material y la comparten otras pantallas; anotado. |
| Menor | 8 Pulido | alerta «Nadie de AportaYa…» | En móvil se lee larga (5 líneas a 130 %). | No se tocó (texto de seguridad decidido antes). |

## Rúbrica (segunda tanda)

| # | Dimensión | Puntaje | Nota |
|---|---|---|---|
| 1 | Jerarquía | 2 | Un foco: los campos; «Continuar» único primario, fuera de la tarjeta |
| 2 | Alineación | 2 | Columna centrada; campos alineados a la grilla de la tarjeta |
| 3 | Espaciado | 2 | Solo `Espacio.*` |
| 4 | Consistencia | 2 | `CampoContrasena`, `Alerta`, `Boton`, `BloqueDeFormulario`, `Tarjeta`; sin literales de color/radio/tipo |
| 5 | Contraste / a11y | 2 | Error en rojo **y** borde **y** texto (no solo color); cada ojo con tooltip «Mostrar/Ocultar contraseña»; etiqueta visible en los dos campos |
| 6 | Densidad | 2 | |
| 7 | Estados | 2 | vacío, error de coincidencia, falta repetir, error del servidor (sin cambios, `errorRemoto`), cargando (`Boton.cargando`) |
| 8 | Pulido | 1 | Los dos nits de arriba |

**VEREDICTO: APROBADA CON NITS · 15/16 · bloqueantes 1, 4, 5, 7 = 2/2/2/2.** Sin hallazgos Altos.

## No cubierto

- Las pantallas de cámara (H5) no tienen captura: en `flutter test` no hay sensor y los dobles
  dibujan un rectángulo; el cambio de proporción está probado con `visor_sin_aumento_test.dart`.
- Pasos 2–4 (código, documento, datos, actividad) no se rediseñaron: el pedido «se vea muchísimo
  mejor» se aplicó al paso que se tocó (contraseña) y al contenedor común (`PantallaDeRegistro`),
  que afecta a todos los pasos (ancho y cabecera más baja). Sin maqueta nueva (AMB-B3).
- Lector de pantalla real y teclado físico.
