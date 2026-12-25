import 'modelo.dart';

export 'modelo.dart';

/// Lectura **estricta** de las respuestas de `conversaciones.yaml` 0.1.0.
///
/// No es el cliente generado (brecha B1 del PLAN del lote): los DTO se escriben contra
/// el YAML congelado y la prueba de contrato los lee desde los ejemplos del simulado,
/// que salen del mismo YAML. Un campo obligatorio ausente o un valor fuera de un
/// enumerado lanza `FormatException`: preferimos un error que se ve a un chat que
/// muestra cosas inventadas.
typedef Json = Map<String, Object?>;

T _req<T>(Json j, String clave) {
  final v = j[clave];
  if (v is T) return v;
  throw FormatException('Contrato roto: «$clave» falta o no es $T');
}

T? _opc<T>(Json j, String clave) {
  final Object? v = j[clave];
  if (v == null) return null;
  if (v is T) return v as T;
  throw FormatException('Contrato roto: «$clave» no es $T');
}

DateTime _fecha(Json j, String clave) => DateTime.parse(_req<String>(j, clave));

DateTime? _fechaOpc(Json j, String clave) {
  final t = _opc<String>(j, clave);
  return t == null ? null : DateTime.parse(t);
}

Adjunto adjuntoDesde(Json j) => Adjunto(
  adjuntoId: _req<String>(j, 'adjuntoId'),
  tipoDetectado: _req<String>(j, 'tipoDetectado'),
  bytes: _req<int>(j, 'bytes'),
  duracionMs: _opc<int>(j, 'duracionMs'),
  ancho: _opc<int>(j, 'ancho'),
  alto: _opc<int>(j, 'alto'),
);

Ubicacion ubicacionDesde(Json j) {
  final punto = Coordenada.desdeTexto(
    _req<String>(j, 'latitud'),
    _req<String>(j, 'longitud'),
  );
  if (punto == null) throw const FormatException('Contrato roto: ubicación');
  return Ubicacion(punto: punto, etiqueta: _opc<String>(j, 'etiqueta'));
}

Json ubicacionAJson(Ubicacion u) => {
  'latitud': u.punto.latitud,
  'longitud': u.punto.longitud,
  if (u.etiqueta != null && u.etiqueta!.trim().isNotEmpty)
    'etiqueta': u.etiqueta!.trim(),
};

Mensaje mensajeDesde(Json j) {
  final adjunto = _opc<Json>(j, 'adjunto');
  final ubicacion = _opc<Json>(j, 'ubicacion');
  return Mensaje(
    mensajeId: _req<String>(j, 'mensajeId'),
    conversacionId: _req<String>(j, 'conversacionId'),
    secuencia: _req<int>(j, 'secuencia'),
    version: _req<int>(j, 'version'),
    idCliente: _opc<String>(j, 'idCliente'),
    lado: Lado.desde(_req<String>(j, 'lado')),
    esMio: _req<bool>(j, 'esMio'),
    tipo: TipoMensaje.desde(_req<String>(j, 'tipo')),
    texto: _opc<String>(j, 'texto'),
    adjunto: adjunto == null ? null : adjuntoDesde(adjunto),
    ubicacion: ubicacion == null ? null : ubicacionDesde(ubicacion),
    estado: EstadoMensaje.desde(_req<String>(j, 'estado')),
    entregado: _opc<bool>(j, 'entregado') ?? false,
    visto: _opc<bool>(j, 'visto') ?? false,
    reacciones: [
      for (final r in _req<List<Object?>>(j, 'reacciones').cast<Json>())
        ConteoDeReaccion(
          Reaccion.desde(_req<String>(r, 'reaccion')),
          _req<int>(r, 'cantidad'),
          mia: _req<bool>(r, 'mia'),
        ),
    ],
    enviadoEn: _fecha(j, 'enviadoEn'),
  );
}

PreferenciasDeConversacion preferenciasDesde(Json j) =>
    PreferenciasDeConversacion(
      silencio: Silencio.desde(_req<String>(j, 'silencio')),
      silenciadaHasta: _fechaOpc(j, 'silenciadaHasta'),
      vistoDesactivado: _req<bool>(j, 'vistoDesactivado'),
    );

Conversacion conversacionDesde(Json j) {
  final silencio = _opc<Json>(j, 'silencio');
  final ultimo = _opc<Json>(j, 'ultimoMensaje');
  return Conversacion(
    conversacionId: _req<String>(j, 'conversacionId'),
    socioId: _req<String>(j, 'socioId'),
    nombreSocio: _req<String>(j, 'nombreSocio'),
    logoSocioUrl: _opc<String>(j, 'logoSocioUrl'),
    publicacionOrigenId: _opc<String>(j, 'publicacionOrigenId'),
    nombreCliente: _req<String>(j, 'nombreCliente'),
    miLado: Lado.desde(_req<String>(j, 'miLado')),
    activa: _req<String>(j, 'estado') == 'ACTIVA',
    bloqueadaPorMi: _req<bool>(j, 'bloqueadaPorMi'),
    bloqueadaPorElOtroLado: _req<bool>(j, 'bloqueadaPorElOtroLado'),
    preferencias: silencio == null
        ? const PreferenciasDeConversacion()
        : preferenciasDesde(silencio),
    ultimaSecuencia: _req<int>(j, 'ultimaSecuencia'),
    ultimaVersion: _req<int>(j, 'ultimaVersion'),
    noLeidos: _req<int>(j, 'noLeidos'),
    ultimoMensaje: ultimo == null ? null : mensajeDesde(ultimo),
    ultimoMensajeEn: _fechaOpc(j, 'ultimoMensajeEn'),
    creadaEn: _fecha(j, 'creadaEn'),
  );
}

PaginaDeMensajes paginaDeMensajesDesde(Json j) => PaginaDeMensajes(
  [
    for (final m in _req<List<Object?>>(j, 'elementos').cast<Json>())
      mensajeDesde(m),
  ],
  hayAnteriores: _req<bool>(j, 'hayAnteriores'),
  hayPosteriores: _req<bool>(j, 'hayPosteriores'),
);

EventoDeConversacion eventoDesde(Json j) {
  final mensaje = _opc<Json>(j, 'mensaje');
  return EventoDeConversacion(
    conversacionId: _req<String>(j, 'conversacionId'),
    version: _req<int>(j, 'version'),
    tipo: TipoEvento.desde(_req<String>(j, 'tipoEvento')),
    mensajeId: _opc<String>(j, 'mensajeId'),
    mensaje: mensaje == null ? null : mensajeDesde(mensaje),
    datos: _opc<Json>(j, 'datos') ?? const {},
    ocurridoEn: _fecha(j, 'ocurridoEn'),
  );
}

/// `PaginaDeEventos`: los eventos y la última versión del feed.
({List<EventoDeConversacion> eventos, int ultimaVersion}) paginaDeEventosDesde(
  Json j,
) => (
  eventos: [
    for (final e in _req<List<Object?>>(j, 'elementos').cast<Json>())
      eventoDesde(e),
  ],
  ultimaVersion: _req<int>(j, 'ultimaVersion'),
);
