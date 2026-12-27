import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/idempotencia.dart' show respuestaDelRechazo;

/// `AP-CU00-02`: el servidor todavía está con esta misma compra. Si se cortó a mitad, la retoma
/// cuando pasa un minuto.
bool sigueEnProceso(Object e) => respuestaDelRechazo(e)?.codigo == 'AP-CU00-02';

/// Cada cuánto se vuelve a preguntar por ella, y hasta cuántas veces: algo más de un minuto.
const intentosDeLaCompra = 16;
final esperaDeLaCompraProvider = Provider<Duration>(
  (_) => const Duration(seconds: 5),
);

/// Si se está esperando que el servidor termine la compra: la hoja lo dice.
class TerminandoLaCompra extends Notifier<bool> {
  @override
  bool build() => false;
  void poner(bool v) => state = v;
}

final terminandoLaCompraProvider = NotifierProvider<TerminandoLaCompra, bool>(
  TerminandoLaCompra.new,
);

/// Manda la compra y, si está en proceso, insiste con la MISMA clave y el mismo pedido. Con otra
/// clave se apartaría el saldo dos veces. [alInsistir] corre antes de cada nuevo intento.
Future<SalidaCompra> mandarCompra(
  Ref ref,
  String clave,
  Map<String, Object?> pedido, {
  required Future<void> Function() alInsistir,
}) async {
  final dio = ref.read(dioProvider);
  final espera = ref.read(esperaDeLaCompraProvider);
  final terminando = ref.read(terminandoLaCompraProvider.notifier);
  try {
    for (var intento = 1; ; intento++) {
      try {
        final r = await dio.post<Map<String, dynamic>>(
          '/publicidad/compras',
          data: pedido,
          options: Options(headers: {'Idempotency-Key': clave}),
        );
        return SalidaCompra.fromJson(r.data!);
      } catch (e) {
        if (!sigueEnProceso(e) || intento == intentosDeLaCompra) rethrow;
        terminando.poner(true);
        await Future<void>.delayed(espera);
        if (!ref.mounted) rethrow;
        await alInsistir();
      }
    }
  } finally {
    terminando.poner(false);
  }
}
