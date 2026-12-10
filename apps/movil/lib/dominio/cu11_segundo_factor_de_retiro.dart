import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart'
    as identidad;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import '../dominio/errores.dart';
import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cu11_retirar_saldo.dart';

/// CU-11 · el segundo factor de un retiro (dec11 lote8).
///
/// `nucleo-financiero` no acepta el código que escribe la persona: acepta la **evidencia** firmada por
/// `identidad`, ligada a ESTE retiro (cuenta, destino, monto, moneda y la misma `Idempotency-Key` con
/// que se enviará). El camino es el del pacto
/// `contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json`:
///
/// 1. `POST /sesiones/desafios` con `proposito: RETIRO` y la `ligadura` → `desafioId`, `expiraEn`.
/// 2. La persona escribe el código (mensaje o app de autenticación, según `tipoDeFactor`).
/// 3. `POST /sesiones/desafios/{id}/verificacion` → `evidencia`.
/// 4. Recién entonces `POST /billetera/retiros` con `evidenciaMfa`.
///
/// El código y la evidencia viven solo en memoria: nunca van a un log, a una URL ni al disco (regla 90.2).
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

class SegundoFactorDeRetiro extends Notifier<EstadoDelSegundoFactor> {
  static String formularioDelDesafio(String cuentaId) =>
      'cu11-desafio-$cuentaId';

  @override
  EstadoDelSegundoFactor build() {
    ref.watch(generacionDeSesionProvider);
    return const EstadoDelSegundoFactor();
  }

  identidad.DefaultApi get _api => identidad.DefaultApi(ref.read(dioProvider));

  static String _contenido(String monto, String destino) => '$monto|$destino';

  /// Abre el desafío ligado a este retiro. La misma clave que usará `RetirarSaldo` va en la ligadura.
  Future<void> abrir({
    required String cuentaId,
    required String monto,
    required String instrumentoDestinoId,
  }) async {
    if (state.fase == FaseDelSegundoFactor.abriendo ||
        state.fase == FaseDelSegundoFactor.verificando) {
      return; // doble toque
    }
    final exacto = montoConDosDecimales(monto);
    if (exacto == null) return;
    final contenido = _contenido(exacto, instrumentoDestinoId);
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    // Un desafío anterior (reenvío, vencido, equivocado) ya no se puede reusar: otro desafío, otra clave.
    // Si el intento anterior solo falló por red, no hay `desafioId` y la clave se conserva.
    if (state.desafioId != null) {
      idempotencia.cerrar(formularioDelDesafio(cuentaId));
    }
    state = const EstadoDelSegundoFactor(fase: FaseDelSegundoFactor.abriendo);
    final claveDelRetiro = idempotencia.claveDe(
      RetirarSaldo.formularioId(cuentaId),
      contenido: contenido,
    );
    final claveDelDesafio = idempotencia.claveDe(
      formularioDelDesafio(cuentaId),
      contenido: contenido,
    );
    try {
      final r = await _api.abrirDesafioDeStepUp(
        idempotencyKey: claveDelDesafio,
        entradaDesafioDeStepUp: identidad.EntradaDesafioDeStepUp(
          proposito: identidad.EntradaDesafioDeStepUpPropositoEnum.RETIRO,
          ligadura: identidad.LigaduraDeRetiro(
            cuentaBilleteraId: cuentaId,
            instrumentoDestinoId: instrumentoDestinoId,
            monto: exacto,
            moneda: identidad.LigaduraDeRetiroMonedaEnum.BOB,
            claveIdempotencia: claveDelRetiro,
          ),
        ),
      );
      final d = r.data!;
      state = EstadoDelSegundoFactor(
        fase: FaseDelSegundoFactor.esperandoCodigo,
        desafioId: d.desafioId,
        vence: d.expiraEn,
        tipoDeFactor: d.tipoDeFactor?.value,
        ligadura: contenido,
      );
    } catch (e) {
      final error = errorDeDominio(e);
      idempotencia.trasElFallo(formularioDelDesafio(cuentaId), e);
      state = EstadoDelSegundoFactor(
        falla: _fallaDe(error),
        error: error,
        ligadura: contenido,
      );
    }
  }

