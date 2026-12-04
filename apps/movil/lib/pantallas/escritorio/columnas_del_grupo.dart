import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/widgets.dart';

/// Un grupo en la web de escritorio (H7): a la izquierda el resumen y lo que me toca hacer
/// (firmar, invitar, cobrar); a la derecha el orden de cobro y los integrantes, que se
/// consultan mientras se decide. Las piezas son las mismas que en el celular, en el mismo
/// orden de lectura: primero la izquierda, después la derecha.
class ColumnasDelGrupo extends StatelessWidget {
  const ColumnasDelGrupo({
    super.key,
    required this.principal,
    required this.lateral,
  });

  final List<Widget> principal;
  final List<Widget> lateral;

  @override
  Widget build(BuildContext context) => Row(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Expanded(
        flex: 6,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: principal,
        ),
      ),
      const SizedBox(width: Espacio.s6),
      Expanded(
        flex: 5,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: lateral,
        ),
      ),
    ],
  );
}

/// Algo que en escritorio va solo en la columna principal (la izquierda de
/// [ColumnasDelGrupo]) aunque esté fuera de ella: un botón de ancho completo cruzando las
/// dos columnas es la columna del celular estirada.
class SoloColumnaPrincipal extends StatelessWidget {
  const SoloColumnaPrincipal({super.key, required this.hijo});

  final Widget hijo;

  @override
  Widget build(BuildContext context) => Row(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Expanded(flex: 6, child: hijo),
      const SizedBox(width: Espacio.s6),
      const Spacer(flex: 5),
    ],
  );
}
