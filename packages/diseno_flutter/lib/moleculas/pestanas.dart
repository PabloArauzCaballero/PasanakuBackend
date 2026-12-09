import 'package:flutter/material.dart';

import '../atomos/hundido_al_tocar.dart';
import '../atomos/movimiento.dart';
import '../tokens/tokens.dart';

/// Pestañas de contenido en una **píldora segmentada** (ADR-053): el fondo es una
/// cápsula suave y la pestaña activa es otra cápsula, elevada, que cambia con un
/// fundido corto (sin movimiento con «reducir movimiento»).
class Pestanas extends StatelessWidget {
  const Pestanas({
    super.key,
    required this.titulos,
    required this.actual,
    required this.onChanged,
  });
  final List<String> titulos;
  final int actual;
  final ValueChanged<int> onChanged;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: t.surface2,
        borderRadius: BorderRadius.circular(Radios.pill),
      ),
      child: Padding(
        padding: const EdgeInsets.all(Espacio.s1),
        child: Row(
          children: [
            for (var i = 0; i < titulos.length; i += 1)
              Expanded(
                child: Semantics(
                  button: true,
                  selected: i == actual,
                  label: titulos[i],
                  child: HundidoAlTocar(
                    child: InkWell(
                      onTap: () => onChanged(i),
                      borderRadius: BorderRadius.circular(Radios.pill),
                      child: AnimatedContainer(
                        duration: duracion(context, Movimiento.cambioDeEstado),
                        curve: Movimiento.llega,
                        height: Tactil.minimo - Espacio.s2,
                        alignment: Alignment.center,
                        decoration: BoxDecoration(
                          color: i == actual ? t.surface : Colors.transparent,
                          borderRadius: BorderRadius.circular(Radios.pill),
                          boxShadow: i == actual ? Elevacion.fila(t) : null,
                        ),
                        child: Text(
                          titulos[i],
                          style: texto.labelLarge?.copyWith(
                            color: i == actual ? t.text : t.text2,
                            fontWeight: i == actual
                                ? FontWeight.w700
                                : FontWeight.w500,
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
