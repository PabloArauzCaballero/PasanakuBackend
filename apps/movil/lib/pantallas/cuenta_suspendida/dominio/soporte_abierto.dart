import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import '../../soporte/tickets/proveedores.dart';

/// Si el servidor deja que una cuenta suspendida le escriba a soporte (interruptor suyo; cerrado
/// contesta 403 `AP-SEG-02`). Solo un sí lo ofrece: ante cualquier otra respuesta no se promete nada.
final soporteAbiertoProvider = FutureProvider.autoDispose<bool>((ref) async {
  ref.watch(generacionDeSesionProvider);
  try {
    await ref.watch(apiDeSoporteProvider).listarMisTickets();
    return true;
  } on Object {
    return false;
  }
});
