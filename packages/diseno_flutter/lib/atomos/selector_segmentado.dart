import 'dart:async';

import 'package:flutter/material.dart';

import '../moviles/alcance_haptica.dart';
import '../tokens/tokens.dart';
import 'hundido_al_tocar.dart';
import 'movimiento.dart';

/// Cambio entre vistas equivalentes (lista · calendario; QR · código). **El elegido
/// lleva relleno de marca**: no depende de que dos fondos difieran (D-12).
class SelectorSegmentado<T> extends StatelessWidget {
  const SelectorSegmentado({
    super.key,
    required this.opciones,
    required this.valor,
    required this.onChanged,
  });

  final Map<T, String> opciones;
  final T valor;
  final ValueChanged<T> onChanged;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    assert(opciones.isNotEmpty, 'SelectorSegmentado requiere opciones.');
    if (opciones.isEmpty) return const SizedBox.shrink();
    if (opciones.length == 1) {
      final unica = opciones.entries.single;
      return Semantics(
        container: true,
        label: unica.value,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: Espacio.s2),
          child: Text(
            unica.value,
            style: Theme.of(
              context,
            ).textTheme.bodyMedium?.copyWith(color: t.text2),
          ),
        ),
      );
    }
    final grande = MediaQuery.textScalerOf(context).scale(1) > 1.3;
    return Container(
      padding: const EdgeInsets.all(Espacio.s1),
      decoration: BoxDecoration(
        color: t.surface2,
        borderRadius: BorderRadius.circular(Radios.pill),
        border: Border.all(color: t.border, width: Borde.fino),
      ),
      // UX-M-14: con el texto agrandado (más de 1,3×) las opciones no entran lado a
      // lado («Transf…»): se apilan a lo ancho en vez de cortar la palabra.
      child: grande
          ? Column(
              children: [
                for (final e in opciones.entries)
                  SizedBox(
                    width: double.infinity,
                    child: _opcion(context, t, e),
                  ),
              ],
            )
          : Row(
              children: [
                for (final e in opciones.entries)
                  Expanded(child: _opcion(context, t, e)),
              ],
            ),
    );
  }

  Widget _opcion(BuildContext context, Tokens t, MapEntry<T, String> e) {
    final elegida = e.key == valor;
    final estilo = Theme.of(context).textTheme.labelLarge ?? Tipo.boton;
    return Semantics(
      button: true,
      selected: elegida,
      label: e.value,
      child: HundidoAlTocar(
        child: GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: () {
            if (!elegida) {
              unawaited(AlcanceHaptica.maybeOf(context)?.seleccion());
            }
            onChanged(e.key);
          },
          child: AnimatedContainer(
            duration: duracion(context, Movimiento.cambioDeEstado),
            curve: Movimiento.llega,
            height: Tactil.minimo,
            alignment: Alignment.center,
            decoration: BoxDecoration(
              color: elegida ? t.verdeSolido : Colors.transparent,
              borderRadius: BorderRadius.circular(Radios.pill),
              boxShadow: elegida ? [t.sombra1] : null,
            ),
            child: AnimatedDefaultTextStyle(
              duration: duracion(context, Movimiento.cambioDeEstado),
              curve: Movimiento.llega,
              style: estilo.copyWith(
                color: elegida ? t.sobreVerdeSolido : t.text2,
                fontWeight: FontWeight.w600,
              ),
              child: Text(
                e.value,
                textAlign: TextAlign.center,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
            ),
          ),
        ),
      ),
    );
  }
}
