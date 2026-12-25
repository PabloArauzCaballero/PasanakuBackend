import 'package:flutter/widgets.dart';

/// UX-M-14: a partir de esta escala de texto del sistema, lo que comparte un renglón
/// se apila y el pie de acción entra al desplazamiento, en vez de achicar o cortar
/// la letra. Es el umbral que ya usaba `SelectorSegmentado`.
const double escalaDeTextoGrande = 1.3;

/// Si con este contexto el texto está agrandado más que [escalaDeTextoGrande].
bool esTextoGrande(BuildContext context) =>
    MediaQuery.textScalerOf(context).scale(1) > escalaDeTextoGrande;
