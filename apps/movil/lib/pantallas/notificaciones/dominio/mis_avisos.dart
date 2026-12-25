import 'package:aportaya_cliente_notificaciones/aportaya_cliente_notificaciones.dart'
    as api;
import 'package:dio/dio.dart';

import '../dominio.dart';

/// Una página de la bandeja y cuántos faltan leer en cada grupo.
typedef PaginaDeAvisos = ({
  List<Notificacion> avisos,
  int sinLeerDeCuenta,
  int sinLeerDePublicidad,
  CursorDeAvisos? siguiente,
});

typedef CursorDeAvisos = ({DateTime antesDe, String antesDeId});

/// CU-184 · la bandeja propia en el servidor. De quién es sale de la sesión: no se manda.
class MisAvisos {
  MisAvisos(this._dio) : _api = api.DefaultApi(_dio);

  final Dio _dio;

  final api.DefaultApi _api;

  Future<PaginaDeAvisos> pedir(
    GrupoDeAvisos grupo, {
    CursorDeAvisos? desde,
  }) async {
    // Sin el cliente generado: pone la fecha en la consulta como `DateTime.toString()`, con un
    // espacio en vez de la «T», y el servidor la rechaza (400).
    final r = await _dio.get<Map<String, dynamic>>(
      '/bandeja',
      queryParameters: {
        'grupo': _grupo(grupo).value,
        'antesDe': ?desde?.antesDe.toUtc().toIso8601String(),
        'antesDeId': ?desde?.antesDeId,
      },
    );
    final p = api.PaginaDeMisAvisos.fromJson(r.data!);
    final antesDe = p.proximoAntesDe;
    final antesDeId = p.proximoAntesDeId;
    return (
      avisos: [for (final a in p.items) _aviso(a)],
      sinLeerDeCuenta: p.sinLeerDeCuenta,
      sinLeerDePublicidad: p.sinLeerDePublicidad,
      siguiente: antesDe == null || antesDeId == null
          ? null
          : (antesDe: antesDe, antesDeId: antesDeId),
    );
  }

  Future<void> marcarLeido(String id) => _api.marcarMiAvisoLeido(avisoId: id);

  /// Marca los recibidos hasta [hasta]: uno que llegó después sigue sin leer.
  Future<void> marcarLeidos(GrupoDeAvisos grupo, DateTime hasta) =>
      _api.marcarMisAvisosLeidos(
        entradaLecturaDeAvisos: api.EntradaLecturaDeAvisos(
          hasta: hasta,
          grupo: _grupo(grupo),
        ),
      );

  static api.GrupoDeAvisos _grupo(GrupoDeAvisos g) => switch (g) {
    GrupoDeAvisos.cuenta => api.GrupoDeAvisos.CUENTA,
    GrupoDeAvisos.publicidad => api.GrupoDeAvisos.PUBLICIDAD,
  };

  static Notificacion _aviso(api.MiAviso a) => Notificacion(
    id: a.avisoId,
    titulo: a.titulo,
    detalle: a.detalle,
    cuando: a.recibidoEn,
    tono: a.grupo == api.GrupoDeAvisos.PUBLICIDAD ? 'marca' : 'info',
    leida: a.leido,
    ruta: a.ruta,
  );
}
