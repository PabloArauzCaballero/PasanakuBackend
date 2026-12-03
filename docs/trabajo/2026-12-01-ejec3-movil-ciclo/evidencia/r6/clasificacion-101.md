# Clasificación de los 101 fallos de flutter test (Flutter 3.44.8, regla 80.4)
## Comandos
$ (worktree origin/claude/nice-mayer-29szbv @ bde5d0fe7) cd apps/movil && flutter test --reporter json   # 08:03, rc=1
  resultado: success 2623 · error 68 · failure 1 · skip 3  → 69 fallos
$ (rama claude/mvp-ejec3-movil-ciclo @ 816ed3bca) cd apps/movil && flutter test --reporter json   # 08:06, rc=1
  → 101 fallos
## Base (69) por archivo
      4 test/capturas/continuar_alta_captura_test.dart
      6 test/capturas/h17_billetera_acciones_test.dart
     24 test/capturas/h17_capturas_test.dart
      4 test/capturas/movimiento/barra_de_pestanas_test.dart
     30 test/capturas/rediseno/capturas_test.dart
      1 test/capturas/rediseno/inventario_test.dart
## Rama (101) por archivo
      4 test/capturas/continuar_alta_captura_test.dart
      6 test/capturas/h17_billetera_acciones_test.dart
     24 test/capturas/h17_capturas_test.dart
      4 test/capturas/movimiento/barra_de_pestanas_test.dart
     30 test/capturas/rediseno/capturas_test.dart
      1 test/capturas/rediseno/inventario_test.dart
     20 test/goldens/h10_grupos_mi_estado_visual_test.dart
      1 test/goldens/h10_texto_200_test.dart
      6 test/goldens/h10_tour_visual_test.dart
      4 test/goldens/h8_grupos_mi_estado_oscuro_test.dart
      1 test/goldens/h8_tour_oscuro_test.dart
## Solo en la rama (32)
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · cargando · claro · 360 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · cargando · claro · 412 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · cargando · claro · 600 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · cargando · oscuro · 412 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · cargando · oscuro · 600 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · error-parcial · claro · 360 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · error-parcial · claro · 412 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · error-parcial · claro · 600 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · error-parcial · oscuro · 412 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · error-parcial · oscuro · 600 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-al-dia · claro · 360 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-al-dia · claro · 412 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-al-dia · claro · 600 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-al-dia · oscuro · 412 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-al-dia · oscuro · 600 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-deuda · claro · 360 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-deuda · claro · 412 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-deuda · claro · 600 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-deuda · oscuro · 412 dp · texto 130 %
test/goldens/h10_grupos_mi_estado_visual_test.dart	mi estado · principal-deuda · oscuro · 600 dp · texto 130 %
test/goldens/h10_texto_200_test.dart	ingreso · sistema al 200 %
test/goldens/h10_tour_visual_test.dart	tour · lámina 3 · claro · 360 dp · texto 130 %
test/goldens/h10_tour_visual_test.dart	tour · lámina 3 · claro · 412 dp · texto 130 %
test/goldens/h10_tour_visual_test.dart	tour · lámina 3 · claro · 600 dp · texto 130 %
test/goldens/h10_tour_visual_test.dart	tour · lámina 3 · oscuro · 360 dp · texto 130 %
test/goldens/h10_tour_visual_test.dart	tour · lámina 3 · oscuro · 412 dp · texto 130 %
test/goldens/h10_tour_visual_test.dart	tour · lámina 3 · oscuro · 600 dp · texto 130 %
test/goldens/h8_grupos_mi_estado_oscuro_test.dart	mi estado al día · oscuro · 360 px · texto 130 %
test/goldens/h8_grupos_mi_estado_oscuro_test.dart	mi estado cargando · oscuro · 360 px · texto 130 %
test/goldens/h8_grupos_mi_estado_oscuro_test.dart	mi estado con deuda · oscuro · 360 px · texto 130 %
test/goldens/h8_grupos_mi_estado_oscuro_test.dart	mi estado error permite reintentar · oscuro · 360 px · texto 130 %
test/goldens/h8_tour_oscuro_test.dart	cuatro láminas del tour oscuro · 360 px · texto 130 %
## Solo en la base
(ninguno)

## Causas de los 32 de la rama (failures/*_masterImage vs _testImage, miradas)
C1 (24: h10_grupos_mi_estado 20 + h8_grupos_mi_estado_oscuro 4) TEST_BUG + cambio intencional: PantallaMiEstado suma AccesoAlAporte (UX-M-01) e «Invitar» secundario (R3-14); los goldens no sobreescriben obligacionesAbiertasProvider → el adaptador real falla en el test y pinta «No pudimos leer tu cuota» incluso en el fixture cargando.
C2 (7 tests, 6 PNG: h10_tour_visual 6 + h8_tour_oscuro 1; el caso 360 oscuro de h10_tour compara contra el mismo PNG que h8_tour_oscuro) cambio intencional de texto: lámina 3 «El turno se sortea…» → «Tu turno sale de tu calificación…» (e19d67a38, sorteo retirado por decisión de negocio).
C3 (1: h10_texto_200 ingreso-360-200-desplazado) PRODUCT_BUG: UX-M-06 (57d97b5f8) cambió hintText por hint:Text sin maxLines/ellipsis; el ejemplo «Mínimo 8 caracteres» se parte en 2 líneas y el campo crece.
