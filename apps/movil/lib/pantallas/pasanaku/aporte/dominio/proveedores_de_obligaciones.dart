import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../proveedores/sesion.dart';
import 'obligacion_abierta.dart';
import 'obligaciones_por_api.dart';
import 'obligaciones_simuladas.dart';

/// `--dart-define=OBLIGACIONES_SIMULADAS=<escenario>` (ver [EscenarioDeObligaciones]) enciende el
/// DOBLE declarado (regla 65). Vacío, la app usa `aportes` real.
const String _crudo = String.fromEnvironment('OBLIGACIONES_SIMULADAS');

final puertoDeObligacionesProvider = Provider<PuertoDeObligaciones>((ref) {
  final escenario = escenarioDeObligacionesDesde(_crudo);
  if (escenario != null) return ObligacionesSimuladas(escenario);
  return ObligacionesPorApi(ref.watch(dioProvider));
});

/// La cuota que se va a pagar, leída del servidor por su id.
final obligacionProvider = FutureProvider.autoDispose
    .family<ObligacionAbierta, String>((ref, id) {
      ref.watch(generacionDeSesionProvider);
      return ref.watch(puertoDeObligacionesProvider).obligacion(id);
    });

/// Lo que la cuota debe DESPUÉS de una orden pagada. Va por orden para no heredar la lectura
/// anterior al pago que la pantalla de aportar todavía tiene viva.
final saldoTrasElPagoProvider = FutureProvider.autoDispose
    .family<ObligacionAbierta, ({String obligacionId, String ordenCobroId})>((
      ref,
      id,
    ) {
      ref.watch(generacionDeSesionProvider);
      return ref
          .watch(puertoDeObligacionesProvider)
          .obligacion(id.obligacionId);
    });

/// Las cuotas abiertas de una participación, la que vence primero adelante.
final obligacionesAbiertasProvider = FutureProvider.autoDispose
    .family<List<ObligacionAbierta>, String>((ref, participanteId) async {
      ref.watch(generacionDeSesionProvider);
      final lista = await ref
          .watch(puertoDeObligacionesProvider)
          .abiertas(participanteId);
      return [...lista.where((o) => o.admitePago)]
        ..sort((a, b) => a.vence.compareTo(b.vence));
    });
