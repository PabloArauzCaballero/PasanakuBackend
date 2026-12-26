part of 'pantalla_transferir.dart';

/// Lo que la persona cargó y el camino hasta mandarlo: a quién le llega, si ya salió una igual, el
/// resumen y el código.
mixin _FlujoDeTransferir on ConsumerState<PantallaTransferir> {
  String? _monto;
  String _destino = '', _concepto = '';
  var _tipo = EntradaTransferenciaDestinoTipoEnum.ALIAS;

  String? get _motivo => TextosBilletera.motivoTransferencia(
    hayMonto: _monto != null,
    hayDestino: _destino.isNotEmpty,
    hayConcepto: _concepto.isNotEmpty,
  );

  /// La última que se mandó, con su evidencia: si quedó en duda se comprueba ESA, no otra.
  ({Transferencia que, String evidencia, String destinatario})? _enviada;

  /// Hasta cuándo la persona ya vio lo que salió igual, y dijo que esta es otra.
  DateTime? _vioHasta;

  /// A quién le llega (lo dice el servidor), si ya salió uno igual, el resumen (H6.S1.M4) y el
  /// código. Cerrar cualquiera de las hojas no envía nada.
  Future<void> _confirmarYEnviar() async {
    _enviada = _vioHasta = null;
    final notifier = ref.read(transferirSaldoProvider.notifier);
    final que = Transferencia(
      cuentaOrigenId: widget.cuentaOrigenId,
      monto: _monto!,
      tipo: _tipo,
      valor: _destino.trim(),
      concepto: _concepto,
    );
    final destino = await notifier.consultarDestino(que);
    if (destino == null || !mounted) return;
    final sigue = await esOtroPago(
      context,
      ref,
      cuentaId: que.cuentaOrigenId,
      monto: que.monto,
      moneda: monedaDeTransferencia,
      alConfirmarQueEsOtro: (miradoEn) => _vioHasta = miradoEn,
    );
    if (!sigue || !mounted) return;
    final confirmo = await confirmarTransferencia(
      context,
      monto: que.monto,
      destino: que.valor,
      concepto: que.concepto,
      tipo: que.tipo,
      destinatario: destino.destinatario,
    );
    if (!confirmo || !mounted) return;
    notifier.anotar(que).ignore();
    final evidencia = await confirmarOperacion(
      context,
      operacion: notifier.aConfirmar(que, destino),
      destinatario: '${que.valor} · ${destino.destinatario}',
      textos: TextosDeLoQueSeConfirma.transferencia,
    );
    if (evidencia == null) return notifier.desistir();
    if (!mounted) return;
    _enviada = (
      que: que,
      evidencia: evidencia,
      destinatario: destino.destinatario,
    );
    await _mandar();
  }

  /// La manda y, si el servidor avisa que ya salió una igual a esa persona, pregunta (condición
  /// 286). Una sola vez: no se repregunta por la que la persona acaba de ver.
  Future<void> _mandar() async {
    final (:que, :evidencia, :destinatario) = _enviada!;
    final notifier = ref.read(transferirSaldoProvider.notifier);
    await notifier.enviar(que, evidenciaMfa: evidencia);
    if (!mounted) return;
    final igual = ref.read(transferirSaldoProvider).error;
    if (igual is! TransferenciaIgual) return;
    final cuando = igual.ejecutadaEn;
    final vio = _vioHasta;
    final esOtra =
        (vio != null && cuando != null && !cuando.isAfter(vio)) ||
        await esOtraTransferencia(
          context,
          monto: que.monto,
          moneda: monedaDeTransferencia,
          destinatario: '${que.valor} · $destinatario',
          hace: cuando == null
              ? null
              : ref.read(ahoraProvider)().difference(cuando),
        );
    if (!mounted) return;
    if (!esOtra) return ref.invalidate(transferirSaldoProvider);
    _vioHasta = cuando ?? vio;
    await notifier.enviar(que, evidenciaMfa: evidencia, esOtra: true);
  }
}
