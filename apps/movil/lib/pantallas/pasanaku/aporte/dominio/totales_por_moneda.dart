import 'package:aportaya_diseno/dinero/formatear.dart';

import 'obligacion_abierta.dart';

/// Lo que se debe, **una suma por moneda** (regla 91.1.2: nunca se suman monedas distintas).
/// Suma en centavos enteros, no con `double` (regla 91.1.1); el orden es el de la moneda para
/// que la lectura no cambie entre recargas.
List<({String moneda, String monto})> totalesPorMoneda(
  Iterable<ObligacionAbierta> cuotas,
) {
  final centavos = <String, int>{};
  for (final c in cuotas) {
    centavos.update(
      c.pendiente.moneda,
      (v) => v + centavosDe(c.pendiente.monto),
      ifAbsent: () => centavosDe(c.pendiente.monto),
    );
  }
  final monedas = centavos.keys.toList()..sort();
  return [
    for (final m in monedas)
      (moneda: m, monto: montoDesdeCentavos(centavos[m]!)),
  ];
}
