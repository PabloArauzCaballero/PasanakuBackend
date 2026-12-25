import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart' show ErrorDeApi, ErrorDeRed;
import '../../../proveedores/huella_de_dispositivo.dart';

/// Lo que el servidor dice al recibir el pedido. Es igual exista o no la cuenta: la app
/// tampoco lo sabe, y no puede prometer que el correo llegó.
class PedidoDeClave {
  const PedidoDeClave({required this.vigencia, required this.espera});

  /// Cuánto sirve el código.
  final Duration vigencia;

  /// Cuánto hay que esperar para pedir otro.
  final Duration espera;
}

/// CU-09 §4-§5 · la persona olvidó su clave: pide un código a su correo ya confirmado y elige
/// otra clave con él. Las dos operaciones son públicas; no hay sesión.
class ClaveOlvidada {
  ClaveOlvidada(this._ref);
  final Ref _ref;

  CuentaApi get _api => CuentaApi(_ref.read(dioProvider));

  /// [pedidoId] lo genera la app: repetirlo tras un corte de red no manda otro código.
  Future<PedidoDeClave> pedir({
    required String pedidoId,
    required String identificador,
  }) async {
    final porCorreo = identificador.contains('@');
    try {
      final r = await _api.pedirClaveOlvidada(
        entradaPedidoDeClaveOlvidada: EntradaPedidoDeClaveOlvidada(
          pedidoId: pedidoId,
          telefonoE164: porCorreo ? null : identificador,
          correo: porCorreo ? identificador : null,
          huellaDispositivo: await _ref
              .read(huellaDeDispositivoProvider)
              .obtener(),
        ),
      );
      final salida = r.data;
      if (salida == null) throw ErrorDeRed();
      return PedidoDeClave(
        vigencia: Duration(seconds: salida.vigenciaSegundos),
        espera: Duration(seconds: salida.esperaParaReenviarSegundos),
      );
    } on DioException catch (e) {
      throw errorDeDominio(e);
    }
  }

  /// Prueba el código con el último pedido y después con los [anteriores]: un reenvío que el
  /// servidor no atendió no dice nada, y el código que ya había llegado sigue sirviendo.
  Future<DateTime> confirmarConAlguno({
    required String pedidoId,
    required List<String> anteriores,
    required String codigo,
    required String claveNueva,
  }) async {
    final quedan = [pedidoId, ...anteriores];
    while (true) {
      try {
        return await confirmar(
          pedidoId: quedan.removeAt(0),
          codigo: codigo,
          claveNueva: claveNueva,
        );
      } on ErrorDeApi catch (e) {
        if (e.codigo != 'AP-CU09-04' || quedan.isEmpty) rethrow;
      }
    }
  }

  /// Cambia la clave. Devuelve desde cuándo se puede volver a retirar.
  Future<DateTime> confirmar({
    required String pedidoId,
    required String codigo,
    required String claveNueva,
  }) async {
    try {
      final r = await _api.confirmarClaveOlvidada(
        entradaConfirmacionDeClaveOlvidada: EntradaConfirmacionDeClaveOlvidada(
          pedidoId: pedidoId,
          codigo: codigo,
          claveNueva: claveNueva,
        ),
      );
      final salida = r.data;
      if (salida == null) throw ErrorDeRed();
      return salida.retirosDesde;
    } on DioException catch (e) {
      throw errorDeDominio(e);
    }
  }
}

final claveOlvidadaProvider = Provider<ClaveOlvidada>(ClaveOlvidada.new);
