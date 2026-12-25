import 'package:aportaya_diseno/moviles/como_en_un_telefono.dart';
import 'package:aportaya_movil/navegacion/escritorio/corte.dart';
import 'package:aportaya_movil/navegacion/escritorio/escritorio_de_la_app.dart';
import 'package:aportaya_movil/navegacion/escritorio/shell_a_la_vista.dart';
import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

/// La app envuelta como en la web (`app_real.dart`), para las pruebas de escritorio (H7):
/// el marco de teléfono que se retira donde hay versión de escritorio y el menú lateral
/// por encima del navegador. [web] `false` = la app compilada (iOS, Android).
Widget comoEnLaWeb(GoRouter enrutador, Widget app, {bool web = true}) =>
    EscritorioHabilitado(
      habilitado: web,
      child: ComoEnUnTelefono(
        esWeb: web,
        sinMarco: () => rutaConEscritorio(enrutador),
        cambios: enrutador.routerDelegate,
        anchoSinMarco: anchoDeEscritorio,
        child: EscritorioDeLaApp(
          enrutador: enrutador,
          alElegir: enrutador.go,
          child: app,
        ),
      ),
    );
