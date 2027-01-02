import 'dart:async';

import 'package:flutter/widgets.dart';

/// Llama a [alVencer] cuando pasa [hasta]; si ya pasó, apenas se pinta.
class AlVencer extends StatefulWidget {
  const AlVencer({
    required this.hasta,
    required this.alVencer,
    required this.child,
    super.key,
  });

  final DateTime? hasta;
  final VoidCallback alVencer;
  final Widget child;

  @override
  State<AlVencer> createState() => _AlVencerState();
}

class _AlVencerState extends State<AlVencer> {
  Timer? _reloj;

  @override
  void initState() {
    super.initState();
    final hasta = widget.hasta;
    if (hasta == null) return;
    final falta = hasta.difference(DateTime.now());
    _reloj = Timer(falta.isNegative ? Duration.zero : falta, widget.alVencer);
  }

  @override
  void dispose() {
    _reloj?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
