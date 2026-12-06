import 'package:flutter/material.dart';

import '../../tokens/tokens.dart';

/// El botón del micrófono: se ve como `BotonIcono` pero **sin tooltip**, porque el
/// tooltip se queda con el gesto de mantener apretado y la grabación nunca empezaría.
/// El nombre lo dice la semántica, que además ofrece tocar como alternativa.
class BotonDeMicrofono extends StatelessWidget {
  const BotonDeMicrofono({
    super.key,
    required this.icono,
    required this.etiqueta,
    required this.onPressed,
  });

  final IconData icono;
  final String etiqueta;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Semantics(
      button: true,
      enabled: onPressed != null,
      label: etiqueta,
      onTap: onPressed,
      excludeSemantics: true,
      child: IconButton(
        onPressed: onPressed,
        icon: Icon(icono, size: Espacio.s5 - Espacio.s1 / 2),
        color: t.text,
        disabledColor: t.text3,
        style: IconButton.styleFrom(
          backgroundColor: t.surface,
          shape: CircleBorder(
            side: Theme.of(context).brightness == Brightness.dark
                ? BorderSide(color: t.border, width: Borde.fino)
                : BorderSide.none,
          ),
          shadowColor: t.sombra1.color,
          elevation: 1,
        ),
        constraints: const BoxConstraints.tightFor(
          width: Tactil.minimo,
          height: Tactil.minimo,
        ),
      ),
    );
  }
}
