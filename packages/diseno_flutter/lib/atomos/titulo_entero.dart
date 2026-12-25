import 'package:flutter/material.dart';

/// Desde qué tamaño de letra del sistema se cuida que una palabra no se parta.
const double _letraAgrandada = 1.15;

/// El [estilo] para que ninguna palabra de [texto] se parta en [ancho]: con la letra del sistema
/// agrandada, «Notificaciones» quedaba «Notificacion / es». Baja solo lo que hace falta y
/// solo con la letra agrandada; en el tamaño normal devuelve el mismo estilo.
TextStyle estiloSinPartir(
  String texto, {
  required TextStyle estilo,
  required TextScaler escala,
  required double ancho,
}) {
  if (escala.scale(1) <= _letraAgrandada || !ancho.isFinite || ancho <= 0) {
    return estilo;
  }
  var mayor = 0.0;
  for (final palabra in texto.split(RegExp(r'\s+'))) {
    final medida = TextPainter(
      text: TextSpan(text: palabra, style: estilo),
      textScaler: escala,
      textDirection: TextDirection.ltr,
      maxLines: 1,
    )..layout();
    if (medida.width > mayor) mayor = medida.width;
    medida.dispose();
  }
  if (mayor <= ancho) return estilo;
  // Nunca por debajo del tamaño que tendría sin agrandar.
  final factor = (ancho / mayor * 0.98).clamp(1 / escala.scale(1), 1.0);
  return estilo.copyWith(fontSize: estilo.fontSize! * factor);
}

/// Un título que no parte palabras. Ver [estiloSinPartir].
///
/// Con la letra agrandada mide con un [LayoutBuilder]: no puede ir dentro de un
/// `IntrinsicHeight` ni de un `IntrinsicWidth`, que no lo admiten.
class TituloEntero extends StatelessWidget {
  const TituloEntero(
    this.texto, {
    super.key,
    required this.estilo,
    this.maxLineas,
    this.alineado,
  });

  final String texto;
  final TextStyle estilo;
  final int? maxLineas;
  final TextAlign? alineado;

  Widget _pintar(TextStyle estilo) => Text(
    texto,
    style: estilo,
    textAlign: alineado,
    maxLines: maxLineas,
    overflow: maxLineas == null ? null : TextOverflow.ellipsis,
  );

  @override
  Widget build(BuildContext context) {
    final escala = MediaQuery.textScalerOf(context);
    if (escala.scale(1) <= _letraAgrandada) return _pintar(estilo);
    return LayoutBuilder(
      builder: (_, limites) => _pintar(
        estiloSinPartir(
          texto,
          // El estilo heredado (la tipografía) también cuenta al medir.
          estilo: DefaultTextStyle.of(context).style.merge(estilo),
          escala: escala,
          ancho: limites.maxWidth,
        ),
      ),
    );
  }
}
