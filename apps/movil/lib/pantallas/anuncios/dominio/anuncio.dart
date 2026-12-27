import 'dart:async';
import 'dart:typed_data';

import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../infraestructura/plataforma.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';

/// **Los únicos lugares de la app que muestran un anuncio** (ADR-087). Pagar, retirar,
/// confirmar y la billetera de movimientos no son lugares de anuncio.
enum LugarDeAnuncio {
  inicio('INICIO'),
  grupos('GRUPOS');

  const LugarDeAnuncio(this.codigo);
  final String codigo;
}

typedef Anuncio = ({AnuncioParaMostrar datos, Uint8List? imagen});

/// CU-113 · el anuncio de un lugar, **uno por lugar y por sesión**: pedirlo registra la
/// vista y se le cobra a quien anuncia, así que volver a la pestaña no lo pide otra vez.
///
/// Es publicidad: si no hay, si falla o si tarda, no se muestra nada y no se dice nada.
class AnuncioDeUnLugar extends Notifier<Anuncio?> {
  AnuncioDeUnLugar(this.lugar);
  final LugarDeAnuncio lugar;

  static const _espera = Duration(seconds: 8);
  bool _pedido = false;

  DefaultApi get _api => DefaultApi(ref.read(dioProvider));
  String get _intento => 'anuncio-${lugar.codigo}';

  @override
  Anuncio? build() {
    ref.watch(generacionDeSesionProvider);
    _pedido = false;
    return null;
  }

  /// Lo llama la pantalla cuando el lugar ya se ve.
  Future<void> pedir() async {
    if (_pedido) return;
    _pedido = true;
    final generacion = ref.read(generacionDeSesionProvider);
    try {
      final r = await _api
          .mostrarAnuncio(
            lugar: lugar.codigo,
            idempotencyKey: ref
                .read(idempotenciaProvider.notifier)
                // La clave es de esta persona: otra en el mismo teléfono no repite su vista.
                .claveDe(_intento, contenido: '$generacion'),
            plataforma: plataformaDeAnuncios(),
          )
          .timeout(_espera);
      final datos = r.data;
      if (datos == null) return;
      final imagen = await _imagen(datos.impresionId);
      // Cambió la persona mientras tanto: ese anuncio era de la otra.
      if (!ref.mounted || ref.read(generacionDeSesionProvider) != generacion) {
        return;
      }
      state = (datos: datos, imagen: imagen);
    } catch (_) {
      // Sin anuncio.
    }
  }

  /// La vista ya se registró: sin la imagen el anuncio se muestra igual, con su texto.
  Future<Uint8List?> _imagen(String impresionId) async {
    try {
      final r = await ref
          .read(dioProvider)
          .get<List<int>>(
            '/anuncios/vistas/$impresionId/imagen',
            options: Options(
              responseType: ResponseType.bytes,
              headers: {'Accept': 'image/jpeg, image/png'},
            ),
          )
          .timeout(_espera);
      final bytes = r.data;
      return bytes == null || bytes.isEmpty ? null : Uint8List.fromList(bytes);
    } catch (_) {
      return null;
    }
  }

  /// Se informa sin esperar: la persona ya está yendo a la tienda. El servidor cuenta uno
  /// por vista aunque llegue repetido.
  Future<void> tocar() async {
    final vista = state?.datos.impresionId;
    if (vista == null) return;
    try {
      await _api.tocarAnuncio(
        impresionId: vista,
        idempotencyKey: ref
            .read(idempotenciaProvider.notifier)
            .claveDe('$_intento-toque', contenido: vista),
      );
    } catch (_) {
      // No se cuenta. No es un problema de la persona.
    }
  }
}

final anuncioProvider =
    NotifierProvider.family<AnuncioDeUnLugar, Anuncio?, LugarDeAnuncio>(
      AnuncioDeUnLugar.new,
    );
