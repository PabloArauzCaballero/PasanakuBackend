import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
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
  const ClaveCambiada({this.cierraEsta = false});

  /// Al personal interno el servidor le cierra también la sesión con la que la cambió.
  final bool cierraEsta;
}

class ClaveRechazada extends ResultadoDelCambio {
  const ClaveRechazada({this.actual, this.nueva, this.general, this.detalle});
  final String? actual;
  final String? nueva;
  final String? general;

  /// Qué hacer, debajo de [general].
  final String? detalle;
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
      final r = await CuentaApi(ref.read(dioProvider)).cambiarClave(
        entradaCambioDeClave: EntradaCambioDeClave(
          claveActual: actual,
          claveNueva: nueva,
        ),
      );
      return ClaveCambiada(cierraEsta: r.data?.cierraLaSesionActual ?? false);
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
        // Se equivocó varias veces con la actual: solo esto espera, la cuenta sigue andando.
        'AP-CU04-05' => ClaveRechazada(
          general: TextosDeTramites.contrasenaEspera(_desde(e)),
          detalle: TextosDeTramites.contrasenaEsperaDetalle,
        ),
        'AP-CU09-02' || 'AP-CU09-03' => ClaveRechazada(nueva: error.mensaje),
        _ => ClaveRechazada(general: error.mensaje),
      };
    }
  },
);

/// Desde cuándo puede volver a probar, o `null` si el servidor no lo dijo.
String? _desde(DioException e) => switch (e.response?.data) {
  {'detalle': {'desde': final String desde}}
      when DateTime.tryParse(desde) != null =>
    Fecha.formatear(desde),
  _ => null,
};
