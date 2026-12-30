import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';
import 'capturas_del_expediente.dart';

/// CU-02 · el pedido del nivel más alto, el que necesita quien representa a un negocio.
enum SituacionDelNivel {
  noDisponible('NO_DISPONIBLE'),
  requiereVerificacion('REQUIERE_VERIFICACION'),
  disponible('DISPONIBLE'),
  enRevision('EN_REVISION'),
  aprobada('APROBADA'),
  rechazada('RECHAZADA');

  const SituacionDelNivel(this.valorApi);
  final String valorApi;

  /// Un valor que esta app no conoce no ofrece nada.
  static SituacionDelNivel desde(Object? valor) =>
      values.firstWhere((s) => s.valorApi == valor, orElse: () => noDisponible);
}

class NivelCompleto {
  const NivelCompleto({
    required this.situacion,
    this.verificacionId,
    this.motivoRechazo,
    this.fotos = const [],
  });

  factory NivelCompleto.desde(Map<String, dynamic> json) => NivelCompleto(
    situacion: SituacionDelNivel.desde(json['situacion']),
    verificacionId: json['verificacionId'] as String?,
    motivoRechazo: json['motivoRechazo'] as String?,
    fotos: [...?(json['fotos'] as List?)?.cast<String>()],
  );

  final SituacionDelNivel situacion;
  final String? verificacionId;
  final String? motivoRechazo;
  final List<String> fotos;

  /// La prueba de vida de este pedido que todavía no llegó.
  List<CaraDelCarril> get faltan => [
    for (final cara in CaraDelCarril.values)
      if (!cara.esDocumento && !fotos.contains(cara.valorApi)) cara,
  ];
}

String _ruta(String usuarioId) =>
    '/usuarios/$usuarioId/verificacion/nivel-completo';

/// `null` sin sesión.
final nivelCompletoProvider = FutureProvider.autoDispose<NivelCompleto?>((
  ref,
) async {
  ref.watch(generacionDeSesionProvider);
  final usuarioId = await ref.read(sesionProvider).usuarioId();
  if (usuarioId == null) return null;
  try {
    final r = await ref
        .read(dioProvider)
        .get<Map<String, dynamic>>(_ruta(usuarioId));
    return NivelCompleto.desde(r.data!);
  } on DioException catch (e) {
    throw errorDeDominio(e);
  }
});

/// Pide el nivel. Repetirlo con el pedido abierto no abre otro: lo garantiza el servidor.
final pedirNivelCompletoProvider = Provider<Future<void> Function()>(
  (ref) => () async {
    final usuarioId = await ref.read(sesionProvider).usuarioId();
    if (usuarioId == null) return;
    try {
      await ref.read(dioProvider).post<Object?>(_ruta(usuarioId));
    } on DioException catch (e) {
      throw errorDeDominio(e);
    }
  },
);
