import 'package:dio/dio.dart' show DioException, Response;

import 'errores.dart';

/// Las fases del segundo factor de un retiro; el camino está en `cu11_segundo_factor_de_retiro.dart`.
enum FaseDelSegundoFactor {
  reposo,
  abriendo,
  esperandoCodigo,
  verificando,
  verificado,
}

/// Por qué no se pudo seguir. Cada una tiene su texto accionable en `TextosBilletera`.
enum FallaDelSegundoFactor {
  /// El código no coincide (AP-CU04-04). El desafío se consume: hay que abrir otro.
  codigoIncorrecto,

  /// Pasaron los cinco minutos del desafío.
  vencido,

  /// El servidor dice que ese desafío ya se usó o no existe (AP-CU04-08).
  agotado,

  /// Demasiados intentos (AP-CU04-05 o 429).
  demasiadosIntentos,

  /// Sin red a mitad del paso; no se sabe si el servidor lo alcanzó a procesar.
  sinConexion,

  /// La persona no tiene segundo factor inscripto (AP-CU04-06): CTA para inscribirlo.
  sinFactorInscripto,

  /// El factor se acaba de reinscribir y todavía no habilita retiros (AP-CU04-11).
  enEnfriamiento,

  /// El código por correo no salió: falta un rato, o por ahora no quedan (AP-CU04-17).
  /// La operación sigue sin hacer. Con autenticador no pasa.
  sinCodigoPorAhora,

  /// AP-CU09-14: la clave se recuperó hace poco, o el equipo está revisando la cuenta.
  cuentaEnEspera,

  /// Cualquier otra: se muestra el error traducido.
  otra,
}

class EstadoDelSegundoFactor {
  const EstadoDelSegundoFactor({
    this.fase = FaseDelSegundoFactor.reposo,
    this.desafioId,
    this.vence,
    this.tipoDeFactor,
    this.falla,
    this.error,
    this.evidencia,
    this.ligadura,
    this.habilitadoDesde,
  });

  final FaseDelSegundoFactor fase;
  final String? desafioId;
  final DateTime? vence;

  /// `TOTP`, `CORREO`, `SMS`… tal como lo dice el desafío; `null` si el servidor no lo informó.
  final String? tipoDeFactor;
  final FallaDelSegundoFactor? falla;
  final Object? error;

  /// El JWT de evidencia. Solo en memoria.
  final String? evidencia;

  /// Con qué retiro se abrió el desafío (`monto|destino`): si cambia, este desafío ya no sirve.
  final String? ligadura;

  /// Con [FallaDelSegundoFactor.enEnfriamiento], `cuentaEnEspera` o `sinCodigoPorAhora`:
  /// desde cuándo se puede seguir, si lo dijo.
  final DateTime? habilitadoDesde;

  bool get esTotp => tipoDeFactor == 'TOTP';

  /// Hay un mensaje que reenviar solo cuando el factor es un mensaje.
  bool get sePuedeReenviar => tipoDeFactor != null && tipoDeFactor != 'TOTP';

  bool vencidoA(DateTime ahora) => vence != null && !ahora.isBefore(vence!);

  EstadoDelSegundoFactor conFalla(
    FallaDelSegundoFactor falla, {
    Object? error,
    FaseDelSegundoFactor? fase,
  }) => EstadoDelSegundoFactor(
    fase: fase ?? FaseDelSegundoFactor.reposo,
    desafioId: desafioId,
    vence: vence,
    tipoDeFactor: tipoDeFactor,
    falla: falla,
    error: error,
    ligadura: ligadura,
  );
}

/// `250` → `250.00`, `250.5` → `250.50`; `null` si no es un importe decimal exacto.
/// La ligadura compara el texto: tiene que ser el mismo en el desafío y en el retiro.
String? montoConDosDecimales(String monto) {
  final m = RegExp(r'^(\d{1,12})(?:\.(\d{1,2}))?$').firstMatch(monto.trim());
  if (m == null) return null;
  return '${m.group(1)}.${(m.group(2) ?? '').padRight(2, '0')}';
}

/// Qué falla es, según lo que respondió el servidor.
FallaDelSegundoFactor fallaDelSegundoFactor(Object error) {
  if (error is ErrorDeRed) return FallaDelSegundoFactor.sinConexion;
  if (error is ErrorDeApi) {
    return switch ((error.estado, error.codigo)) {
      (_, 'AP-CU04-04') => FallaDelSegundoFactor.codigoIncorrecto,
      (_, 'AP-CU04-08') => FallaDelSegundoFactor.agotado,
      (_, 'AP-CU04-05') || (429, _) => FallaDelSegundoFactor.demasiadosIntentos,
      (_, 'AP-CU04-06') => FallaDelSegundoFactor.sinFactorInscripto,
      (_, 'AP-CU04-11') => FallaDelSegundoFactor.enEnfriamiento,
      (_, 'AP-CU09-14') => FallaDelSegundoFactor.cuentaEnEspera,
      (_, 'AP-CU04-17') => FallaDelSegundoFactor.sinCodigoPorAhora,
      _ => FallaDelSegundoFactor.otra,
    };
  }
  return FallaDelSegundoFactor.otra;
}

/// `detalle.habilitadoDesde` de AP-CU04-11 o `detalle.desde` de AP-CU04-17. `null` si no vino o no se
/// entiende.
DateTime? habilitadoDesdeDe(Object e) => switch (e) {
  DioException(
    response: Response(data: {'detalle': {'habilitadoDesde': final String d}}),
  ) =>
    DateTime.tryParse(d),
  DioException(
    response: Response(data: {'detalle': {'desde': final String d}}),
  ) =>
    DateTime.tryParse(d),
  _ => null,
};
