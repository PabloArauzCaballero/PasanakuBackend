import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:flutter/material.dart';

/// Lleva [child] a la vista cuando aparece. Para lo que la persona tiene que leer antes del
/// próximo toque: con el teclado de importe en pantalla, el costo recién pedido quedaba abajo y
/// el botón ya decía «Confirmar». Con una `key` por contenido, uno nuevo vuelve a traerse.
class ALaVista extends StatefulWidget {
  const ALaVista({super.key, required this.child});
  final Widget child;

  @override
  State<ALaVista> createState() => _ALaVistaState();
}

class _ALaVistaState extends State<ALaVista> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      Scrollable.ensureVisible(
        context,
        alignment: 1,
        duration: duracion(context, Movimiento.entrada),
        curve: Movimiento.llega,
      );
    });
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
