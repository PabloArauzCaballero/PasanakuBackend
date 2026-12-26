import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../textos_de_tramites.dart';
import 'validaciones.dart';

/// El contrato pide 10 para cambiarla (`EntradaCambioDeClave`); al abrir la cuenta son 8.
const minimoAlCambiarla = 10;

String? errorClaveNueva(String valor) =>
    errorContrasena(valor) ??
    (valor.length < minimoAlCambiarla
        ? TextosDeTramites.contrasenaCorta
        : null);

/// Cómo terminó el cambio. [enDuda]: no hubo respuesta y la clave pudo haber cambiado; el
/// pedido no lleva clave de idempotencia, así que repetirlo no lo aclara.
sealed class ResultadoDelCambio {
  const ResultadoDelCambio();
}

class ClaveCambiada extends ResultadoDelCambio {
  const ClaveCambiada();
}

class ClaveRechazada extends ResultadoDelCambio {
  const ClaveRechazada({this.actual, this.nueva, this.general});
  final String? actual;
  final String? nueva;
  final String? general;
}

class CambioEnDuda extends ResultadoDelCambio {
  const CambioEnDuda();
}

typedef CambiarClave =
    Future<ResultadoDelCambio> Function({
      required String actual,
      required String nueva,
    });

/// CU-09 · `POST /cuenta/clave`: la persona cambia su clave con la sesión abierta. La sesión
/// de este dispositivo sigue; las demás se cierran.
final cambiarClaveProvider = Provider<CambiarClave>(
  (ref) => ({required actual, required nueva}) async {
    try {
      await CuentaApi(ref.read(dioProvider)).cambiarClave(
        entradaCambioDeClave: EntradaCambioDeClave(
          claveActual: actual,
          claveNueva: nueva,
        ),
      );
      return const ClaveCambiada();
    } on DioException catch (e) {
      final error = errorDeDominio(e);
      // Servidor ocupado: ni miró la clave, así que no cambió nada.
      if (error is ErrorDeApi && error.codigo == 'AP-CU04-16') {
        return const ClaveRechazada(
          general: TextosDeTramites.contrasenaServidorOcupado,
        );
      }
      if (error is! ErrorDeApi || error.estado >= 500) {
        return const CambioEnDuda();
      }
      return switch (error.codigo) {
        'AP-CU09-01' => const ClaveRechazada(
          actual: TextosDeTramites.contrasenaActualNoCoincide,
        ),
        'AP-CU09-02' || 'AP-CU09-03' => ClaveRechazada(nueva: error.mensaje),
        _ => ClaveRechazada(general: error.mensaje),
      };
    }
  },
);
