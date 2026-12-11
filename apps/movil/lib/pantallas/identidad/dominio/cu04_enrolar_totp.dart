import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';

enum FaseDelEnrolamiento { reposo, iniciando, pendiente, confirmando, activo }

enum FallaDelEnrolamiento {
  /// AP-CU04-09: ya tiene un TOTP confirmado; cambiarlo no se hace por acá.
  yaInscripto,

  /// AP-CU04-04: el código no corresponde a la semilla (o venció el paso de 30 s).
  codigoIncorrecto,

  /// AP-CU04-08: el enrolamiento ya se confirmó, venció o no es de esta persona.
  enrolamientoInexistente,
  sinConexion,
  otra,
}

class EstadoDelEnrolamiento {
  const EstadoDelEnrolamiento({
    this.fase = FaseDelEnrolamiento.reposo,
    this.factorId,
    this.semilla,
    this.uriOtpauth,
    this.falla,
  });

  final FaseDelEnrolamiento fase;
  final String? factorId;

  /// Base32. Se muestra una sola vez y vive solo en memoria: nunca a un log, a disco ni a la URL (regla 90.2).
  final String? semilla;
  final String? uriOtpauth;
  final FallaDelEnrolamiento? falla;
}

/// CU-04 · inscribir el segundo factor TOTP (`POST /sesion/factores/totp` y su confirmación). Sin factor inscripto
/// ningún retiro puede confirmarse: es a donde lleva «Activar mi segundo factor» en la pantalla de retiro.
class EnrolarTotp extends Notifier<EstadoDelEnrolamiento> {
  @override
  EstadoDelEnrolamiento build() {
    ref.watch(generacionDeSesionProvider);
    return const EstadoDelEnrolamiento();
  }

  DefaultApi get _api => DefaultApi(ref.read(dioProvider));

  Future<void> iniciar() async {
    if (state.fase == FaseDelEnrolamiento.iniciando ||
        state.fase == FaseDelEnrolamiento.confirmando) {
      return;
    }
    state = const EstadoDelEnrolamiento(fase: FaseDelEnrolamiento.iniciando);
    try {
      final r = (await _api.iniciarEnrolamientoTotp()).data!;
      state = EstadoDelEnrolamiento(
        fase: FaseDelEnrolamiento.pendiente,
        factorId: r.factorId,
        semilla: r.semilla,
        uriOtpauth: r.uriOtpauth,
      );
    } catch (e) {
      state = EstadoDelEnrolamiento(falla: _fallaDe(errorDeDominio(e)));
    }
  }

  Future<void> confirmar(String codigo) async {
    final antes = state;
    if (antes.fase != FaseDelEnrolamiento.pendiente || antes.factorId == null) {
      return;
    }
    state = EstadoDelEnrolamiento(
      fase: FaseDelEnrolamiento.confirmando,
      factorId: antes.factorId,
      semilla: antes.semilla,
      uriOtpauth: antes.uriOtpauth,
    );
    try {
      await _api.confirmarEnrolamientoTotp(
        factorId: antes.factorId!,
        entradaConfirmacionTotp: EntradaConfirmacionTotp(codigo: codigo),
      );
      // La semilla ya cumplió: se suelta de la memoria.
      state = const EstadoDelEnrolamiento(fase: FaseDelEnrolamiento.activo);
    } catch (e) {
      final falla = _fallaDe(errorDeDominio(e));
      // Un código equivocado se puede reintentar con la misma semilla; el resto, no.
      state =
          falla == FallaDelEnrolamiento.codigoIncorrecto ||
              falla == FallaDelEnrolamiento.sinConexion
          ? EstadoDelEnrolamiento(
              fase: FaseDelEnrolamiento.pendiente,
              factorId: antes.factorId,
              semilla: antes.semilla,
              uriOtpauth: antes.uriOtpauth,
              falla: falla,
            )
          : EstadoDelEnrolamiento(falla: falla);
    }
  }

  static FallaDelEnrolamiento _fallaDe(Object error) {
    if (error is ErrorDeRed) return FallaDelEnrolamiento.sinConexion;
    if (error is ErrorDeApi) {
      return switch (error.codigo) {
        'AP-CU04-09' => FallaDelEnrolamiento.yaInscripto,
        'AP-CU04-04' => FallaDelEnrolamiento.codigoIncorrecto,
        'AP-CU04-08' => FallaDelEnrolamiento.enrolamientoInexistente,
        _ => FallaDelEnrolamiento.otra,
      };
    }
    return FallaDelEnrolamiento.otra;
  }
}

final enrolarTotpProvider =
    NotifierProvider<EnrolarTotp, EstadoDelEnrolamiento>(EnrolarTotp.new);
