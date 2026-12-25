/// Por qué no hay ubicación del dispositivo.
enum MotivoSinUbicacion {
  permisoDenegado,
  permisoBloqueado,
  servicioApagado,
  sinSenal,
}

/// El resultado de pedir la ubicación: un punto en **cien milésimas de grado**
/// (enteros, ~1 m; nunca `double` fuera del adaptador) o el motivo de no tenerlo.
class LecturaDeUbicacion {
  const LecturaDeUbicacion.punto(this.latitud, this.longitud) : motivo = null;
  const LecturaDeUbicacion.sin(MotivoSinUbicacion this.motivo)
    : latitud = null,
      longitud = null;

  final int? latitud;
  final int? longitud;
  final MotivoSinUbicacion? motivo;
}

/// La ubicación actual por GPS, pedida solo cuando la persona elige mandarla.
abstract interface class UbicacionDelDispositivo {
  /// Pide el permiso si hace falta. **Nunca lanza**: sin permiso, sin servicio o
  /// sin señal devuelve el motivo, y la pantalla ofrece elegir el punto en el mapa.
  Future<LecturaDeUbicacion> leer();
}
