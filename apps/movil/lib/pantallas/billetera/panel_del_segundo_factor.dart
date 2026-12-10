import 'dart:async';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu11_segundo_factor_de_retiro.dart';
import 'textos.dart';

/// El paso del código del retiro (presentacional): dice de dónde sale el código, cuánto falta para que venza,
/// permite reenviarlo cuando es un mensaje y explica cada rechazo con una salida. No llama a nada: la pantalla le
/// pasa el estado y recibe lo que la persona hace. El código nunca se guarda ni se imprime.
class PanelDelSegundoFactor extends StatefulWidget {
  const PanelDelSegundoFactor({
    super.key,
    required this.estado,
    required this.ahora,
    required this.alConfirmar,
    required this.alPedirOtroCodigo,
    required this.alCambiarElRetiro,
    required this.alActivarElFactor,
    this.esperaParaReenviar = const Duration(seconds: 30),
  });

  final EstadoDelSegundoFactor estado;
  final DateTime Function() ahora;
  final ValueChanged<String> alConfirmar;
  final VoidCallback alPedirOtroCodigo;
  final VoidCallback alCambiarElRetiro;
  final VoidCallback alActivarElFactor;
  final Duration esperaParaReenviar;

  @override
  State<PanelDelSegundoFactor> createState() => _PanelDelSegundoFactorState();
}

class _PanelDelSegundoFactorState extends State<PanelDelSegundoFactor> {
  String _codigo = '';
  Timer? _reloj;
  late DateTime _visto = widget.ahora();
  String? _desafioVisto;

