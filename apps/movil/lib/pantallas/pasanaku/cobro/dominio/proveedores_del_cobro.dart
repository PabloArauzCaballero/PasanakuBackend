import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../proveedores/sesion.dart';
import 'cobro_por_api.dart';
import 'cobro_simulado.dart';
import 'mi_cobro.dart';
import 'puerto_del_cobro.dart';

/// `--dart-define=COBRO_SIMULADO=correcto|limite|netoCero|sinTurno|invalido` enciende el
/// DOBLE declarado (regla 65). Vacío, la app usa el servicio `entregas` real.
const String _cobroSimuladoCrudo = String.fromEnvironment('COBRO_SIMULADO');

final puertoDelCobroProvider = Provider<PuertoDelCobro>((ref) {
  final escenario = escenarioDesde(_cobroSimuladoCrudo);
  if (escenario != null) return CobroSimulado(escenario);
  return CobroPorApi(ref.watch(dioProvider));
});

/// Mi cobro en un grupo. Se recarga al cambiar de sesión.
final miCobroProvider = FutureProvider.autoDispose.family<MiCobro, String>((
  ref,
  grupoId,
) {
  ref.watch(generacionDeSesionProvider);
  return ref.watch(puertoDelCobroProvider).miCobro(grupoId);
});

/// Cuánto le falta a la cuenta verificada para poder recibir.
final disponibilidadDeCuentaProvider = FutureProvider.autoDispose
    .family<DisponibilidadDeCuenta, String>((ref, cuentaId) {
      ref.watch(generacionDeSesionProvider);
      return ref.watch(puertoDelCobroProvider).disponibilidad(cuentaId);
    });
