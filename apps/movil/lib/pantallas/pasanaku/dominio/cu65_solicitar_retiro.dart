import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';

/// CU-65 · solicitar el retiro de un grupo. La posición (`ACREEDORA`, `DEUDORA`,
/// `NEUTRA`) la calcula `grupos`; esta pantalla la muestra tal como llega, nunca la
/// deduce del lado del cliente.
class SolicitarRetiro extends AsyncNotifier<SalidaRetiro?> {
  static String formularioId(String grupoId) => 'cu65-retiro-$grupoId';

  @override
  Future<SalidaRetiro?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar({
    required String grupoId,
    required String participanteId,
    required String motivo,
    PreviaDeRetiro? loQueVio,
  }) async {
    if (state.isLoading) return;
    state = const AsyncLoading<SalidaRetiro?>();
    final dio = ref.read(dioProvider);
    // Se toma antes de esperar: si la persona sale de la pantalla, la respuesta igual cierra la clave.
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final clave = idempotencia.claveDe(formularioId(grupoId));
    try {
      final r = await DefaultApi(dio).solicitarRetiro(
        grupoId: grupoId,
        idempotencyKey: clave,
        entradaRetiro: EntradaRetiro(
          participanteId: participanteId,
          motivo: motivo,
          // Si la cuenta ya no es esta, el servidor no retira (AP-CU65-08).
          montoQueVio: loQueVio?.montoADevolver,
        ),
      );
      idempotencia.cerrar(formularioId(grupoId));
      if (!ref.mounted) return;
      state = AsyncData(r.data);
    } catch (e) {
      if (!ref.mounted) return;
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

/// Se descarta al salir de la pantalla: el resultado de un grupo no puede aparecer en el retiro de otro.
final solicitarRetiroProvider =
    AsyncNotifierProvider.autoDispose<SolicitarRetiro, SalidaRetiro?>(
      SolicitarRetiro.new,
    );
