import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/idempotencia.dart';
import 'cu11_estado_del_segundo_factor.dart';

/// Cuál es el intento vigente. La respuesta de uno anterior (se salió de la pantalla o se cambió el
/// importe mientras viajaba) no autoriza nada: se ignora, y la plata no sale sola.
mixin IntentoDelSegundoFactor on Notifier<EstadoDelSegundoFactor> {
  int _vigente = 0;
  String? _formulario;

  int get vigente => _vigente;

  /// Con [formulario], el del desafío que se abre.
  int empezarDeNuevo([String? formulario]) {
    _formulario = formulario;
    return ++_vigente;
  }

  /// `false` si la pantalla ya no está: ahí no hay otro intento que cuidar.
  bool esDeOtroIntento(int intento) => ref.mounted && intento != _vigente;

  /// Deja de valer lo que haya abierto, en camino o verificado.
  void soltar() {
    final formulario = _formulario;
    // El desafío se consume al presentarle un código: para confirmar de nuevo hace falta otro.
    if (state.fase == FaseDelSegundoFactor.verificando && formulario != null) {
      ref.read(idempotenciaProvider.notifier).cerrar(formulario);
    }
    empezarDeNuevo();
    state = const EstadoDelSegundoFactor();
  }
}
