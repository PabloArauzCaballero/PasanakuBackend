part of 'pantalla_retirar.dart';

/// Lo que la persona cargó y el paso del código: abrir el desafío, escucharlo y pedir el retiro con la evidencia.
mixin _FlujoDelRetiro on ConsumerState<PantallaRetirar> {
  String? _monto;

  /// Para llevar el panel del código a la vista cuando se abre: queda debajo del teclado de importe.
  final _panel = GlobalKey();
  String _instrumentoDestinoId = '';

  /// H6.S1.M3: con una cuenta conocida, el destino sale de ella; sin contrato de cuenta
  /// (`PuertoCuentaDeRetiro`) se sigue pidiendo el identificador.
  CuentaDeRetiro? _cuenta;

  String get _destino => _cuenta?.instrumentoId ?? _instrumentoDestinoId;

  bool get _cuentaUsable =>
      _cuenta == null || _cuenta!.estado == EstadoDeInstrumento.verificado;

  bool get _puedeEnviar =>
      _monto != null && _destino.isNotEmpty && _cuentaUsable;

  /// Lleva el panel del código a la vista. Con movimiento reducido no hay desplazamiento animado.
  void _mostrarElPanel() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final contexto = _panel.currentContext;
      if (!mounted || contexto == null) return;
      final reducido = MediaQuery.of(contexto).disableAnimations;
      Scrollable.ensureVisible(
        contexto,
        duration: reducido ? Duration.zero : const Duration(milliseconds: 200),
        curve: Curves.easeOut,
      );
    });
  }

  /// Abre el desafío ligado a lo que está en pantalla.
  Future<void> _pedirCodigo() => ref
      .read(segundoFactorDeRetiroProvider.notifier)
      .abrir(
        cuentaId: widget.cuentaId,
        monto: _monto!,
        instrumentoDestinoId: _destino,
      );

  /// Con la evidencia en mano se pide el retiro: la MISMA clave de idempotencia con que se ligó.
  void _enviarConEvidencia(String evidencia) => ref
      .read(retirarSaldoProvider.notifier)
      .enviar(
        cuentaId: widget.cuentaId,
        monto: _monto!,
        instrumentoDestinoId: _destino,
        evidenciaMfa: evidencia,
      );

  void _cambioElRetiro() => ref
      .read(segundoFactorDeRetiroProvider.notifier)
      .siCambioElRetiro(monto: _monto, destino: _destino);

  void _escucharElFactor() {
    ref.listen<EstadoDelSegundoFactor>(segundoFactorDeRetiroProvider, (
      anterior,
      actual,
    ) {
      if (actual.fase != anterior?.fase || actual.falla != anterior?.falla) {
        _mostrarElPanel();
      }
      // Verificado el código: se pide el retiro con la evidencia, una sola vez.
      if (actual.fase == FaseDelSegundoFactor.verificado &&
          anterior?.fase != FaseDelSegundoFactor.verificado &&
          actual.evidencia != null &&
          _monto != null) {
        _enviarConEvidencia(actual.evidencia!);
      }
    });
  }
}
