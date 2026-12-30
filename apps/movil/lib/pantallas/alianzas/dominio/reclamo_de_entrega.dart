import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';
import 'lectura_de_la_tienda.dart';
import 'mis_compras.dart';

enum EstadoDelReclamo { abierto, enRevision, resuelto }

enum ResultadoDelReclamo { delNegocio, delCliente, conCodigo }

/// El comercio dice que ya entregó y no le mostraron el código. La plata sigue apartada hasta que
/// soporte lo resuelva: nada se paga ni se devuelve solo.
class ReclamoDeEntrega {
  const ReclamoDeEntrega({
    required this.estado,
    this.venceEn,
    this.resultado,
    this.respondido = false,
  });

  final EstadoDelReclamo estado;

  /// Hasta cuándo puede dar su versión. Lo calcula el servidor, en días hábiles.
  final DateTime? venceEn;
  final ResultadoDelReclamo? resultado;
  final bool respondido;

  bool get vivo => estado != EstadoDelReclamo.resuelto;
  bool get esperaRespuesta => estado == EstadoDelReclamo.abierto && !respondido;
}

/// `null` si no hay reclamo. Un estado que esta versión no conoce se toma como «en revisión»:
/// hay un reclamo, así que no se ofrece cancelar ni se promete que la plata vuelve sola.
ReclamoDeEntrega? reclamoDesde(Object? v) {
  if (v is! Json) return null;
  final vence = v['venceEn'];
  return ReclamoDeEntrega(
    estado: switch (v['estado']) {
      'ABIERTO' => EstadoDelReclamo.abierto,
      'RESUELTO' => EstadoDelReclamo.resuelto,
      _ => EstadoDelReclamo.enRevision,
    },
    venceEn: vence is String ? DateTime.tryParse(vence) : null,
    resultado: switch (v['resultado']) {
      'A_FAVOR_DEL_NEGOCIO' => ResultadoDelReclamo.delNegocio,
      'A_FAVOR_DEL_CLIENTE' => ResultadoDelReclamo.delCliente,
      'ENTREGADA_CON_CODIGO' => ResultadoDelReclamo.conCodigo,
      _ => null,
    },
    respondido: v['miRespuestaEn'] is String,
  );
}

/// «No la recibí» (`responderReclamoDeEntrega`, CU-162). Una sola respuesta. Decir que sí la recibió
/// no va por acá: eso es mostrar el código, que paga y cierra el reclamo. `true` = la respuesta llegó.
class ResponderReclamo extends AsyncNotifier<bool> {
  ResponderReclamo(this.compraId);
  final String compraId;

  String get _formulario => 'reclamo-responder-$compraId';

  @override
  Future<bool> build() async {
    ref.watch(generacionDeSesionProvider);
    return false;
  }

  Future<void> enviar(String motivo) async {
    if (state.isLoading) return;
    state = const AsyncLoading<bool>();
    final claves = ref.read(idempotenciaProvider.notifier);
    final limpio = motivo.trim();
    try {
      await ref
          .read(dioProvider)
          .post<void>(
            '/publicidad/compras/${Uri.encodeComponent(compraId)}/reclamo/respuesta',
            data: EntradaRespuestaDeReclamo(motivo: limpio).toJson(),
            options: Options(
              headers: {
                'Idempotency-Key': claves.claveDe(
                  _formulario,
                  contenido: limpio,
                ),
              },
            ),
          );
      claves.cerrar(_formulario);
      state = const AsyncData(true);
      ref.invalidate(misComprasProvider);
    } catch (e) {
      claves.trasElFallo(_formulario, e);
      state = AsyncError(errorDeLaTienda(e), StackTrace.current);
      // Puede que ya esté resuelto: que la pantalla muestre cómo quedó.
      if (esRechazoDefinitivo(e)) ref.invalidate(misComprasProvider);
    }
  }
}

final responderReclamoProvider = AsyncNotifierProvider.autoDispose
    .family<ResponderReclamo, bool, String>(ResponderReclamo.new);
