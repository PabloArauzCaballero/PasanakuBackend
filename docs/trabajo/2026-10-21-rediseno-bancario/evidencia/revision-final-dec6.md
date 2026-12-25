# Revisión final con la rúbrica `ui-quality-review` — H8.S2.M3 (dec6, 2026-12-10)

Rúbrica de 8 dimensiones (0/1/2, suma /16). Para aprobar: dimensiones **1, 4, 5 y 7 = 2**; 6 y 8 ≥ 1; el resto suma. «Objetivo en cada eje» = el umbral de la propia rúbrica (2 en las bloqueantes y en 2/3; ≥ 1 en densidad y pulido).
Todo se puntuó **con las capturas delante**: matriz `dec6` generada hoy en Linux/Flutter 3.44.8 con la app y su enrutador reales contra el contrato (1.734 capturas = 57 pantallas × 5 estados [datos, vacío, error, cargando, peor caso] × 360/412/600 dp × claro/oscuro; registro con 0 excepciones), más el recorrido web (66 capturas), los goldens (64 miradas uno por uno en `revision-goldens.md`) y el backoffice (12 de 52). Datos SINTÉTICOS (ejemplos del contrato).
Evidencia de código para la dimensión 4: `python3 scripts/verificar_frontend.py movil|diseno` (sin literales de diseño, sin formato de dinero, ningún archivo > 200 líneas) — `docs/trabajo/2026-12-10-dec6-rediseno-resto/evidencia/h8-s2-m3-verificar-frontend.txt`. Contraste (dimensión 5): `flutter test test/a11y` (H8.S2.M1) más lo mirado en claro y oscuro.

## Puntaje por flujo

| Flujo | 1 Jerarq. | 2 Alineac. | 3 Espac. | 4 Sistema | 5 Contraste | 6 Densidad | 7 Estados | 8 Pulido | Total | Veredicto |
|---|---|---|---|---|---|---|---|---|---|---|
| entrada (portada, tour, ingreso, MFA) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 16/16 | APROBADA |
| alta (registro, identidad, estado, subida) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15/16 | APROBADA CON NITS |
| billetera (inicio, recargar, retirar, extracto, QR) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 16/16 | APROBADA |
| grupos (estado, aportar, sorteo, transparencia…) | 2 | 2 | 2 | 2 | 2 | 1 | 2 | 1 | 14/16 | APROBADA CON NITS |
| mensajes | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15/16 | APROBADA CON NITS |
| perfil (perfil, dispositivos, contraseña, baja) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 16/16 | APROBADA |
| sistema (ayuda, notificaciones) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 16/16 | APROBADA |
| tienda (tienda, oferta, comercio, compras) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15/16 | APROBADA CON NITS |
| web (recorrido con Playwright) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 16/16 | APROBADA |
| backoffice (tableros, tokens compartidos) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 16/16 | APROBADA |

Bloqueantes (1, 4, 5, 7) en 2 en los diez flujos. Ningún eje queda por debajo del umbral.

## Hallazgos de esta pasada (todos corregidos y vueltos a mirar, salvo los nits)

| Severidad | Dim. | Dónde | Qué se vio | Fix |
|---|---|---|---|---|
| Mayor | 7 | grupos/sorteo-verificar | La píldora «El orden reproducido coincide con el guarda…» se cortaba con «…» (pérdida de información) | `ChipEstado` envuelve en vez de cortar; 6 pruebas (`chip_estado_largo_test`) y golden «tarjeta de grupo» regenerado y mirado. Captura posterior: frase completa en claro y oscuro |
| Mayor | 7 | grupos/mi-estado (error) | Con el servicio caído, el panel «No pudimos cargarlo» salía dos veces con dos «Volver a intentar» | Un solo aviso que reintenta las dos lecturas; 5 pruebas (`mi_estado_servicio_caido_test`, rojo antes con 2 fallos, verde después) |
| Mayor | 4 | lámina ASO «Tus grupos» | Una lámina de tienda mostraba el aviso «No pudimos leer tus aportes» | Fixture con la cuota sintética; golden regenerado y mirado |
| Menor | 8 | goldens de la hoja de compartir | Cinta roja «DEBUG» en la esquina | `conApp(sinCintaDeDepuracion: true)`; goldens regenerados y mirados |
| Mayor | 4 | `desvanecido_inferior.dart` (dec5) | `Colors.black`/`Colors.transparent` literales (gate de frontend en rojo) | Color del sistema (`Tokens.claro.text`, solo cuenta la opacidad); 3 pruebas en verde |
| Menor | 4 | `organismos_crear_grupo.dart` (246 líneas) y `errores.dart` (202) | Gate de «ningún archivo > 200 líneas» en rojo | Pie del asistente en su propio archivo (`crear_grupo_pie.dart`); textos con pista en `errores_catalogados.dart` |
| Nit | 8 | alta, mensajes, tienda, grupos | En el estado «vacío» los datos del ejemplo del contrato son valores generados con el nombre del campo («puntaje», «Niveldeconfianza», «entidadFinanciera»): la pantalla los pinta sin romper, pero no son datos reales | No es defecto de la pantalla; se revisa con datos reales en TEST |
| Nit | 6 | grupos/mi-estado (vacío) | El ejemplo `vacio` trae «Con deuda vigente» y «Bs 0,00» a la vez: contradictorio. La pantalla confía en el servidor | Se confirma con el dueño del contrato (grupos/aportes) si el ejemplo es el que debe ser |
| Nit | 8 | alta/estado (cargando) | El esqueleto no lleva título propio mientras carga | Sin cambio: no se verificó cuánto dura ni si molesta en dispositivo |

## No cubierto
- Las 1.734 capturas no se miraron una por una: 57 pantallas en 360 dp claro (datos/peor caso) y 24 pantallas × 3 estados en claro (+ 8 hojas en oscuro), más lo ya citado. 412 y 600 dp se validaron por el registro sin excepciones y los goldens.
- No se midió el contraste con una herramienta nueva en esta pasada; se usan `test/a11y` de H8.S2.M1 y la mirada.
- Lector de pantalla real y teclado: no aplica a capturas; quedan en el checklist de teléfono (H9.S1.M4).
- Datos reales: todo es sintético/contrato. El rendimiento en dispositivo (H5.S3.M1) lo mide Pablo en el iPhone.
