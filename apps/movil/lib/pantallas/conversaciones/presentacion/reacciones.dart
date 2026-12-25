import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:aportaya_diseno/organismos/chat/selector_de_reacciones.dart';

import '../dominio/modelo.dart';

/// Emoji y nombre accesible de cada `Reaccion` del contrato.
(String, String) caraDe(Reaccion r) => switch (r) {
  Reaccion.meGusta => ('👍', 'Me gusta'),
  Reaccion.meEncanta => ('❤️', 'Me encanta'),
  Reaccion.meDivierte => ('😂', 'Me divierte'),
  Reaccion.meSorprende => ('😮', 'Me sorprende'),
  Reaccion.meEntristece => ('😢', 'Me entristece'),
  Reaccion.gracias => ('🙏', 'Gracias'),
};

List<ReaccionVisible> reaccionesVisibles(Mensaje m) => [
  for (final c in m.reacciones)
    if (c.cantidad > 0)
      ReaccionVisible(
        emoji: caraDe(c.reaccion).$1,
        nombre: caraDe(c.reaccion).$2,
        cantidad: c.cantidad,
        mia: c.mia,
      ),
];

List<OpcionDeReaccion> opcionesPara(Mensaje m) {
  final mia = m.reacciones.where((c) => c.mia).firstOrNull?.reaccion;
  return [
    for (final r in Reaccion.values)
      OpcionDeReaccion(
        emoji: caraDe(r).$1,
        nombre: caraDe(r).$2,
        elegida: r == mia,
      ),
  ];
}
