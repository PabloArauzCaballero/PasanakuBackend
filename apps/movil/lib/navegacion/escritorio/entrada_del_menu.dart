import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// Una entrada del menú lateral: ícono y texto, encendida si es la pantalla actual.
///
/// Escritorio de verdad: el puntero la oscurece apenas al pasar (`surface2`), el teclado
/// llega con Tab y la activa con Enter o Espacio, y el foco se ve como un anillo de marca
/// de [Borde.foco] —no un relleno que se confunde con la entrada encendida—. La encendida
/// no depende solo del color: además va en negrita y se anuncia como seleccionada.
class EntradaDelMenu extends StatefulWidget {
  const EntradaDelMenu({
    super.key,
    required this.texto,
    required this.icono,
    required this.activa,
    required this.alElegir,
  });

  final String texto;
  final IconData icono;
  final bool activa;
  final VoidCallback alElegir;

  @override
  State<EntradaDelMenu> createState() => _EntradaDelMenuState();
}

class _EntradaDelMenuState extends State<EntradaDelMenu> {
  bool _encima = false;
  bool _foco = false;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final activa = widget.activa;
    final color = activa ? t.brandTexto : t.text2;
    final fondo = activa
        ? t.brandBg
        : (_encima ? t.surface2 : t.surface2.withValues(alpha: 0));
    return Semantics(
      button: true,
      selected: activa,
      label: widget.texto,
      child: FocusableActionDetector(
        onShowFocusHighlight: (v) => setState(() => _foco = v),
        onShowHoverHighlight: (v) => setState(() => _encima = v),
        mouseCursor: SystemMouseCursors.click,
        actions: {
          ActivateIntent: CallbackAction<ActivateIntent>(
            onInvoke: (_) {
              widget.alElegir();
              return null;
            },
          ),
        },
        child: GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: widget.alElegir,
          child: AnimatedContainer(
            duration: reducirMovimiento(context)
                ? Duration.zero
                : Movimiento.micro,
            curve: Movimiento.pareja,
            constraints: const BoxConstraints(minHeight: Tactil.minimo),
            padding: const EdgeInsets.symmetric(horizontal: Espacio.s3),
            decoration: BoxDecoration(
              color: fondo,
              borderRadius: BorderRadius.circular(Radios.md),
              border: Border.all(
                color: _foco ? t.brand : t.brand.withValues(alpha: 0),
                width: Borde.foco,
              ),
            ),
            child: ExcludeSemantics(
              child: Row(
                children: [
                  // R-D-11: una barra de marca a la izquierda marca la entrada activa;
                  // el fondo solo (brandBg sobre surface) apenas se distingue.
                  AnimatedContainer(
                    duration: reducirMovimiento(context)
                        ? Duration.zero
                        : Movimiento.micro,
                    width: Borde.foco,
                    height: Espacio.s5,
                    decoration: BoxDecoration(
                      color: activa ? t.brand : t.brand.withValues(alpha: 0),
                      borderRadius: BorderRadius.circular(Radios.pill),
                    ),
                  ),
                  const SizedBox(width: Espacio.s2),
                  Icon(widget.icono, size: Espacio.s5, color: color),
                  const SizedBox(width: Espacio.s3),
                  Expanded(
                    child: Text(
                      widget.texto,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: (activa ? Tipo.cuerpoFuerte : Tipo.cuerpo)
                          .copyWith(color: color),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
