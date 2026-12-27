import 'package:go_router/go_router.dart';

import 'escritorio/shell_a_la_vista.dart';

/// Abre una ruta interna desde cualquier lado: la bandeja o el toque de un aviso.
///
/// Una pantalla de las pestañas no se puede apilar sobre una que está fuera de ellas (la
/// bandeja, un chat): `push` arma un segundo marco de pestañas y la app queda en blanco.
/// Por eso primero se cierra lo que tapa las pestañas y recién ahí se apila, para que
/// «Volver» siga llevando a donde se estaba.
void abrirDestino(GoRouter enrutador, String ruta) {
  final destino = enrutador.configuration.findMatch(Uri.parse(ruta)).matches;
  final esDePestanas = destino.isNotEmpty && destino.first is ShellRouteMatch;
  if (!esDePestanas) {
    enrutador.push(ruta);
    return;
  }
  final debajo = enrutador.routerDelegate.currentConfiguration.matches;
  if (debajo.isEmpty || debajo.first is! ShellRouteMatch) {
    enrutador.go(ruta);
    return;
  }
  // Una vuelta por cada pantalla apilada: nunca más, aunque una no se deje cerrar.
  for (var i = debajo.length; i > 1 && !shellALaVista(enrutador); i--) {
    enrutador.pop();
  }
  shellALaVista(enrutador) ? enrutador.push(ruta) : enrutador.go(ruta);
}
