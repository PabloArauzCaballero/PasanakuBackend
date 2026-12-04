import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

/// ¿Hay un diálogo u hoja modal abierta en algún navegador de la app? (R-D-15)
///
/// En escritorio el menú lateral vive fuera de los navegadores, así que la barrera de un
/// modal no lo tapa: sin esto, con una hoja abierta se podía tocar el menú, salir con Tab
/// o navegar por debajo. Cada navegador (el de arriba y el de cada rama) lleva un
/// [ObservadorDeEmergentes] que anota aquí las rutas emergentes abiertas.
class Emergentes extends ChangeNotifier {
  final _abiertas = <Route<dynamic>>{};

  /// R-D-19: cuenta solo una emergente **viva** (`isActive`) y **a la vista**: su
  /// navegador no está en una rama de fondo ni debajo de una página opaca. Si la ruta
  /// cambió con la hoja abierta (URL, atrás del navegador, sesión vencida, otra rama) o
  /// su navegador se descartó al salir del shell, no apaga el menú. Las que ya no viven
  /// se olvidan acá: hay casos (un navegador descartado) en que ningún observador avisa.
  bool get hayAbierta {
    _abiertas.removeWhere((r) => !r.isActive);
    return _abiertas.any(_aLaVista);
  }

  /// Las ramas de fondo del shell y las páginas tapadas van con `TickerMode` apagado.
  static bool _aLaVista(Route<dynamic> r) {
    final contexto = r.navigator?.context;
    if (contexto == null || !contexto.mounted) return false;
    return TickerMode.getValuesNotifier(contexto).value.enabled;
  }

  /// Un observador nuevo para un navegador (uno por navegador: Flutter no comparte).
  NavigatorObserver observador() => ObservadorDeEmergentes._(this);

  static bool _esEmergente(Route<dynamic>? r) =>
      r is PopupRoute || (r is ModalRoute && !r.opaque);

  void _sumar(Route<dynamic>? r) {
    if (_esEmergente(r) && _abiertas.add(r!)) notifyListeners();
  }

  void _quitar(Route<dynamic>? r) {
    if (r != null && _abiertas.remove(r)) notifyListeners();
  }
}

class ObservadorDeEmergentes extends NavigatorObserver {
  ObservadorDeEmergentes._(this._emergentes);
  final Emergentes _emergentes;

  @override
  void didPush(Route<dynamic> route, Route<dynamic>? previousRoute) =>
      _emergentes._sumar(route);

  @override
  void didPop(Route<dynamic> route, Route<dynamic>? previousRoute) =>
      _emergentes._quitar(route);

  @override
  void didRemove(Route<dynamic> route, Route<dynamic>? previousRoute) =>
      _emergentes._quitar(route);

  @override
  void didReplace({Route<dynamic>? newRoute, Route<dynamic>? oldRoute}) {
    _emergentes._quitar(oldRoute);
    _emergentes._sumar(newRoute);
  }
}

final _porEnrutador = Expando<Emergentes>('emergentes');

/// Las emergentes del [enrutador] (una por enrutador: las pruebas crean muchos).
Emergentes emergentesDe(GoRouter enrutador) =>
    _porEnrutador[enrutador] ??= Emergentes();

/// Crea el enrutador con sus [Emergentes] ya atadas (`crearEnrutador`).
GoRouter conEmergentes(GoRouter Function(Emergentes emergentes) crear) {
  final emergentes = Emergentes();
  final enrutador = crear(emergentes);
  _porEnrutador[enrutador] = emergentes;
  return enrutador;
}
