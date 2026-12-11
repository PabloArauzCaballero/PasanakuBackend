import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../proveedores/pagos_de_prueba.dart';
import '../../../../proveedores/sesion.dart';
import 'cobro_por_api.dart';
import 'cobro_simulado.dart';
import 'mi_cobro.dart';
import 'puerto_del_cobro.dart';

/// `--dart-define=COBRO_SIMULADO=<escenario>` (ver [EscenarioDelCobro]) enciende el DOBLE
/// declarado (regla 65). Vacío, la app usa el servicio `entregas` real.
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

/// CORR-A H2 · la cuenta de cobro de la persona, para el perfil. Se recarga al cambiar de sesión.
final miCuentaDeCobroProvider =
    FutureProvider.autoDispose<({CuentaDestino? cuenta})>((ref) async {
      ref.watch(generacionDeSesionProvider);
      return (cuenta: await ref.watch(puertoDelCobroProvider).miCuenta());
    });

/// CORR-A H2 · la validación SIMULADA de la cuenta, o `null` si esta build no la ofrece. La
/// misma bandera de build de TEST que «Simular pago» (`PAGOS_DE_PRUEBA`, FLUJO-QR-001): solo
/// puede apagarla; encenderla la decide el servidor, que fuera de TEST responde 404.
final validarCuentaDePruebaProvider =
    Provider<Future<CuentaDestino?> Function(String cuentaId)?>((ref) {
      if (!pagosDePruebaCompilados || !ref.watch(pagosDePruebaProvider)) {
        return null;
      }
      return ref.watch(puertoDelCobroProvider).validarDePrueba;
    });
