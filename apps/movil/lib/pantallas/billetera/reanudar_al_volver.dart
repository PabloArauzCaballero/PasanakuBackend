import 'package:flutter/widgets.dart';

/// Avisa cuando la app vuelve del segundo plano, para retomar lo que se había pausado (p. ej.
/// el seguimiento de una orden de recarga que se pagó desde la app del banco).
class ReanudarAlVolver extends StatefulWidget {
  const ReanudarAlVolver({
    super.key,
    required this.alVolver,
    required this.child,
  });
  final VoidCallback alVolver;
  final Widget child;

  @override
  State<ReanudarAlVolver> createState() => _ReanudarAlVolverState();
}

class _ReanudarAlVolverState extends State<ReanudarAlVolver>
    with WidgetsBindingObserver {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState estado) {
    if (estado == AppLifecycleState.resumed) widget.alVolver();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
