import 'package:flutter/material.dart';

import '../../tokens/tokens.dart';

/// Una reacción que se puede elegir: el emoji y el nombre que dice el lector.
class OpcionDeReaccion {
  const OpcionDeReaccion({
    required this.emoji,
    required this.nombre,
    this.elegida = false,
  });
  final String emoji;
  final String nombre;
  final bool elegida;
}

/// La fila de reacciones de la hoja de acciones de un mensaje. Cada opción mide
/// 48 dp y se anuncia por su nombre («Me gusta»), con «elegida» si ya es la tuya.
/// Tocar la elegida la quita: quien la usa decide eso con [onElegir].
class SelectorDeReacciones extends StatelessWidget {
  const SelectorDeReacciones({
    super.key,
    required this.opciones,
    required this.onElegir,
  });

  final List<OpcionDeReaccion> opciones;
  final ValueChanged<int> onElegir;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final estilo = Theme.of(context).textTheme.headlineSmall;
    return Wrap(
      alignment: WrapAlignment.center,
      spacing: Espacio.s1,
      children: [
        for (var i = 0; i < opciones.length; i++)
          Semantics(
            button: true,
            selected: opciones[i].elegida,
            label: opciones[i].nombre,
            // Con excludeSemantics la acción del InkResponse se pierde: el lector
            // necesita su propio onTap para poder elegir.
            onTap: () => onElegir(i),
            excludeSemantics: true,
            child: Tooltip(
              message: opciones[i].nombre,
              child: InkResponse(
                onTap: () => onElegir(i),
                radius: Espacio.s6,
                child: Container(
                  width: Espacio.s7,
                  height: Espacio.s7,
                  alignment: Alignment.center,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: opciones[i].elegida ? t.brandBg : null,
                    border: opciones[i].elegida
                        ? Border.all(color: t.brand, width: Borde.desfase)
                        : null,
                  ),
                  child: Text(opciones[i].emoji, style: estilo),
                ),
              ),
            ),
          ),
      ],
    );
  }
}
