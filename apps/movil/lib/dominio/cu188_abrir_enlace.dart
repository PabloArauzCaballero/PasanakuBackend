import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'cliente.dart';

typedef EnlaceCorto = ({String via, String codigo});

/// CU-188 · A dónde lleva un enlace corto. Pregunta sin seguir la redirección, para que
/// la app decida si abre una pantalla suya o el navegador. `null`: no está disponible.
///
/// Sin reintento automático: cada pregunta cuenta como una apertura (CU-187).
final destinoDeEnlaceProvider = FutureProvider.autoDispose
    .family<Uri?, EnlaceCorto>((ref, enlace) async {
      try {
        final respuesta = await ref
            .read(dioProvider)
            .get<void>(
              '/enlaces/ir/${enlace.codigo}',
              queryParameters: enlace.via == 'q' ? {'via': 'qr'} : null,
              options: Options(
                followRedirects: false,
                validateStatus: (estado) => estado == 302 || estado == 404,
              ),
            );
        if (respuesta.statusCode != 302) return null;
        final destino = respuesta.headers.value('location');
        return destino == null ? null : Uri.tryParse(destino);
      } on DioException catch (e) {
        throw errorDeDominio(e);
      }
    }, retry: (_, _) => null);
