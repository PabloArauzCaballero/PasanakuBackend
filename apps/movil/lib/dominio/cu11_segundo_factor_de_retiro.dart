import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart'
    as identidad;
import 'package:dio/dio.dart' show Options;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import '../dominio/errores.dart';
import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cu11_estado_del_segundo_factor.dart';
import 'cu11_intento_del_segundo_factor.dart';
import 'cu11_retirar_saldo.dart';
import 'operacion_a_confirmar.dart';
export 'cu11_estado_del_segundo_factor.dart';

/// CU-11 · el segundo factor de un retiro (dec11 lote8).
/// `nucleo-financiero` no acepta el código: acepta la **evidencia** que firma `identidad`, ligada a ESTE
/// retiro (cuenta, destino, monto, moneda y la misma `Idempotency-Key`). Es el camino del pacto
/// `contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json`: abrir el desafío con
/// la `ligadura`, presentar el código, y recién entonces pedir el retiro con `evidenciaMfa`.
///
/// El código y la evidencia viven solo en memoria: nunca a un log, a una URL ni al disco (90.2).
class SegundoFactorDeRetiro extends Notifier<EstadoDelSegundoFactor>
    with IntentoDelSegundoFactor {
  static String formularioDelDesafio(String cuentaId) =>
      'cu11-desafio-$cuentaId';

  @override
  EstadoDelSegundoFactor build() {
    ref.watch(generacionDeSesionProvider);
    empezarDeNuevo();
    return const EstadoDelSegundoFactor();
  }

  identidad.DefaultApi get _api => identidad.DefaultApi(ref.read(dioProvider));

  /// Lo que cambia si se confirma otra operación (`SegundoFactorDePago`, `SegundoFactorDeOperacion`).
  PropositoDeConfirmacion get proposito => PropositoDeConfirmacion.retiro;
  String get moneda => 'BOB';
  String formularioDeEsteDesafio(String cuentaId) =>
      formularioDelDesafio(cuentaId);
  String claveDeLaOperacion(String cuentaId, String contenido) => ref
      .read(idempotenciaProvider.notifier)
      .claveDe(RetirarSaldo.formularioId(cuentaId), contenido: contenido);

  /// Abre el desafío ligado a esta operación, con la misma clave con que se va a enviar.
  Future<void> abrir({
    required String cuentaId,
    required String monto,
    required String instrumentoDestinoId,
  }) async {
    if (state.fase == FaseDelSegundoFactor.abriendo ||
        state.fase == FaseDelSegundoFactor.verificando) {
      return;
    }
    final exacto = montoConDosDecimales(monto);
    if (exacto == null) return;
    final contenido = RetirarSaldo.contenidoDe(exacto, instrumentoDestinoId);
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    // Un desafío usado no se reusa. Si solo falló la red, se conserva su clave.
    if (state.desafioId != null) {
      idempotencia.cerrar(formularioDeEsteDesafio(cuentaId));
    }
    state = const EstadoDelSegundoFactor(fase: FaseDelSegundoFactor.abriendo);
    final turno = empezarDeNuevo(formularioDeEsteDesafio(cuentaId));
    final clave = claveDeLaOperacion(cuentaId, contenido);
    final claveDelDesafio = idempotencia.claveDe(
      formularioDeEsteDesafio(cuentaId),
      contenido: contenido,
    );
    try {
      // A mano: el cliente generado de esta rama no trae los propósitos de identidad 2.7.0.
      final r = await ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/sesiones/desafios',
            options: Options(headers: {'Idempotency-Key': claveDelDesafio}),
            data: {
              'proposito': proposito.codigo,
              'ligadura': {
                'cuentaBilleteraId': cuentaId,
                'instrumentoDestinoId': instrumentoDestinoId,
                'monto': exacto,
                'moneda': moneda,
                'claveIdempotencia': clave,
              },
            },
          );
      if (!ref.mounted || esDeOtroIntento(turno)) return;
      final d = r.data!;
      state = EstadoDelSegundoFactor(
        fase: FaseDelSegundoFactor.esperandoCodigo,
        desafioId: d['desafioId'] as String,
        vence: DateTime.parse(d['expiraEn'] as String),
        tipoDeFactor: d['tipoDeFactor'] as String?,
        ligadura: contenido,
      );
    } catch (e) {
      if (esDeOtroIntento(turno)) return;
      final error = errorDeDominio(e);
      idempotencia.trasElDesafio(formularioDeEsteDesafio(cuentaId), e);
      if (!ref.mounted) return;
      state = EstadoDelSegundoFactor(
        falla: fallaDelSegundoFactor(error),
        habilitadoDesde: habilitadoDesdeDe(e),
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
      return;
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
    final turno = vigente;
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
      if (esDeOtroIntento(turno)) return;
      // El desafío quedó consumido: un desafío nuevo lleva otra clave.
      idempotencia.cerrar(formularioDeEsteDesafio(cuentaId));
      if (!ref.mounted) return;
      state = EstadoDelSegundoFactor(
        fase: FaseDelSegundoFactor.verificado,
        desafioId: id,
        vence: r.data!.expiraEn,
        tipoDeFactor: antes.tipoDeFactor,
        evidencia: r.data!.evidencia,
        ligadura: antes.ligadura,
      );
    } catch (e) {
      if (esDeOtroIntento(turno)) return;
      final error = errorDeDominio(e);
      idempotencia.trasElDesafio(formularioDeEsteDesafio(cuentaId), e);
      if (!ref.mounted) return;
      state = antes.conFalla(
        fallaDelSegundoFactor(error),
        error: error,
        fase: error is ErrorDeRed
            ? FaseDelSegundoFactor.esperandoCodigo
            : FaseDelSegundoFactor.reposo,
      );
    }
  }

  /// La evidencia ya se usó (o el servidor la rechazó): no sirve para otro intento.
  void descartarEvidencia() {
    if (!ref.mounted || state.evidencia == null) return;
    soltar();
  }

  /// Cambió el monto o el destino, o se salió de la pantalla: el desafío no sirve para otro retiro.
  void reiniciar() {
    if (ref.mounted) soltar();
  }

  /// Cambió lo que se va a retirar: el desafío o la evidencia de OTRO retiro se descartan.
  void siCambioElRetiro({required String? monto, required String destino}) {
    final ligada = state.ligadura;
    if (ligada == null) return;
    final exacto = monto == null ? null : montoConDosDecimales(monto);
    if (exacto == null || RetirarSaldo.contenidoDe(exacto, destino) != ligada) {
      soltar();
    }
  }
}

final segundoFactorDeRetiroProvider =
    NotifierProvider<SegundoFactorDeRetiro, EstadoDelSegundoFactor>(
      SegundoFactorDeRetiro.new,
    );
