import 'package:flutter/material.dart';

import 'iconos_de_marca.dart';

import '../atomos/campo.dart';
import '../tokens/tokens.dart';

/// Contraseña con el ojo, y medidor de fortaleza opcional (CU-09).
class CampoContrasena extends StatefulWidget {
  const CampoContrasena({
    super.key,
    required this.etiqueta,
    this.controlador,
    this.foco,
    this.ayuda,
    this.ejemplo,
    this.error,
    this.fortaleza,
    this.onChanged,
    this.queMuestraElOjo = 'contraseña',
  });

  final String etiqueta;
  final TextEditingController? controlador;
  final FocusNode? foco;

  /// La regla, en el campo y no en un párrafo aparte: una contraseña que se está
  /// eligiendo se escribe mirando el campo, no el texto de arriba.
  final String? ayuda;
  final String? ejemplo;
  final String? error;

  /// 0..1; `null` no muestra medidor.
  final double? fortaleza;
  final ValueChanged<String>? onChanged;

  /// Completa el nombre accesible del ojo («Mostrar …» / «Ocultar …»). Con dos
  /// campos de contraseña en la misma pantalla cada ojo necesita el suyo, o el
  /// lector de pantalla anuncia dos botones idénticos (REV-B, R-B-05).
  final String queMuestraElOjo;

  @override
  State<CampoContrasena> createState() => _CampoContrasenaState();
}

class _CampoContrasenaState extends State<CampoContrasena> {
  bool _visible = false;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Campo(
          etiqueta: widget.etiqueta,
          controlador: widget.controlador,
          foco: widget.foco,
          ayuda: widget.ayuda,
          ejemplo: widget.ejemplo,
          error: widget.error,
          oculto: !_visible,
          onChanged: widget.onChanged,
          sufijo: IconButton(
            tooltip: _visible
                ? 'Ocultar ${widget.queMuestraElOjo}'
                : 'Mostrar ${widget.queMuestraElOjo}',
            icon: Icon(
              _visible
                  ? IconosDeMarca.ocultarSaldo
                  : IconosDeMarca.mostrarSaldo,
            ),
            color: t.text3,
            onPressed: () => setState(() => _visible = !_visible),
          ),
        ),
        if (widget.fortaleza != null) ...[
          const SizedBox(height: Espacio.s2),
          Semantics(
            label: 'Fortaleza de la contraseña',
            value: '${(widget.fortaleza! * 100).round()} por ciento',
            child: LinearProgressIndicator(
              value: widget.fortaleza,
              minHeight: Espacio.s1,
              backgroundColor: t.surface2,
              color: widget.fortaleza! < 0.5
                  ? t.err
                  : widget.fortaleza! < 0.8
                  ? t.warn
                  : t.ok,
              borderRadius: BorderRadius.circular(Radios.pill),
            ),
          ),
        ],
      ],
    );
  }
}
