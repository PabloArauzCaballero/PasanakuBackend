// Aparte de _soporte.dart para poder probarlo sin compilar la app entera.
import 'package:flutter_test/flutter_test.dart';

/// Deja de escuchar cuándo el sistema prende o apaga la accesibilidad, desde ANTES de que
/// empiece la primera prueba.
///
/// Por qué. iOS prende la accesibilidad cuando XCUITest se conecta, a destiempo. Flutter
/// responde abriendo una manija de semántica propia (`SemanticsBinding`), y si eso cae con la
/// prueba empezada, `flutter_test` la cuenta como una fuga de la prueba: «A SemanticsHandle was
/// active at the end of the test». Patrol 3.20.0 ya anula ese aviso, pero recién al entrar al
/// cuerpo de la prueba; `flutter_test` cuenta las manijas antes y en el medio espera un cuadro
/// real. En esa ventana el resultado dependía de la suerte.
///
/// No apaga la comprobación: una manija que abra la app o la prueba y no cierre se sigue
/// detectando. Y no cambia lo que se ve: cada prueba ya corre con la semántica prendida.
void ignorarAvisosDeSemanticaDelSistema() {
  TestWidgetsFlutterBinding
          .instance
          .platformDispatcher
          .onSemanticsEnabledChanged =
      () {};
}
