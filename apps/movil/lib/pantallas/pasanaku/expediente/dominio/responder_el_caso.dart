import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../dominio/errores.dart';
import '../../../../proveedores/sesion.dart';
import 'mis_expedientes.dart';

/// El descargo o la apelación.
enum TipoDeEscrito {
  descargo('descargo'),
  apelacion('descargo/apelacion');

  const TipoDeEscrito(this.ruta);
  final String ruta;
}

typedef EscritoPedido = ({String expedienteId, TipoDeEscrito tipo});

/// Lo que se está escribiendo. Queda mientras la app está abierta, aunque se salga de la pantalla o
/// falle la red; al cambiar de sesión se borra. No se guarda en el teléfono: es privado.
class Borrador extends Notifier<({String texto, String comprobante})> {
  Borrador(this.pedido);
  final EscritoPedido pedido;

  @override
  ({String texto, String comprobante}) build() {
    ref.watch(generacionDeSesionProvider);
    return (texto: '', comprobante: '');
  }

  void escribir({String? texto, String? comprobante}) => state = (
    texto: texto ?? state.texto,
    comprobante: comprobante ?? state.comprobante,
  );

  void vaciar() => state = (texto: '', comprobante: '');
}

final borradorProvider =
    NotifierProvider.family<
      Borrador,
      ({String texto, String comprobante}),
      EscritoPedido
    >(Borrador.new);

/// Manda lo escrito. El servidor guarda uno solo por caso y repetirlo devuelve el que ya estaba, así
/// que reintentar tras un corte no presenta dos. `true` = quedó presentado.
class ResponderElCaso extends AsyncNotifier<bool> {
  ResponderElCaso(this.pedido);
  final EscritoPedido pedido;

  @override
  Future<bool> build() async {
    ref.watch(generacionDeSesionProvider);
    return false;
  }

  Future<void> enviar() async {
    if (state.isLoading) return;
    state = const AsyncLoading<bool>();
    final borrador = ref.read(borradorProvider(pedido));
    final comprobante = borrador.comprobante.trim();
    try {
      await ref
          .read(dioProvider)
          .post<void>(
            '/incumplimientos/${Uri.encodeComponent(pedido.expedienteId)}'
            '/${pedido.tipo.ruta}',
            data: {
              'argumento': borrador.texto.trim(),
              if (pedido.tipo == TipoDeEscrito.descargo)
                'evidenciasJson': jsonEncode([
                  if (comprobante.isNotEmpty)
                    {'tipo': 'NUMERO_DE_COMPROBANTE', 'valor': comprobante},
                ]),
            },
          );
      if (!ref.mounted) return;
      ref.read(borradorProvider(pedido).notifier).vaciar();
      state = const AsyncData(true);
      _volverAMirar();
    } catch (e) {
      if (!ref.mounted) return;
      final error = errorDeDominio(e);
      state = AsyncError(error, StackTrace.current);
      // El servidor contestó que no: el caso puede haber cambiado mientras escribía.
      if (error is ErrorDeApi) _volverAMirar();
    }
  }

  void _volverAMirar() => ref
    ..invalidate(miExpedienteProvider(pedido.expedienteId))
    ..invalidate(misExpedientesProvider);
}

final responderElCasoProvider = AsyncNotifierProvider.autoDispose
    .family<ResponderElCaso, bool, EscritoPedido>(ResponderElCaso.new);
