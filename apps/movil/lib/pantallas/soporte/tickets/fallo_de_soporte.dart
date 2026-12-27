import 'package:aportaya_diseno/errores.dart';
import 'package:dio/dio.dart';

import '../../../dominio/errores.dart';
import '../../../proveedores/idempotencia.dart';
import '../../conversaciones/dominio/fallos.dart' show ConEstadoHttp;

/// Qué decir por cada código de CU-160. Lo que no está acá usa el texto general de la
/// app por estado HTTP: el mensaje crudo del servidor no se muestra nunca (95.2.3).
const _porCodigo = {
  'AP-CU160-01':
      'Ya tenés varios tickets abiertos. Seguí por uno de ellos o cerrá los que ya no necesitás.',
  'AP-CU160-02': 'Escribí un mensaje o adjuntá una foto.',
  'AP-CU160-03':
      'Este ticket ya está cerrado. Si necesitás algo más, abrí uno nuevo.',
  'AP-CU160-04':
      'Mandaste muchos mensajes seguidos. Esperá un momento y probá de nuevo.',
  'AP-CU160-05': 'La foto tiene que ser JPG, PNG o WebP y pesar hasta 10 MB.',
  'AP-CU160-06': 'Esa foto ya no está disponible. Elegila de nuevo.',
  'AP-CU160-10': 'Ya calificaste esta atención.',
  'AP-CU160-11':
      'Vas a poder calificar cuando te hayamos contestado y el ticket esté cerrado.',
  'AP-CU162-04':
      'Este ticket no se puede cerrar todavía: primero resolvemos el reclamo del negocio.',
  'AP-CU160-07':
      'No pudimos guardar la foto. Probá de nuevo en un momento, o mandá solo el texto.',
  'AP-CU160-08':
      'No pudimos mandarlo. Volvé a tus tickets, entrá de nuevo y escribilo otra vez.',
  'AP-CU160-09':
      'Llegaste al máximo de tickets nuevos por hoy. Podés seguir escribiendo en los que ya abriste.',
};

const _rutaDeTicket = '/tickets/';

/// El único error que sale de la capa de datos de soporte.
class FalloDeSoporte implements Exception, ErrorPresentable, ConEstadoHttp {
  const FalloDeSoporte(
    this.mensaje, {
    this.estadoHttp,
    this.codigo,
    this.trazaId,
    this.sinConexion = false,
    this.definitivo = false,
  });

  /// Para lo que no vino del servidor (respuesta ilegible, un archivo que ya no está):
  /// también se dice, en vez de apagar el girador como si hubiera salido bien.
  static FalloDeSoporte de(Object e) =>
      e is FalloDeSoporte ? e : const FalloDeSoporte(noSalio);

  static const noSalio =
      'No pudimos hacerlo. Lo que escribiste sigue acá: probá de nuevo.';

  factory FalloDeSoporte.desde(DioException e) {
    final traducido = e.error;
    final estado = e.response?.statusCode;
    final definitivo = esRechazoDefinitivo(e);
    if (traducido is! ErrorDeApi) {
      final p = traducido is ErrorPresentable ? traducido : null;
      return FalloDeSoporte(
        p?.mensaje ?? mensajeDe('', estado: estado),
        estadoHttp: estado,
        trazaId: p?.trazaId,
        sinConexion: p?.sinConexion ?? estado == null,
        definitivo: definitivo,
      );
    }
    final propio = switch (estado) {
      404 when e.requestOptions.path.contains(_rutaDeTicket) =>
        'No encontramos ese ticket entre los tuyos.',
      413 => _porCodigo['AP-CU160-05'],
      // Hay dos topes con 429: por minuto y por día. El del borde llega sin código propio.
      429 => _porCodigo[traducido.codigo] ?? _porCodigo['AP-CU160-04'],
      _ => _porCodigo[traducido.codigo],
    };
    return FalloDeSoporte(
      propio ?? traducido.mensaje,
      estadoHttp: estado,
      codigo: traducido.codigo,
      trazaId: traducido.trazaId,
      definitivo: definitivo,
    );
  }

  @override
  final String mensaje;
  @override
  final int? estadoHttp;
  final String? codigo;
  @override
  final String? trazaId;
  @override
  final bool sinConexion;

  /// El servidor dijo que no: repetir lo mismo no cambia nada y se puede corregir.
  final bool definitivo;

  @override
  String toString() => 'FalloDeSoporte($estadoHttp, $codigo)';
}
