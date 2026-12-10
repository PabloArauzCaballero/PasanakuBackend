/// El estado del segundo factor de un retiro y lo que puede salir mal (ver `cu11_segundo_factor_de_retiro.dart`).
/// Vive solo en memoria: ni el código ni la evidencia van a un log, a disco ni a la URL (regla 90.2).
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

  bool get esTotp => tipoDeFactor == 'TOTP';

  /// Hay un mensaje que reenviar solo cuando el factor es un mensaje.
  bool get sePuedeReenviar => tipoDeFactor != null && tipoDeFactor != 'TOTP';

  /// Segundos que le quedan al desafío (0 si ya venció o no hay desafío).
  int segundosParaVencer(DateTime ahora) {
    final s = vence?.difference(ahora).inSeconds ?? 0;
    return s < 0 ? 0 : s;
  }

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
