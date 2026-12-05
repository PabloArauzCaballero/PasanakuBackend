import 'package:geolocator/geolocator.dart';

import '../dominio/puertos/ubicacion_del_dispositivo.dart';

/// [UbicacionDelDispositivo] con `geolocator` (MIT, Baseflow). Precisión alta,
/// con plazo: sin señal en [plazo] se devuelve `sinSenal`, no se espera para siempre.
class UbicacionGeolocator implements UbicacionDelDispositivo {
  UbicacionGeolocator({this.plazo = const Duration(seconds: 10)});

  final Duration plazo;
  static const _escala = 100000;

  @override
  Future<LecturaDeUbicacion> leer() async {
    try {
      if (!await Geolocator.isLocationServiceEnabled()) {
        return const LecturaDeUbicacion.sin(MotivoSinUbicacion.servicioApagado);
      }
      var permiso = await Geolocator.checkPermission();
      if (permiso == LocationPermission.denied) {
        permiso = await Geolocator.requestPermission();
      }
      switch (permiso) {
        case LocationPermission.denied:
          return const LecturaDeUbicacion.sin(
            MotivoSinUbicacion.permisoDenegado,
          );
        case LocationPermission.deniedForever:
          return const LecturaDeUbicacion.sin(
            MotivoSinUbicacion.permisoBloqueado,
          );
        case LocationPermission.whileInUse:
        case LocationPermission.always:
        case LocationPermission.unableToDetermine:
          break;
      }
      final p = await Geolocator.getCurrentPosition(
        locationSettings: LocationSettings(timeLimit: plazo),
      );
      return LecturaDeUbicacion.punto(
        (p.latitude * _escala).round(),
        (p.longitude * _escala).round(),
      );
    } on Object {
      return const LecturaDeUbicacion.sin(MotivoSinUbicacion.sinSenal);
    }
  }
}
