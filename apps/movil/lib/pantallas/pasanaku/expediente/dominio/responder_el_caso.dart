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

/// Qué pasó con lo que se mandó.
enum Envio {
  sinMandar,
  recibido,

  /// El servidor ya tenía otro texto (se perdió la respuesta de un envío anterior y después se
  /// corrigió): vale el primero y este NO se guardó.
  valeElAnterior,
}

/// Manda lo escrito. El servidor guarda uno solo por caso y repetirlo devuelve el que ya estaba, así
/// que reintentar tras un corte no presenta dos.
class ResponderElCaso extends AsyncNotifier<Envio> {
  ResponderElCaso(this.pedido);
  final EscritoPedido pedido;

  @override
  Future<Envio> build() async {
    ref.watch(generacionDeSesionProvider);
    return Envio.sinMandar;
  }

  Future<void> enviar() async {
    if (state.isLoading) return;
    state = const AsyncLoading<Envio>();
    final borrador = ref.read(borradorProvider(pedido));
    final comprobante = borrador.comprobante.trim();
    final argumento = borrador.texto.trim();
    final evidencias = jsonEncode([
      if (comprobante.isNotEmpty)
        {'tipo': 'NUMERO_DE_COMPROBANTE', 'valor': comprobante},
    ]);
    try {
      final r = await ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/incumplimientos/${Uri.encodeComponent(pedido.expedienteId)}'
            '/${pedido.tipo.ruta}',
            data: {
              'argumento': argumento,
              if (pedido.tipo == TipoDeEscrito.descargo)
                'evidenciasJson': evidencias,
            },
          );
      final nuevo = r.data?['esNuevo'] ?? r.data?['esNueva'];
      final vale = nuevo != false || await _yaTenia(argumento, evidencias);
      if (!ref.mounted) return;
      if (vale) ref.read(borradorProvider(pedido).notifier).vaciar();
      state = AsyncData(vale ? Envio.recibido : Envio.valeElAnterior);
      _volverAMirar();
    } catch (e) {
      if (!ref.mounted) return;
      final error = errorDeDominio(e);
      state = AsyncError(error, StackTrace.current);
      // El servidor contestó que no: el caso puede haber cambiado mientras escribía.
      if (error is ErrorDeApi) _volverAMirar();
    }
  }

  /// Si lo que el servidor guardó antes es lo mismo que se acaba de mandar. Sin poder mirarlo, no se
  /// da por recibido: la persona conserva su texto.
  Future<bool> _yaTenia(String argumento, String evidencias) async {
    try {
      final caso = await ref.refresh(
        miExpedienteProvider(pedido.expedienteId).future,
      );
      final guardado = pedido.tipo == TipoDeEscrito.descargo
          ? caso.descargo
          : caso.apelacion;
      return guardado != null &&
          guardado.argumento == argumento &&
          jsonEncode(jsonDecode(guardado.evidencias)) == evidencias;
    } catch (_) {
      return false;
    }
  }

  void _volverAMirar() => ref
    ..invalidate(miExpedienteProvider(pedido.expedienteId))
    ..invalidate(misExpedientesProvider);
}

final responderElCasoProvider = AsyncNotifierProvider.autoDispose
    .family<ResponderElCaso, Envio, EscritoPedido>(ResponderElCaso.new);
