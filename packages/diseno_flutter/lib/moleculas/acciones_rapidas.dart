import 'package:flutter/material.dart';

import '../atomos/hundido_al_tocar.dart';
import 'aparicion_escalonada.dart';
import '../atomos/texto_grande.dart';
import '../tokens/tokens.dart';

final _estiloDelRotulo = Tipo.cuerpoChico.copyWith(fontWeight: FontWeight.w500);

/// Los accesos de la billetera como **círculos** con su nombre debajo, el lenguaje de
/// las apps bancarias (ADR-053). Cada círculo es una superficie elevada con el ícono en
/// verde de marca; [destacada] (si hay) va en verde sólido: es lo que la persona viene a
/// hacer. Cuatro como máximo: más que eso ya no es «rápido».
class AccionesRapidas extends StatelessWidget {
  const AccionesRapidas({
    super.key,
    required this.acciones,
    this.destacada,
    this.entradaEscalonada = false,
  });

  final List<({String texto, IconData icono, VoidCallback onTap})> acciones;

  /// Índice de la acción principal, o `null` si ninguna se destaca.
  final int? destacada;

  /// Los círculos entran uno tras otro (45 ms de escalón) al abrir la pantalla; con
  /// «reducir movimiento» aparecen de una. Solo en fila: apiladas (texto grande) no.
  final bool entradaEscalonada;

  /// A partir de esta escala de texto las acciones se apilan (el mismo umbral que
  /// `SelectorSegmentado` y `CuerpoConPie`).
  static const double escalaDeApilado = escalaDeTextoGrande;

  /// ¿Cada rótulo entra en un renglón de su columna? «Transferir» a 320 dp con el texto al 130 %
  /// se partía al medio de la palabra.
  bool _entran(BuildContext context, double ancho) {
    final escala = MediaQuery.textScalerOf(context);
    final estilo = DefaultTextStyle.of(context).style.merge(_estiloDelRotulo);
    return acciones.every((a) {
      final pintor = TextPainter(
        text: TextSpan(text: a.texto, style: estilo),
        textDirection: Directionality.of(context),
        textScaler: escala,
      )..layout();
      final entra = pintor.minIntrinsicWidth <= ancho / acciones.length;
      pintor.dispose();
      return entra;
    });
  }

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, espacio) => _disponer(
      context,
      apiladas: esTextoGrande(context) || !_entran(context, espacio.maxWidth),
    ),
  );

  Widget _disponer(BuildContext context, {required bool apiladas}) {
    // UX-M-14: al 200 % tres rótulos en un tercio del ancho cada uno quedaban pegados
    // («Aportar Recargar Retirar»). Apiladas, cada una tiene el renglón entero.
    if (apiladas) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final (i, a) in acciones.indexed)
            _Accion(accion: a, destacada: i == destacada, apilada: true),
        ],
      );
    }
    if (entradaEscalonada) {
      return AparicionEscalonada(
        direccion: Axis.horizontal,
        children: [
          for (final (i, a) in acciones.indexed)
            _Accion(accion: a, destacada: i == destacada),
        ],
      );
    }
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (final (i, a) in acciones.indexed)
          Expanded(
            child: _Accion(accion: a, destacada: i == destacada),
          ),
      ],
    );
  }
}

/// Un acceso. UX-M-16: con teclado, el círculo enfocado lleva un anillo de
/// [Borde.foco] en `t.accent`; antes el foco era un halo gris casi invisible.
class _Accion extends StatefulWidget {
  const _Accion({
    required this.accion,
    required this.destacada,
    this.apilada = false,
  });

  final ({String texto, IconData icono, VoidCallback onTap}) accion;
  final bool destacada;

  /// Ícono y rótulo en un renglón (texto grande), en vez de uno debajo del otro.
  final bool apilada;

  @override
  State<_Accion> createState() => _AccionState();
}

class _AccionState extends State<_Accion> {
  bool _enfocada = false;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final a = widget.accion;
    final destacada = widget.destacada;
    final conAnillo =
        _enfocada &&
        FocusManager.instance.highlightMode == FocusHighlightMode.traditional;
    final rotulo = Text(
      a.texto,
      textAlign: widget.apilada ? TextAlign.start : TextAlign.center,
      maxLines: 2,
      style: _estiloDelRotulo.copyWith(color: t.text2),
    );
    return Semantics(
      button: true,
      label: a.texto,
      excludeSemantics: true,
      child: HundidoAlTocar(
        child: InkWell(
          onTap: a.onTap,
          onFocusChange: (v) => setState(() => _enfocada = v),
          customBorder: const StadiumBorder(),
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: Espacio.s1),
            child: Flex(
              direction: widget.apilada ? Axis.horizontal : Axis.vertical,
              children: [
                DecoratedBox(
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: destacada ? t.verdeSolido : t.surface,
                    border: conAnillo
                        ? Border.all(color: t.accent, width: Borde.foco)
                        : Theme.of(context).brightness == Brightness.dark
                        ? Border.all(color: t.border)
                        : null,
                    boxShadow: Elevacion.tarjeta(t),
                  ),
                  child: SizedBox.square(
                    dimension: Tactil.minimo + Espacio.s2,
                    child: Icon(
                      a.icono,
                      size: Espacio.s5,
                      color: destacada ? t.sobreVerdeSolido : t.brandTexto,
                    ),
                  ),
                ),
                const SizedBox(height: Espacio.s2, width: Espacio.s3),
                if (widget.apilada) Expanded(child: rotulo) else rotulo,
              ],
            ),
          ),
        ),
      ),
    );
  }
}
