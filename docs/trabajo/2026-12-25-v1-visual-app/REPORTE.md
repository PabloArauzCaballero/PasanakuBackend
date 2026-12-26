> **AVANCE: 43 / 44 — 97,7 %.** Una descartada: la skill, que no entra al repositorio.

# Reporte — V1: base visual común y pantallas de tienda, compras, chat y permiso de avisos

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/v1-visual-app-20261225`, encima de `-h12` de E4 (8c647da7f)
- Peldaño de evidencia alcanzado: `TESTED`. Las pantallas se miraron con respuestas simuladas; no se recorrió el flujo contra los servicios reales ni en un teléfono. Falta la revisión de R2 y el CI.

## Unión sobre la tanda de esta noche (2026-12-26)
Rama `claude/f1-tanda-dos-20261226`: los 13 commits visuales sobre la primera tanda, unida hasta `d57bf4287`. Peldaño: `TESTED`; las imágenes se miraron, no se corrió en teléfono ni contra servicios reales.

| Qué | Comando | Resultado |
|---|---|---|
| Paquete, sin actualizar imágenes | `flutter test test/unidad test/widget test/a11y test/goldens --timeout 60s --concurrency=2` | `01:55 +578: All tests passed!` |
| App completa, sin actualizar imágenes | `flutter test --timeout 60s --dart-define=PAGOS_DE_PRUEBA=true --concurrency=2` | `21:01 +3166 ~4: All tests passed!` |
| Lint, formato, topes y tipos | `yarn workspace … lint` y `typecheck` | 0 en los dos |
| Sin capturas nuevas | `bash scripts/ci/sin_capturas.sh origin/dev` | `sin_capturas: OK — ninguna captura nueva` |
| Skill impeccable fuera | `git merge-base --is-ancestor` de 1e8b4b37d y 3e5991fe2; `git ls-files` | 1 y 1; ningún archivo |

- **Imágenes:** antes de regenerar, el paquete dio `+554 -24` y la app `+2776 ~4 -390`: 388 rojos de imagen y 2 de funcionamiento. Las que no cambian pasaron, así que la plataforma sirve (el CI compara en Linux con Flutter 3.44.8). Se regeneraron 24 y 397, solo las que diferían; cada una tiene píxeles distintos.
- **Las PNG de `docs/trabajo/2026-10-11…/evidencia` no son salida vieja:** `test/goldens/h10_*` y `h8_*` comparan contra ellas (también `motivo_de_salida_en_ingreso_test`), igual que las de `2026-12-01-ejec3-movil-ciclo/evidencia/r8` con `nota_de_custodia_visible_test`. Volverlas atrás pone rojo el CI; van regeneradas.
- **Rojo 1, por la unión:** la prueba nueva de #1178 esperaba «•••• 4321» con espacio común; el diseño usa espacio duro. Se ajustó como en las otras pruebas.
- **Rojo 2, de #1202:** `toques_de_campana_test` esperaba 50 ms fijos y falló una vez con la máquina cargada; sola pasó 3 de 3. Ahora espera el pedido por condición. La causa se deduce del código; no se reprodujo a propósito.
- **Texto cortado:** al 200 % la ayuda del correo terminaba en «…», en el alta y en el perfil. Ya pasaba antes de esta pasada; ahora se lee entera.
- **Generador de capturas:** usaba la campana anterior y no compilaba con la de #1202. Arreglado, con las rutas que manda el servidor.
- **No cubierto en la unión:** CI, teléfono, lector de pantalla y servicios reales. Omitidas: 4 pruebas de `test/e2e_local`. De las 421 imágenes se miró una muestra por pantalla, en claro y oscuro donde existen las dos; no una por una.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los 14 códigos sembrados tienen icono propio; uno desconocido cae en el neutro | `flutter test test/unidad/icono_de_categoria_test.dart` | PASS |
| H1.S1.M2 | Sin dibujo 3D, el carrusel muestra el icono de cada categoría; al 200 % los nombres entran | `flutter test test/widget/carrusel_de_categorias_test.dart` | PASS |
| H1.S1.M3 | `RespaldoDeFoto` para productos sin foto | `flutter test test/widget/respaldo_de_foto_test.dart` | PASS |
| H1.S1.M4 | Iniciales y logos con contorno | `flutter test test/widget/avatar_sin_foto_valida_test.dart` | PASS |
| H1.S1.M5 | Un solo set de iconos en el paquete y en la tienda | `grep -rnE '\bIcons\.' packages/diseno_flutter/lib` | Solo las tres estrellas, declaradas |
| H1.S2.M1 | Contorno de controles a 3:1 o más; perilla apagada visible; pie de burbuja a 4,5:1 | `flutter test test/unidad/contraste_de_controles_test.dart` | PASS |
| H1.S2.M2 | `HojaDeConfirmacion` deja sus acciones fijas, también con teclado | `flutter test test/widget/hoja_de_confirmacion_test.dart` | PASS; con la hoja anterior falla |
| H1.S2.M3 | Suite del paquete con imágenes, en la primera vuelta | `flutter test` | PASS, 551 |
| H4 | Color por categoría y negocio, precio con más peso, vacíos con dibujo, y los pedidos de E2 (desglose y cuenta) | `flutter test test/unidad test/widget test/a11y` | PASS, 502 |
| H4.S2.M2 | Dibujo 3D: el archivo está en el paquete y se ve en las capturas que esperan la carga; las imágenes de referencia no la esperan y muestran el respaldo | `test/capturas/marketplace_capturas_test.dart` | Se ve; sin comprobar en un teléfono |
| H2.S1.M1 a M6 | Tienda, negocio, producto, guardados, mis compras y calificar | `flutter test test/alianzas` | PASS |
| H2.S2.M1 | Permiso de avisos: «Elegís vos» y «Llegan siempre» | `flutter test test/identidad/permiso_de_avisos_test.dart` | PASS |
| H2.S2.M2 | Chat: burbujas distinguibles, envío fallido en rojo, «Enviar» destacado | `flutter test test/conversaciones` | PASS |
| H2.S3.M1 | Suite de la app, final | `flutter test --update-goldens …`, descartando después las 334 imágenes | 2888 PASS, 2 omitidas: ningún rojo de funcionamiento. **Sin** `--update-goldens`, la rama da rojo en las pruebas de imagen, a la espera de la regeneración única de F1 |
| H2.S3.M2 | Crítica: de 11/20 a 15/20, sin P0 ni P1 conocido abierto | [critica.md](./evidencia/critica.md) | Hecha por V1 sobre su propio trabajo |
| H2.S3.M3 | Página privada con el antes y el después | https://claude.ai/artifact/S2GdzGf3czWmyHuoUmivvp | Creada |
| H5.S1 | Marcador guardado en disco sólido, «Entregada y pagada» en un renglón a 360, color por negocio y fondo en no leídos | `flutter test test/alianzas test/conversaciones` | PASS, 484 |
| H5.S2.M1 a M4 | Segundo lote: grupos, perfil, campana, Inicio y vacíos | `test/capturas/v1_segundo_lote_capturas_test.dart` | 48 capturas; miradas las de los seis formatos en una muestra por pantalla |
| H5.S2.M5 | `CampoMontoGrande(accion:)` para E2 | `flutter test test/widget/campo_monto_grande_test.dart` | PASS, 9 |
| H5.S2.M6 | Suite, puertas, lint y tipos | ver pruebas.txt, tercera vuelta | App 2893 PASS y 2 omitidas; paquete 636 PASS con imágenes; lint y tipos 0 |
| H5.S3 | P2-1 y P2-2 de R2: aviso arriba del detalle, compra sin foto en tono de marca | `flutter test test/alianzas test/conversaciones` | PASS, 486 |
| H5.S3.M3 y M4 | Vacíos y errores dejan la acción a la vista con alto justo; títulos sin palabras partidas | `flutter test test/widget/estados_con_alto_justo_test.dart test/widget/titulo_entero_test.dart` | PASS, 17; con el código anterior fallan |
| H5.S4 | Tienda: guardados aparece sin correr a los otros accesos. Cuenta regresiva y resultados de trámite sin palabras partidas. Desvanecido de la hoja solo si queda texto | suites completas, aceptando imágenes que se descartaron | PASS: paquete 638, app 2894 y 2 omitidas |
| H3.S1.M1 | Skill impeccable, solo texto, con licencia y procedencia | `find .claude/skills/impeccable -type f ! -name '*.md' ! -name LICENSE` | Vacío |

## A medias
ninguna

## Pendiente
ninguna del plan. Abierto y fuera de él: los P2 y P3 de la crítica, y de R2: en la tienda a 320 con letra al doble, a «Volver a intentar» se llega desplazando, porque arriba están el buscador, los filtros y las categorías (P2); nombres de integrantes cortados en el detalle del grupo, renglones pegados en botones de dos líneas, «Cancelada, plata devuelta» en dos renglones, botones a todo el ancho en tablet y la estrella del comercio desalineada (P3). R2 revisó 9a3c2a8b3, segundo lote incluido, sin P0 ni P1. `pantalla_mis_grupos` y `pantalla_perfil`, después de TEST.

## Evidencia
- [pruebas.txt](./evidencia/pruebas.txt): comandos y salidas. · [critica.md](./evidencia/critica.md): puntaje y hallazgos.
- Artifact de capturas: página privada de arriba. Ninguna captura nueva entró al repositorio.

## No cubierto
- E8 miró `dfc28e5fe` en la app web contra los servicios reales (360, 412 y tablet; claro y oscuro): nada que la frene. Lo de H5.S4 es posterior y falta repetirlo ahí. Quedan para después de TEST: salto de 8 px al cargar la tienda, encabezados distintos entre Mensajes y Mis compras, y «Ver tus casos» suelto en Grupos.
- Teléfono real, emulador, TalkBack, VoiceOver y teclado real del sistema.
- Flujo contra los servicios reales: es otra prueba y se informa aparte.
- El dibujo 3D en una app instalada: acá no hay SDK de Android para armarla.
- Goldens en macOS y CI: no se gastó CI, por indicación.
- A 412 de ancho se miraron tienda, producto, mis compras, tu compra y negocio; el chat, a 360.
- `dev` avanzó a 7dffa87c8 (#1075) y no está unido: la base la da F1.

- De la etapa de frontend del CI no se corrió el navegador (`test:e2e` de la web). El resto sí, en local.
- `resumen_de_pasanakus.dart` se partió en dos archivos con la suite ya andando; después se repitió `test/billetera` (148 PASS), no la suite entera.

## Desvíos del plan
- El dibujo grande de vacíos y errores se desbordaba en lugares de alto fijo y podía cortar «Volver a intentar». Lo encontró R2: yo había atribuido esos rojos del paquete a la imagen de referencia sin leerlos uno por uno.
- El avatar iba con fondo de marca. Una prueba de la casa exige que sea neutro (la identidad no es un estado), así que se resolvió con contorno.
- Aparecieron en el camino y se corrigieron: perilla del interruptor apagado, pie de burbuja en oscuro, alfiler del mapa en oscuro y nombres de categoría partidos al 200 %.
- La crítica quedó en un archivo con las dos columnas, no en dos.
- El contorno nuevo cambia imágenes de referencia de pantallas que no son del lote (ingreso, alta, billetera, retirar). Su código no se tocó.
- Las imágenes regeneradas se subieron en la primera vuelta, contra la regla de F1, que leí tarde. En `3cbf329e3` volvieron a las de 8c647da7f.
- El dibujo grande de vacíos y errores empujaba «Volver a revisar» fuera de la pantalla en la billetera, a 360 con letra al 130 %. Lo detectaron tres pruebas; se corrigió el dibujo, no las pruebas.
- El número de cuenta usa un espacio duro para no partirse; se ajustó lo que esperan cinco archivos de prueba.

- La skill `impeccable` no va a `dev`, por decisión de la orquestadora: sale con un commit nuevo cuando F1 dé la base; sigue legible en `1e8b4b37d`.

## Riesgos residuales
- Resuelto por #1202: la campana ya lee del servidor, y el icono por tema se ve.
- El comentario de `Notificacion.tono` promete `exito` y `alerta`; la pantalla entiende `ok` y `aviso`. Quien conecte la campana tiene que elegir uno.
- En las hojas de confirmación el botón ahora se ve sin desplazar. Si el detalle no entra, se puede tocar sin haber leído todo; ahora el texto se desvanece sobre el botón para avisarlo. Pasa, por ejemplo, con el aviso de compra en duda a 360 de ancho. Lo tiene que mirar R2.
- `contornoDeControl` usa `text3` porque `fieldBorder` no llega a 3:1 y su valor lo fija la bóveda.
- V2 va a tener que regenerar las imágenes de billetera cuando cambie esas pantallas.

## Decisiones y ambigüedades
- «Un solo set»: los dibujos 3D de categoría aprobados por Pablo (D7) se mantienen y Lucide queda como set de iconos. Confirmar con la orquestadora.
- Una compra sin foto muestra un paquete: `MiCompra` no trae la categoría. Sumarla es un cambio de contrato, de E4.
- Los avatares de personas siguen neutros (lo fija una prueba de la casa); el color es solo para negocios.
- Los tonos son cuatro para catorce categorías: se repiten, pero nunca entre vecinas, y siempre van con icono y nombre.

## Textos
- Nuevos: «Ver cómo retirarla», «Elegís vos», «Llegan siempre», «Tu cuenta», «Tus aportes», «Tu seguridad».
- Existentes que cambiaron de forma: en el negocio, «Negocio verificado · <categoría>» son ahora dos renglones; en Mis compras, «De <comercio>» muestra solo el nombre, con el icono de tienda.
