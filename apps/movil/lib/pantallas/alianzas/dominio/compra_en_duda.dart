import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/duda_anterior.dart' show margenDeUnPedidoEnCamino;
import '../../../dominio/puertos/almacen_seguro.dart';
import '../../../proveedores/idempotencia.dart' show respuestaDelRechazo;
import '../../../proveedores/sesion.dart';

/// Una compra mandada cuya respuesta no llegó: su clave y lo que se eligió.
typedef CompraEnDuda = ({String clave, String contenido});

/// La clave de una compra que quedó en duda, guardada en el teléfono: si la app se cierra antes de
/// saber si se compró, volver a comprar lo mismo retoma esa compra en vez de hacer otra.
///
/// Guarda la clave, lo elegido y de quién es; nunca la evidencia de la confirmación. La de otra
/// persona, la de otra cosa o una vieja no sirven. Si el almacén falla se compra igual: queda como
/// antes, con la clave solo en memoria.
class ComprasEnDuda {
  const ComprasEnDuda(this._almacen, this._persona, this._ahora);
  final AlmacenSeguro _almacen;
  final Future<String?> Function() _persona;
  final DateTime Function() _ahora;

  /// Lo que dura apartada una compra: después, la que estaba en duda ya se cerró sola.
  static const vigencia = Duration(days: 7);

  static String _llave(String publicacionId) => 'compra.en-duda.$publicacionId';

  Future<CompraEnDuda?> leer(String publicacionId) async {
    try {
      final crudo = await _almacen.leer(_llave(publicacionId));
      if (crudo == null) return null;
      if (jsonDecode(crudo) case {
        'clave': final String clave,
        'contenido': final String contenido,
        'persona': final String persona,
        'desde': final String desde,
      } when persona == await _persona()) {
        final edad = _ahora().difference(DateTime.parse(desde));
        if (edad < vigencia) return (clave: clave, contenido: contenido);
      }
    } catch (_) {
      // Ilegible: es como si no hubiera ninguna.
    }
    return null;
  }

  Future<void> guardar(String publicacionId, CompraEnDuda compra) async {
    try {
      final persona = await _persona();
      if (persona == null) return;
      // Reintentar la misma no la renueva: los días se cuentan desde que se mandó.
      final desde = await _desde(publicacionId, compra.clave) ?? _ahora();
      await _almacen.guardar(
        _llave(publicacionId),
        jsonEncode({
          'clave': compra.clave,
          'contenido': compra.contenido,
          'persona': persona,
          'desde': desde.toUtc().toIso8601String(),
        }),
      );
    } catch (_) {
      // Sin almacén, la clave vive solo en memoria.
    }
  }

  Future<DateTime?> _desde(String publicacionId, String clave) async {
    if ((await leer(publicacionId))?.clave != clave) return null;
    final crudo = await _almacen.leer(_llave(publicacionId));
    return DateTime.parse((jsonDecode(crudo!) as Map)['desde'] as String);
  }

  /// Si se mandó hace tan poco que el pedido todavía puede estar viajando.
  Future<bool> recienMandada(String publicacionId) async {
    final compra = await leer(publicacionId);
    if (compra == null) return false;
    final desde = await _desde(publicacionId, compra.clave);
    return desde == null ||
        _ahora().difference(desde) < margenDeUnPedidoEnCamino;
  }

  Future<void> borrar(String publicacionId) async {
    try {
      await _almacen.borrar(_llave(publicacionId));
    } catch (_) {
      // Vence sola.
    }
  }
}

/// Hay una compra del mismo producto que no se sabe si se hizo, con otra sucursal u otro precio.
class CompraSinConfirmar implements Exception {
  const CompraSinConfirmar();
}

/// El servidor ya tiene una compra con esa clave y no la devuelve: hay que mirarla en «Mis compras».
class CompraYaMandada implements Exception {
  const CompraYaMandada();
}

/// Los rechazos con los que el contrato de `comprarAAliado` dice que la compra NO se hizo. Es una
/// lista cerrada: todo lo demás (409 «en proceso», 401, un código nuevo, 5xx) deja la duda, porque
/// soltar la clave de más compra dos veces. Quedan afuera a propósito AP-CU139-08 (la clave es de
/// otra operación) y -09 (la billetera no respondió).
const _noSeHizo = {
  'AP-CU139-01', // cambió el precio
  'AP-CU139-02', // ya no está a la venta
  'AP-CU139-03', // sin unidades
  'AP-CU139-04', // no alcanza el saldo
  'AP-CU139-05', // plazo de entrega
  'AP-CU139-10', // la billetera la rechazó
  'AP-CU139-11', // la sucursal ya no entrega
  'AP-CU13-12', // faltó la confirmación
  'AP-CU13-13', // la confirmación no sirve
};

bool noSeHizoLaCompra(Object e) {
  final r = respuestaDelRechazo(e);
  return r != null &&
      r.estado >= 400 &&
      r.estado < 500 &&
      _noSeHizo.contains(r.codigo);
}

final comprasEnDudaProvider = Provider<ComprasEnDuda>(
  (ref) => ComprasEnDuda(
    ref.watch(almacenSeguroProvider),
    ref.watch(sesionProvider).usuarioId,
    ref.watch(relojDeSesionProvider),
  ),
);