  /// Presenta el código del desafío abierto. El desafío se consume en el primer intento, acierte o no.
  Future<void> verificar({
    required String cuentaId,
    required String codigo,
    required DateTime ahora,
  }) async {
    final id = state.desafioId;
    if (id == null || state.fase != FaseDelSegundoFactor.esperandoCodigo) {
      return; // doble toque o sin desafío
    }
    if (state.vencidoA(ahora)) {
      state = state.conFalla(FallaDelSegundoFactor.vencido);
      return;
    }
    final antes = state;
    state = EstadoDelSegundoFactor(
      fase: FaseDelSegundoFactor.verificando,
      desafioId: id,
      vence: antes.vence,
      tipoDeFactor: antes.tipoDeFactor,
      ligadura: antes.ligadura,
    );
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    try {
      final r = await _api.verificarDesafioDeStepUp(
        desafioId: id,
        entradaVerificacionDeStepUp: identidad.EntradaVerificacionDeStepUp(
          factor: identidad.FactorPresentado(
            tipo: antes.esTotp
                ? identidad.FactorPresentadoTipoEnum.TOTP
                : identidad.FactorPresentadoTipoEnum.OTP,
            valor: codigo,
          ),
        ),
      );
      // El desafío quedó consumido: un desafío nuevo lleva otra clave.
      idempotencia.cerrar(formularioDelDesafio(cuentaId));
      state = EstadoDelSegundoFactor(
        fase: FaseDelSegundoFactor.verificado,
        desafioId: id,
        vence: r.data!.expiraEn,
        tipoDeFactor: antes.tipoDeFactor,
        evidencia: r.data!.evidencia,
        ligadura: antes.ligadura,
      );
    } catch (e) {
      final error = errorDeDominio(e);
      if (esRechazoDefinitivo(e)) {
        idempotencia.cerrar(formularioDelDesafio(cuentaId));
      }
      // Sin conexión: no se sabe si el servidor lo alcanzó a consumir; la persona puede
      // reintentar el mismo código o pedir uno nuevo.
      state = antes.conFalla(
        _fallaDe(error),
        error: error,
        fase: error is ErrorDeRed
            ? FaseDelSegundoFactor.esperandoCodigo
            : FaseDelSegundoFactor.reposo,
      );
    }
  }

  /// La evidencia ya se usó (o el servidor la rechazó): no sirve para otro intento.
  void descartarEvidencia() {
    if (state.evidencia == null) return;
    state = const EstadoDelSegundoFactor();
  }

  /// Cambió el monto o el destino, o se salió de la pantalla: el desafío no sirve para otro retiro.
  void reiniciar() {
    state = const EstadoDelSegundoFactor();
  }

  /// La persona cambió lo que va a retirar: si ya había un desafío o una evidencia de OTRO retiro, se descartan.
  void siCambioElRetiro({required String? monto, required String destino}) {
    final ligada = state.ligadura;
    if (ligada == null) return;
    final exacto = monto == null ? null : montoConDosDecimales(monto);
    if (exacto == null || _contenido(exacto, destino) != ligada) {
      state = const EstadoDelSegundoFactor();
    }
  }

  static FallaDelSegundoFactor _fallaDe(Object error) {
    if (error is ErrorDeRed) return FallaDelSegundoFactor.sinConexion;
    if (error is ErrorDeApi) {
      return switch ((error.estado, error.codigo)) {
        (_, 'AP-CU04-04') => FallaDelSegundoFactor.codigoIncorrecto,
        (_, 'AP-CU04-08') => FallaDelSegundoFactor.agotado,
        (_, 'AP-CU04-05') ||
        (429, _) => FallaDelSegundoFactor.demasiadosIntentos,
        (_, 'AP-CU04-06') => FallaDelSegundoFactor.sinFactorInscripto,
        (_, 'AP-CU04-11') => FallaDelSegundoFactor.enEnfriamiento,
        _ => FallaDelSegundoFactor.otra,
      };
    }
    return FallaDelSegundoFactor.otra;
  }
}

final segundoFactorDeRetiroProvider =
    NotifierProvider<SegundoFactorDeRetiro, EstadoDelSegundoFactor>(
      SegundoFactorDeRetiro.new,
    );
