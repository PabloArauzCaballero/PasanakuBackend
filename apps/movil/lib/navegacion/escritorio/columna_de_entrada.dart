import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/widgets.dart';

import 'corte.dart';

/// Lo que se ve sin sesión o durante el alta, en escritorio (CORR-D2, AD5): portada, tour,
/// ingreso, alta, MFA, contrato, bienvenida e invitación.
///
/// Sin menú —ofrecería destinos a los que todavía no se puede ir— y sin el marco de
/// teléfono: una columna centrada a todo el alto, con la pantalla del celular adentro tal
/// cual. El `MediaQuery` se reescribe al ancho de la columna para que todo lo que decide
/// por ancho (y [esEscritorio]) maquete como en un celular, no como en el monitor.
class ColumnaDeEntrada extends StatelessWidget {
  const ColumnaDeEntrada({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final medios = MediaQuery.of(context);
    final lado = BorderSide(color: t.border, width: Borde.fino);
    return ColoredBox(
      color: t.surface2,
      child: Center(
        child: DecoratedBox(
          position: DecorationPosition.foreground,
          decoration: BoxDecoration(
            border: Border(left: lado, right: lado),
          ),
          child: SizedBox(
            width: anchoDeEntrada,
            child: MediaQuery(
              data: medios.copyWith(
                size: Size(anchoDeEntrada, medios.size.height),
              ),
              child: child,
            ),
          ),
        ),
      ),
    );
  }
}
