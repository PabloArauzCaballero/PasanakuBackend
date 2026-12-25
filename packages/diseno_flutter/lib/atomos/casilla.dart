import 'dart:async';

import 'package:flutter/material.dart';

import '../moviles/alcance_haptica.dart';
import '../tokens/tokens.dart';
import 'fila_de_control.dart';

/// Casilla con su etiqueta como una sola cosa tocable (48 dp), sin `ListTile` de fábrica.
class Casilla extends StatelessWidget {
  const Casilla({
    super.key,
    required this.etiqueta,
    required this.valor,
    required this.onChanged,
    this.detalle,
  });

  final String etiqueta;
  final String? detalle;
  final bool valor;
  final ValueChanged<bool>? onChanged;

  void _alternar(BuildContext context) {
    unawaited(AlcanceHaptica.maybeOf(context)?.seleccion());
    onChanged!(!valor);
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final alternar = onChanged == null ? null : () => _alternar(context);
    return FilaDeControl(
      etiqueta: etiqueta,
      detalle: detalle,
      onTap: alternar,
      semantica: (hijo) => Semantics(
        container: true,
        checked: valor,
        enabled: alternar != null,
        label: detalle == null ? etiqueta : '$etiqueta. $detalle',
        onTap: alternar,
        child: hijo,
      ),
      // La casilla pinta el estado; el toque lo recibe toda la fila.
      control: IgnorePointer(
        child: Checkbox(
          value: valor,
          onChanged: alternar == null ? null : (_) {},
          activeColor: t.verdeSolido,
          checkColor: t.sobreVerdeSolido,
          materialTapTargetSize: MaterialTapTargetSize.padded,
        ),
      ),
    );
  }
}
