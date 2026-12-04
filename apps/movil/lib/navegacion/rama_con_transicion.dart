import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:flutter/material.dart';

/// Funde y empuja apenas la rama que entra.
///
/// **Una sola copia del shell, siempre.** Un `AnimatedSwitcher` mantiene vivo al hijo
/// que sale mientras entra el nuevo, y el shell de `go_router` lleva un `GlobalKey`:
/// dos copias a la vez son la misma clave dos veces, y Flutter responde truncando
/// parte del árbol —una pantalla en blanco al cambiar de pestaña—. Acá el widget es
/// uno solo; lo que se anima es cómo aparece, no cuántos hay.
class RamaConTransicion extends StatefulWidget {
  const RamaConTransicion({
    super.key,
    required this.indice,
    required this.child,
  });

  final int indice;
  final Widget child;

  @override
  State<RamaConTransicion> createState() => _RamaConTransicionState();
}

class _RamaConTransicionState extends State<RamaConTransicion>
    with SingleTickerProviderStateMixin {
  late final AnimationController _control = AnimationController(
    vsync: this,
    duration: Movimiento.entrada,
    value: 1,
  );

  @override
  void didUpdateWidget(RamaConTransicion anterior) {
    super.didUpdateWidget(anterior);
    if (anterior.indice == widget.indice) return;
    if (reducirMovimiento(context)) {
      _control.value = 1;
      return;
    }
    _control.forward(from: 0);
  }

  @override
  void dispose() {
    _control.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final curva = CurvedAnimation(parent: _control, curve: Movimiento.llega);
    return FadeTransition(
      opacity: curva,
      child: SlideTransition(
        position: Tween(
          begin: const Offset(0, 0.015),
          end: Offset.zero,
        ).animate(curva),
        child: widget.child,
      ),
    );
  }
}
