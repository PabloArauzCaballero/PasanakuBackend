part of 'pantalla_retirar.dart';

/// Lo que la persona cargó y el paso del código: abrir el desafío, escucharlo y pedir el retiro con la evidencia.
mixin _FlujoDelRetiro on ConsumerState<PantallaRetirar> {
  String? _monto;

  /// Para llevar el panel del código a la vista cuando se abre: queda debajo del teclado de importe.
  final _panel = GlobalKey();

  /// La cuenta guardada, de la última lectura. El destino sale siempre de acá.
  CuentaDeRetiro? _cuenta;

  /// La cotización de ESTE monto a ESTA cuenta, o `null` si todavía no se pidió o ya no vale.
  CotizacionDeRetiro? _cotizada;

  String get _destino => _cuenta?.instrumentoId ?? '';

  CotizacionDeRetiro? _vigente(CotizacionDeRetiro? c) {
    final exacto = _monto == null ? null : montoConDosDecimales(_monto!);
    if (c == null || exacto == null) return null;
    return c.contenido == RetirarSaldo.contenidoDe(exacto, _destino) ? c : null;
  }

  String? _motivoDeBloqueo(
    AsyncValue<CuentaDeRetiro?> lectura,
    DateTime ahora,
  ) {
    final cuenta = lectura.value;
    if (cuenta == null) {
      return lectura.isLoading
          ? TextosDeRetiro.motivoLeyendoCuenta
          : lectura.hasError
          ? TextosDeRetiro.motivoSinLeer
          : TextosDeRetiro.motivoSinCuenta;
    }
    if (cuenta.estado != EstadoDeInstrumento.verificado) {
      return TextosDeRetiro.motivoSinVerificar;
    }
    if (cuenta.enEnfriamiento(ahora)) return TextosDeRetiro.motivoEnEspera;
    return _monto == null ? TextosDeRetiro.motivoSinMonto : null;
  }

  void _releerCuenta() => ref.invalidate(miCuentaDeCobroProvider);

  /// Registrar, ver o cambiar la cuenta. Esta pantalla queda debajo, así que al volver el monto
  /// sigue escrito; la cuenta se vuelve a leer porque pudo cambiar.
  Future<void> _irAMiCuenta() async {
    await context.push(rutaMiCuentaDeCobro);
    if (!mounted) return;
    _releerCuenta();
    await ref.read(cuentaDeRetiroProvider.future).then((_) {}, onError: (_) {});
    if (mounted) _cambioElRetiro();
  }

  Future<void> _cotizar() => ref
      .read(cotizarRetiroProvider.notifier)
      .cotizar(
        cuentaId: widget.cuentaId,
        monto: _monto!,
        instrumentoDestinoId: _destino,
      );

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

  /// Antes del código: ¿ya hay un retiro igual hace minutos? (la app pudo cerrarse de golpe).
  Future<void> _confirmar() async {
    final monto = _monto!;
    final sigue = await esOtroPago(
      context,
      ref,
      cuentaId: widget.cuentaId,
      monto: monto,
      moneda: 'BOB',
      acto: ActoQueMuevePlata.retiro,
    );
    if (sigue && mounted && _monto == monto) await _pedirCodigo();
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
        cotizacionId: _cotizada?.cotizacionId,
      );

  void _cambioElRetiro() => ref
      .read(segundoFactorDeRetiroProvider.notifier)
      .siCambioElRetiro(
        monto: _monto,
        destino: ref.read(cuentaDeRetiroProvider).value?.instrumentoId ?? '',
      );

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

  /// La evidencia ya se verificó pero el retiro no confirmó (timeout o 5xx): se reintenta con la
  /// MISMA evidencia y la MISMA clave, sin pedir otro código.
  Widget _reintentar(AsyncValue<Object?> envio, String? evidencia) => Boton(
    texto: TextosSegundoFactorDeRetiro.reintentarRetiro,
    variante: BotonVariante.primario,
    expandido: true,
    cargando: envio.isLoading,
    motivoDeBloqueo: envio.isLoading
        ? null
        : TextosSegundoFactorDeRetiro.reintentarRetiroDetalle,
    onPressed: envio.hasError && evidencia != null
        ? () => _enviarConEvidencia(evidencia)
        : null,
  );

  /// Primero ver cuánto llega; recién con eso a la vista, confirmar.
  Widget _continuar(
    AsyncValue<CuentaDeRetiro?> cuenta,
    bool cotizando,
    DateTime ahora,
  ) {
    final motivo = _motivoDeBloqueo(cuenta, ahora);
    final boton = Boton(
      texto: _cotizada == null
          ? TextosDeRetiro.verCuantoRecibis
          : TextosBilletera.enviarConMfa,
      variante: BotonVariante.primario,
      expandido: true,
      cargando: cotizando || ref.watch(buscadorDePagoIgualProvider),
      motivoDeBloqueo: motivo,
      onPressed: motivo != null
          ? null
          : _cotizada == null
          ? _cotizar
          : _confirmar,
    );
    if (_cotizada == null) return boton;
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _loQueSeAutoriza(),
        const SizedBox(height: Espacio.s2),
        boton,
      ],
    );
  }

  /// Cuánto llega y a qué cuenta, al lado de lo que lo autoriza: el botón y el código (vinculación
  /// dinámica: quien paga ve importe y destino en cada paso).
  Widget _loQueSeAutoriza() {
    final neto = _cotizada?.cotizacion.neto;
    final cuenta = _cuenta;
    if (neto == null || cuenta == null) return const SizedBox.shrink();
    return Text(
      TextosDeRetiro.recibisEn(
        formatearMonto(monto: neto.monto, moneda: neto.moneda.value),
        '${cuenta.entidadFinanciera} ${cuenta.enmascarado}'.trim(),
      ),
      textAlign: TextAlign.center,
      style: Tipo.cuerpoFuerte.copyWith(color: Tokens.of(context).text),
    );
  }
}
