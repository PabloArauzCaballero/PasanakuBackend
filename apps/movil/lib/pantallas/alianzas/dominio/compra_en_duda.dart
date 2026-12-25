import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart' show errorDeDominio;
import '../../../dominio/errores.dart';
import '../../../dominio/puertos/almacen_seguro.dart';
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
      await _almacen.guardar(
        _llave(publicacionId),
        jsonEncode({
          'clave': compra.clave,
          'contenido': compra.contenido,
          'persona': persona,
          'desde': _ahora().toUtc().toIso8601String(),
        }),
      );
    } catch (_) {
      // Sin almacén, la clave vive solo en memoria.
    }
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
  final error = errorDeDominio(e);
  return error is ErrorDeApi &&
      error.estado == 422 &&
      _noSeHizo.contains(error.codigo);
}

final comprasEnDudaProvider = Provider<ComprasEnDuda>(
  (ref) => ComprasEnDuda(
    ref.watch(almacenSeguroProvider),
    ref.watch(sesionProvider).usuarioId,
    ref.watch(relojDeSesionProvider),
  ),
);
