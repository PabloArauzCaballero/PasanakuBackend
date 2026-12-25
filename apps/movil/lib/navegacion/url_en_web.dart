import 'package:go_router/go_router.dart';

/// UX-M-26 (H8.S2.M11): en la web, la barra de direcciones muestra la pantalla que
/// la persona tiene delante también cuando se llegó con `push` (go_router, por
/// defecto, deja la URL de la pantalla de abajo). Así copiar el enlace o recargar
/// lleva a la misma pantalla.
///
/// go_router advierte que la URL de una ruta empujada «no siempre se puede abrir como
/// enlace directo». En esta app toda pantalla empujada es una `GoRoute` declarada con
/// su ruta completa y el enrutador la protege igual que a un enlace profundo
/// (`decidirRuta`); `url_refleja_push_test.dart` lo fija para las rutas empujadas.
/// Solo afecta a la web.
void urlReflejaLaPantallaEmpujada() {
  GoRouter.optionURLReflectsImperativeAPIs = true;
}
