import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';
import 'lectura_de_la_tienda.dart';

/// Cada cuánto se mira si el comercio ya confirmó, con el código a la vista.
const cadaCuantoSeMiraLaEntrega = Duration(seconds: 5);

/// Un código de entrega vigente (`CodigoDeEntrega`): ocho dígitos y el texto del QR.
class CodigoDeEntrega {
  const CodigoDeEntrega({
    required this.codigo,
    required this.contenidoQr,
    required this.venceEn,
  });

  factory CodigoDeEntrega.desde(Json j) {
    final codigo = j['codigo'];
    final qr = textoOpcional(j['contenidoQr']);
    final vence = j['venceEn'];
    if (codigo is! String ||
        !RegExp(r'^\d{8}$').hasMatch(codigo) ||
        qr == null ||
        vence is! String) {
      throw const FormatException('Contrato roto: código de entrega');
    }
    return CodigoDeEntrega(
      codigo: codigo,
      contenidoQr: qr,
      venceEn: DateTime.parse(vence),
    );
  }

  final String codigo;
  final String contenidoQr;
  final DateTime venceEn;

  /// «1234 5678»: en dos grupos se dicta y se copia mejor.
  String get enGrupos => '${codigo.substring(0, 4)} ${codigo.substring(4)}';

  /// El código es plata: que un registro o un error nunca lo escriba (regla 90.2.9).
  @override
  String toString() => 'CodigoDeEntrega(***)';
}

/// CU-167 · pide el código de una compra (`POST …/codigo-de-entrega`). Vive en memoria mientras la
/// hoja está abierta y nada más: el servidor solo guarda su hash, así que cada vez se pide uno
/// nuevo, que **anula** el anterior. Va SIN clave de idempotencia a propósito: el contrato la
/// rechaza, porque la respuesta quedaría guardada en claro.
final codigoDeEntregaProvider = FutureProvider.autoDispose
    .family<CodigoDeEntrega, String>((ref, compraId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await ref
            .read(dioProvider)
            .post<Json>(
              '/publicidad/compras/${Uri.encodeComponent(compraId)}/codigo-de-entrega',
            );
        return CodigoDeEntrega.desde(r.data!);
      } catch (e) {
        throw errorDeLaTienda(e);
      }
    });
