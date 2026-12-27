import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import 'cu15_emitir_extracto.dart';

/// CU-15 · el archivo del extracto, tal como lo arma el servidor.
enum FormatoDeExtracto {
  pdf('PDF', 'application/pdf'),
  csv('CSV', 'text/csv');

  const FormatoDeExtracto(this.codigo, this.tipo);
  final String codigo;
  final String tipo;
}

/// «2026-11-30»: el contrato pide un día, sin hora. Se escribe con el día que la persona
/// eligió; pasarlo por UTC lo corre.
String diaDelContrato(DateTime d) =>
    '${d.year.toString().padLeft(4, '0')}-'
    '${d.month.toString().padLeft(2, '0')}-'
    '${d.day.toString().padLeft(2, '0')}';

String nombreDelExtracto(ParametrosExtracto p, FormatoDeExtracto f) =>
    'extracto-aportaya-${diaDelContrato(p.desde)}-a-${diaDelContrato(p.hasta)}'
    '.${f.name}';

typedef DescargarExtracto =
    Future<Uint8List> Function(ParametrosExtracto p, FormatoDeExtracto f);

/// Cada descarga emite un documento con su propio código. Repetirla no mueve plata, y por
/// eso no lleva `Idempotency-Key`. Va por el `Dio` de la app y no por el cliente generado,
/// que espera JSON.
final descargarExtractoProvider = Provider<DescargarExtracto>((ref) {
  return (p, f) async {
    try {
      final r = await ref
          .read(dioProvider)
          .post<List<int>>(
            '/extractos',
            data: {
              'cuentaBilleteraId': p.cuentaId,
              'desde': diaDelContrato(p.desde),
              'hasta': diaDelContrato(p.hasta),
              'formato': f.codigo,
            },
            options: Options(
              responseType: ResponseType.bytes,
              // Un PDF largo tarda más que un pedido común: el servidor corta al minuto.
              receiveTimeout: const Duration(seconds: 75),
              headers: {'Accept': '${f.tipo}, application/json'},
            ),
          );
      return Uint8List.fromList(r.data!);
    } catch (e) {
      throw errorDeDominio(e);
    }
  };
});
