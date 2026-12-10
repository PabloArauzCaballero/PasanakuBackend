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
import 'avisos_del_segundo_factor.dart';
import 'textos_del_retiro.dart';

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

  int _segundosParaReenviar() {
    final falta = widget.esperaParaReenviar - widget.ahora().difference(_visto);
    return falta.isNegative ? 0 : (falta.inMilliseconds / 1000).ceil();
  }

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
    final aviso = falla == null ? null : avisoDeLaFalla(falla);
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
            TextosRetiro.tituloSegundoFactor,
            style: Tipo.titulo3.copyWith(color: t.text),
          ),
        ),
        const SizedBox(height: Espacio.s2),
        if (abriendo) const FilaPreparandoElCodigo(),
        if (conCodigo) ...[
          Text(
            explicacionDelCodigo(e),
            style: Tipo.cuerpo.copyWith(color: t.text2),
          ),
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
                  ? TextosRetiro.codigoVencido
                  : TextosRetiro.venceEn(e.segundosParaVencer(widget.ahora())),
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
                    child: const Text(TextosRetiro.activarSegundoFactor),
                  )
                : null,
          ),
        ],
        const SizedBox(height: Espacio.s4),
        if (conCodigo && !vencido)
          Boton(
            texto: verificando
                ? TextosRetiro.verificandoElCodigo
                : TextosRetiro.confirmarYRetirar,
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
            texto: TextosRetiro.pedirOtroCodigo,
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
                    ? TextosRetiro.reenviarEn(espera)
                    : TextosRetiro.reenviarCodigo,
              ),
            ),
          ),
        ],
        if (!abriendo)
          Center(
            child: TextButton(
              onPressed: verificando ? null : widget.alCambiarElRetiro,
              child: const Text(TextosRetiro.cambiarMontoOCuenta),
            ),
          ),
      ],
    );
  }
}
