import 'dart:async';

import 'package:flutter/material.dart';

import '../moviles/alcance_haptica.dart';
import '../tokens/tokens.dart';
import 'fila_de_control.dart';

/// Interruptor: activo en `ok` (es un estado, no una acción). Sin `ListTile` de fábrica.
class Interruptor extends StatelessWidget {
  const Interruptor({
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
      controlAlFinal: true,
      semantica: (hijo) => Semantics(
        container: true,
        toggled: valor,
        enabled: alternar != null,
        label: detalle == null ? etiqueta : '$etiqueta. $detalle',
        onTap: alternar,
        child: hijo,
      ),
      control: IgnorePointer(
        child: Switch(
          value: valor,
          onChanged: alternar == null ? null : (_) {},
          activeTrackColor: t.ok,
        ),
      ),
    );
  }
}
