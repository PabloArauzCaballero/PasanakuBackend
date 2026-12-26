import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:dio/dio.dart' show Options;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cliente.dart';
import 'cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import 'cu11_estado_del_segundo_factor.dart' show montoConDosDecimales;
import 'cu13_consultar_saldo.dart';
import 'operacion_a_confirmar.dart';
import 'operacion_en_duda.dart';
import 'operacion_sin_respuesta.dart';
import 'transferencia_igual.dart';

/// Lo que se va a transferir, antes de confirmarlo.
class Transferencia {
  Transferencia({
    required this.cuentaOrigenId,
    required String monto,
    required this.tipo,
    required this.valor,
    required this.concepto,
  }) : monto = montoConDosDecimales(monto) ?? monto;

  final String cuentaOrigenId;
  final String monto;
  final EntradaTransferenciaDestinoTipoEnum tipo;
  final String valor;
  final String concepto;

  String get formularioId => 'cu12-transferencia-$cuentaOrigenId';
  String get _contenido => '$monto|${tipo.name}|$valor|$concepto';

  EntradaTransferenciaDestino get destino =>
      EntradaTransferenciaDestino(tipo: tipo, valor: valor);
}

/// Quién recibe, como lo dice el servidor.
typedef DestinoDeTransferencia = ({
  String destinoDeConfirmacion,
  String destinatario,
});

/// Hoy las billeteras son en bolivianos.
final monedaDeTransferencia = ImporteMonedaEnum.BOB.value;

/// CU-12 · transferir saldo entre billeteras. El dinero no sale del sistema: cambia
/// de bolsillo. Igual exige clave de idempotencia (invariante 7): una transferencia
/// repetida por reintento de red no puede acreditar dos veces al destino.
///
/// Pide siempre segundo factor (decisión del usuario, 2026-12-25): primero [consultarDestino],
/// después el código ligado a [aConfirmar] y recién entonces [enviar] con la evidencia. El
/// cliente generado de esta rama todavía no trae esos campos: van a mano.
class TransferirSaldo extends AsyncNotifier<SalidaTransferencia?> {
  static const ruta = '/billetera/transferencias';

  @override
  Future<SalidaTransferencia?> build() async {
    ref.watch(generacionDeSesionProvider);
    _anotador = AnotadorDeOperacion(
      ref.watch(almacenDeOperacionEnDudaProvider),
    );
    ref.onDispose(_anotador.desistir);
    return null;
  }

  /// A quién le va a llegar. No mueve plata; un alias que no existe es `AP-CU12-02`.
  Future<DestinoDeTransferencia?> consultarDestino(Transferencia t) async {
    if (state.isLoading) return null;
    state = const AsyncLoading<SalidaTransferencia?>();
    try {
      final r = await ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '$ruta/destino',
            data: t.destino.toJson(),
          );
      final destino = (
        destinoDeConfirmacion: r.data!['destinoDeConfirmacion'] as String,
        destinatario: r.data!['destinatario'] as String,
      );
      if (!ref.mounted) return null;
      state = const AsyncData(null);
      return destino;
    } catch (e) {
      if (ref.mounted) {
        state = AsyncError(errorDeDominio(e), StackTrace.current);
      }
      return null;
    }
  }

  /// La operación que autoriza el código, con la misma clave con que se va a mandar.
  OperacionAConfirmar aConfirmar(
    Transferencia t,
    DestinoDeTransferencia destino,
  ) => OperacionAConfirmar(
    proposito: PropositoDeConfirmacion.transferencia,
    cuentaBilleteraId: t.cuentaOrigenId,
    instrumentoDestinoId: destino.destinoDeConfirmacion,
    monto: t.monto,
    moneda: monedaDeTransferencia,
    claveIdempotencia: _claveDe(t),
  );

  late AnotadorDeOperacion _anotador;

  /// Al pedir el código: si la app se cierra de golpe desde acá, al volver se comprueba.
  Future<void> anotar(Transferencia t) =>
      _anotador.anotar(_operacion(t, mandada: false));

  Future<void> desistir() => _anotador.desistir();

  OperacionEnDuda _operacion(Transferencia t, {required bool mandada}) =>
      OperacionEnDuda(
        ruta: ruta,
        cuerpo: EntradaTransferencia(
          cuentaOrigenId: t.cuentaOrigenId,
          destino: t.destino,
          monto: Importe(monto: t.monto, moneda: ImporteMonedaEnum.BOB),
          concepto: t.concepto,
        ).toJson(),
        clave: _claveDe(t),
        desde: ref.read(ahoraProvider)(),
        mandada: mandada,
        formularioId: t.formularioId,
        contenido: t._contenido,
      );

  String _claveDe(Transferencia t) => ref
      .read(idempotenciaProvider.notifier)
      .claveDe(t.formularioId, contenido: t._contenido);

  /// [esOtra]: el servidor avisó que hay una igual y la persona confirmó que esta es distinta. No se
  /// manda antes de ese aviso: un servidor que no conoce el campo rechazaría la transferencia.
  Future<void> enviar(
    Transferencia t, {
    required String evidenciaMfa,
    bool esOtra = false,
  }) async {
    if (state.isLoading) return;
    final yaEnDuda = state.error is ErrorEnDuda;
    state = const AsyncLoading<SalidaTransferencia?>();
    final dio = ref.read(dioProvider);
    // Se libera al salir de la pantalla: lo global se toma antes de esperar.
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final enDuda = _anotador;
    final o = _operacion(t, mandada: true);
    await enDuda.anotar(o);
    try {
      final r = await dio.post<Map<String, dynamic>>(
        ruta,
        data: {
          ...o.cuerpo,
          'evidenciaMfa': evidenciaMfa,
          if (esOtra) 'esOtro': true,
        },
        options: Options(headers: {'Idempotency-Key': o.clave}),
      );
      idempotencia.cerrar(t.formularioId);
      await enDuda.resuelta(o);
      if (!ref.mounted) return;
      state = AsyncData(SalidaTransferencia.fromJson(r.data!));
      ref
        ..invalidate(saldoProvider(t.cuentaOrigenId))
        ..invalidate(movimientosBilleteraProvider(t.cuentaOrigenId));
    } catch (e) {
      idempotencia.trasElFallo(t.formularioId, e);
      // Si con esta clave ya se hubiera hecho, habría contestado esa: el aviso resuelve la duda.
      final error =
          TransferenciaIgual.desde(e) ??
          errorDeOperacion(e, yaEnDuda: yaEnDuda);
      if (error is! ErrorEnDuda) await enDuda.resuelta(o);
      if (!ref.mounted) return;
      state = AsyncError(error, StackTrace.current);
    }
  }
}

/// Se libera al salir de la pantalla: la próxima transferencia empieza sin el resultado anterior.
final transferirSaldoProvider =
    AsyncNotifierProvider.autoDispose<TransferirSaldo, SalidaTransferencia?>(
      TransferirSaldo.new,
    );
