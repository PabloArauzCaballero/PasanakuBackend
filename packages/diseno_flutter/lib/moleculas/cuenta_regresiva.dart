import 'dart:async';

import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';
import '../atomos/texto_grande.dart';
import '../tokens/tokens.dart';

/// Cuenta regresiva hasta [vence] (p. ej. el vencimiento de un QR de cobro).
///
/// - **Lectores de pantalla:** el texto que cambia cada segundo queda fuera del árbol semántico;
///   solo se anuncia una región viva con granularidad de minuto (y «menos de un minuto» /
///   «venció»), para no leer cada segundo.
/// - **Movimiento reducido** (`MediaQuery.disableAnimations`): sin cifra que cambie cada
///   segundo; se muestra «Faltan N min» y se refresca por minuto.
/// - [ahora] se inyecta para que la prueba y el golden sean deterministas.
/// - [alVencer] se llama una sola vez al llegar a cero.
class CuentaRegresiva extends StatefulWidget {
  const CuentaRegresiva({
    super.key,
    required this.vence,
    required this.etiqueta,
    this.ahora = DateTime.now,
    this.alVencer,
  });

  final DateTime vence;
  final String etiqueta;
  final DateTime Function() ahora;
  final VoidCallback? alVencer;

  /// «04:32» para la cifra visible.
  static String reloj(Duration resto) {
    final s = resto.inSeconds.clamp(0, 359999);
    final m = (s ~/ 60).toString().padLeft(2, '0');
    return '$m:${(s % 60).toString().padLeft(2, '0')}';
  }

  /// Lo que se lee en voz alta: minuto a minuto, nunca segundo a segundo.
  static String anuncio(Duration resto) {
    if (resto <= Duration.zero) return 'El código venció';
    final min = (resto.inSeconds + 59) ~/ 60;
    if (resto.inSeconds < 60) return 'Quedan menos de un minuto';
    return min == 1 ? 'Queda 1 minuto' : 'Quedan $min minutos';
  }

  /// La versión sin cifra que cambia: «Faltan 5 min».
  static String aproximado(Duration resto) {
    if (resto <= Duration.zero) return 'Venció';
    final min = (resto.inSeconds + 59) ~/ 60;
    return resto.inSeconds < 60
        ? 'Falta menos de 1 min'
        : (min == 1 ? 'Falta 1 min' : 'Faltan $min min');
  }

  @override
  State<CuentaRegresiva> createState() => _CuentaRegresivaState();
}

class _CuentaRegresivaState extends State<CuentaRegresiva> {
  Timer? _timer;
  late Duration _resto;
  bool _aviso = false;

  @override
  void initState() {
    super.initState();
    _resto = widget.vence.difference(widget.ahora());
    _programar();
  }

  void _programar() {
    _timer?.cancel();
    if (_resto <= Duration.zero) {
      _avisarVencida();
      return;
    }
    _timer = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      setState(() => _resto = widget.vence.difference(widget.ahora()));
      if (_resto <= Duration.zero) {
        _timer?.cancel();
        _avisarVencida();
      }
    });
  }

  void _avisarVencida() {
    if (_aviso) return;
    _aviso = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) widget.alVencer?.call();
    });
  }

  @override
  void didUpdateWidget(CuentaRegresiva anterior) {
    super.didUpdateWidget(anterior);
    if (anterior.vence != widget.vence) {
      _aviso = false;
      _resto = widget.vence.difference(widget.ahora());
      _programar();
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final reducido = MediaQuery.of(context).disableAnimations;
    final vencida = _resto <= Duration.zero;
    final visible = vencida
        ? 'Venció'
        : reducido
        ? CuentaRegresiva.aproximado(_resto)
        : CuentaRegresiva.reloj(_resto);
    final color = vencida ? t.errTexto : t.text;
    final etiqueta = Text(
      widget.etiqueta,
      style: Tipo.cuerpoChico.copyWith(color: t.text2),
    );
    // Lo que cambia cada segundo no se lee; lo lee la región viva de abajo.
    final tiempo = ExcludeSemantics(
      child: Text(
        visible,
        style: Tipo.cuerpoFuerte.copyWith(
          color: color,
          fontFeatures: const [FontFeature.tabularFigures()],
        ),
      ),
    );
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(IconosDeMarca.enEspera, size: Espacio.s5, color: t.text2),
        const SizedBox(width: Espacio.s2),
        // Con letra grande el tiempo va abajo: al lado, la etiqueta se partía por la palabra.
        if (esTextoGrande(context))
          Flexible(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [etiqueta, tiempo],
            ),
          )
        else ...[
          Flexible(child: etiqueta),
          const SizedBox(width: Espacio.s2),
          tiempo,
        ],
        Semantics(
          liveRegion: true,
          label: '${widget.etiqueta}: ${CuentaRegresiva.anuncio(_resto)}',
          child: const SizedBox.shrink(),
        ),
      ],
    );
  }
}
