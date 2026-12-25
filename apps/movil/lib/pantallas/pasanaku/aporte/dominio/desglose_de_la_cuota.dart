import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../proveedores/sesion.dart';

/// Una línea del cobro de una cuota (concepto y monto con signo, como las manda el servidor).
typedef LineaDeDesglose = ({String concepto, String monto});

/// H6.S2.M9 · el desglose de lo que se cobra por una cuota. Las líneas y el total salen del
/// SERVIDOR (regla 91.3.4: ninguna deducción sin su línea); la app no calcula ni inventa
/// conceptos.
class DesgloseDeLaCuota {
  const DesgloseDeLaCuota({
    required this.lineas,
    required this.total,
    required this.moneda,
  });
  final List<LineaDeDesglose> lineas;
  final String total;
  final String moneda;

  /// Un desglose que no cuadra (las líneas no suman el total) miente: no se muestra.
  bool get cuadra =>
      lineas.isNotEmpty &&
      lineas.fold<int>(0, (a, l) => a + centavosDe(l.monto)) ==
          centavosDe(total);
}

/// **Hueco declarado (regla 65):** `SalidaCobro` y `ObligacionDelParticipante` solo traen el
/// pendiente y el estado; ninguna ruta de `aportes` expone líneas de cobro. El contrato que la
/// pantalla consume es «¿qué líneas componen esta cuota?». Hasta que exista, el puerto real
/// devuelve `null` y la pantalla no dibuja un desglose (no se inventan líneas).
abstract interface class PuertoDelDesglose {
  Future<DesgloseDeLaCuota?> de(String obligacionId);
}

class PuertoDelDesgloseSinContrato implements PuertoDelDesglose {
  const PuertoDelDesgloseSinContrato();
  @override
  Future<DesgloseDeLaCuota?> de(String obligacionId) async => null;
}

final puertoDelDesgloseProvider = Provider<PuertoDelDesglose>(
  (ref) => const PuertoDelDesgloseSinContrato(),
);

final desgloseDeLaCuotaProvider = FutureProvider.autoDispose
    .family<DesgloseDeLaCuota?, String>((ref, obligacionId) {
      ref.watch(generacionDeSesionProvider);
      return ref.watch(puertoDelDesgloseProvider).de(obligacionId);
    });