  @override
  void initState() {
    super.initState();
    _desafioVisto = widget.estado.desafioId;
    // Un tic por segundo para el vencimiento y la espera del reenvío; se apaga al salir.
    _reloj = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() {});
    });
  }

  @override
  void didUpdateWidget(PanelDelSegundoFactor anterior) {
    super.didUpdateWidget(anterior);
    if (widget.estado.desafioId != _desafioVisto) {
      _desafioVisto = widget.estado.desafioId;
      _visto = widget.ahora();
      _codigo = '';
    }
  }

  @override
  void dispose() {
    _reloj?.cancel();
    super.dispose();
  }

  int _segundosParaVencer() {
    final vence = widget.estado.vence;
    if (vence == null) return 0;
    final s = vence.difference(widget.ahora()).inSeconds;
    return s < 0 ? 0 : s;
  }

  int _segundosParaReenviar() {
    final falta = widget.esperaParaReenviar - widget.ahora().difference(_visto);
    return falta.isNegative ? 0 : (falta.inMilliseconds / 1000).ceil();
  }

  String get _explicacion {
    final e = widget.estado;
    if (e.esTotp) return TextosBilletera.explicacionCodigoApp;
    if (e.sePuedeReenviar) return TextosBilletera.explicacionCodigoMensaje;
    return TextosBilletera.explicacionCodigoGenerica;
  }

  ({String titulo, String detalle})? _aviso(FallaDelSegundoFactor f) =>
      switch (f) {
        FallaDelSegundoFactor.codigoIncorrecto => (
          titulo: TextosBilletera.tituloCodigoIncorrecto,
          detalle: TextosBilletera.detalleCodigoIncorrecto,
        ),
        FallaDelSegundoFactor.vencido => (
          titulo: TextosBilletera.tituloCodigoAgotado,
          detalle: TextosBilletera.codigoVencido,
        ),
        FallaDelSegundoFactor.agotado => (
          titulo: TextosBilletera.tituloCodigoAgotado,
          detalle: TextosBilletera.detalleCodigoAgotado,
        ),
        FallaDelSegundoFactor.demasiadosIntentos => (
          titulo: TextosBilletera.tituloDemasiadosIntentos,
          detalle: TextosBilletera.detalleDemasiadosIntentos,
        ),
        FallaDelSegundoFactor.sinConexion => (
          titulo: TextosBilletera.tituloSinConexionCodigo,
          detalle: TextosBilletera.detalleSinConexionCodigo,
        ),
        FallaDelSegundoFactor.sinFactorInscripto => (
          titulo: TextosBilletera.tituloSinFactor,
          detalle: TextosBilletera.detalleSinFactor,
        ),
        FallaDelSegundoFactor.enEnfriamiento => (
          titulo: TextosBilletera.tituloFactorEnEspera,
          detalle: TextosBilletera.detalleFactorEnEspera,
        ),
        FallaDelSegundoFactor.otra => (
          titulo: TextosBilletera.tituloNoSePudoConfirmar,
          detalle: TextosBilletera.detalleNoSePudoConfirmar,
        ),
      };

  @override
  Widget build(BuildContext context) {
    final e = widget.estado;
    final t = Tokens.of(context);
    final abriendo = e.fase == FaseDelSegundoFactor.abriendo;
    final verificando = e.fase == FaseDelSegundoFactor.verificando;
    final conCodigo =
        e.fase == FaseDelSegundoFactor.esperandoCodigo || verificando;
    final vencido = conCodigo && e.vencidoA(widget.ahora());
    final falla = e.falla ?? (vencido ? FallaDelSegundoFactor.vencido : null);
    final aviso = falla == null ? null : _aviso(falla);
    final sinSalidaPorCodigo =
        falla == FallaDelSegundoFactor.sinFactorInscripto ||
        falla == FallaDelSegundoFactor.enEnfriamiento ||
        falla == FallaDelSegundoFactor.demasiadosIntentos;
    final puedeEscribir = conCodigo && !vencido;
    final espera = _segundosParaReenviar();

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          header: true,
          child: Text(
            TextosBilletera.tituloSegundoFactor,
            style: Tipo.titulo3.copyWith(color: t.text),
          ),
        ),
        const SizedBox(height: Espacio.s2),
        if (abriendo)
          Row(
            children: [
              const SizedBox(
                width: 20,
                height: 20,
                child: CircularProgressIndicator(strokeWidth: 2),
              ),
              const SizedBox(width: Espacio.s3),
              Expanded(
                child: Text(
                  TextosBilletera.abriendoSegundoFactor,
                  style: Tipo.cuerpo.copyWith(color: t.text2),
                ),
              ),
            ],
          ),
        if (conCodigo) ...[
          Text(_explicacion, style: Tipo.cuerpo.copyWith(color: t.text2)),
          const SizedBox(height: Espacio.s4),
          CampoOTP(
            key: ValueKey('otp-${e.desafioId}'),
            etiqueta: TextosBilletera.factorMfa,
            habilitado: puedeEscribir && !verificando,
            onCambio: (c) => setState(() => _codigo = c),
            onCompleto: (c) {
              _codigo = c;
              if (puedeEscribir && !verificando) widget.alConfirmar(c);
            },
          ),
          const SizedBox(height: Espacio.s2),
          // Vencimiento visible, también para lectores de pantalla.
          Semantics(
            container: true,
            child: Text(
              vencido
                  ? TextosBilletera.codigoVencido
                  : TextosBilletera.venceEn(_segundosParaVencer()),
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
          ),
        ],
        if (aviso != null) ...[
          const SizedBox(height: Espacio.s3),
          Alerta(
            titulo: aviso.titulo,
            detalle: aviso.detalle,
            tono: Tono.error,
            accion: falla == FallaDelSegundoFactor.sinFactorInscripto
                ? TextButton(
                    onPressed: widget.alActivarElFactor,
                    child: const Text(TextosBilletera.activarSegundoFactor),
                  )
                : null,
          ),
        ],
        const SizedBox(height: Espacio.s4),
        if (conCodigo && !vencido)
          Boton(
            texto: verificando
                ? TextosBilletera.verificandoElCodigo
                : TextosBilletera.confirmarYRetirar,
            variante: BotonVariante.primario,
            expandido: true,
            cargando: verificando,
            motivoDeBloqueo: _codigo.length == 6
                ? null
                : 'Escribí los 6 números del código.',
            onPressed: _codigo.length == 6 && !verificando
                ? () => widget.alConfirmar(_codigo)
                : null,
          )
        else if (!abriendo && !sinSalidaPorCodigo)
          Boton(
            texto: TextosBilletera.pedirOtroCodigo,
            variante: BotonVariante.primario,
            expandido: true,
            onPressed: widget.alPedirOtroCodigo,
          ),
        if (conCodigo && !vencido && e.sePuedeReenviar) ...[
          const SizedBox(height: Espacio.s2),
          Center(
            child: TextButton(
              onPressed: espera > 0 || verificando
                  ? null
                  : widget.alPedirOtroCodigo,
              child: Text(
                espera > 0
                    ? TextosBilletera.reenviarEn(espera)
                    : TextosBilletera.reenviarCodigo,
              ),
            ),
          ),
        ],
        if (!abriendo)
          Center(
            child: TextButton(
              onPressed: verificando ? null : widget.alCambiarElRetiro,
              child: const Text(TextosBilletera.cambiarMontoOCuenta),
            ),
          ),
      ],
    );
  }
}
