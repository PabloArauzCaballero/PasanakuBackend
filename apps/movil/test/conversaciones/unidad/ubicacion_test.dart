import 'dart:async';

import 'package:aportaya_movil/dominio/puertos/ubicacion_del_dispositivo.dart';
import 'package:aportaya_movil/infraestructura/ubicacion_geolocator.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/coordenada.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:geolocator/geolocator.dart';

/// El adaptador real de `geolocator` contra una plataforma falsa (doble declarado,
/// regla 65): sin GPS en Linux.
class _PlataformaFalsa extends GeolocatorPlatform {
  bool servicio = true;
  LocationPermission permiso = LocationPermission.whileInUse;
  LocationPermission alPedir = LocationPermission.whileInUse;
  Object? fallo;
  ({double lat, double lon}) punto = (lat: -16.495543, lon: -68.133623);
  int pedidos = 0;

  @override
  Future<bool> isLocationServiceEnabled() async => servicio;
  @override
  Future<LocationPermission> checkPermission() async => permiso;
  @override
  Future<LocationPermission> requestPermission() async {
    pedidos++;
    return alPedir;
  }

  @override
  Future<Position> getCurrentPosition({
    LocationSettings? locationSettings,
  }) async {
    final f = fallo;
    if (f != null) throw f;
    return Position(
      latitude: punto.lat,
      longitude: punto.lon,
      timestamp: DateTime.utc(2026, 12, 5),
      accuracy: 5,
      altitude: 0,
      altitudeAccuracy: 0,
      heading: 0,
      headingAccuracy: 0,
      speed: 0,
      speedAccuracy: 0,
    );
  }
}

void main() {
  late _PlataformaFalsa p;
  setUp(() => GeolocatorPlatform.instance = p = _PlataformaFalsa());

  Future<LecturaDeUbicacion> leer() => UbicacionGeolocator().leer();

  group('correcto', () {
    test(
      'con permiso: punto en cien milésimas → texto de 5 decimales',
      () async {
        final l = await leer();
        expect(l.motivo, isNull);
        final c = Coordenada.desdeCienMilesimas(l.latitud!, l.longitud!)!;
        expect(c.latitud, '-16.49554');
        expect(c.longitud, '-68.13362');
      },
    );

    test('permiso pendiente: lo pide una vez y, concedido, lee', () async {
      p.permiso = LocationPermission.denied;
      final l = await leer();
      expect(p.pedidos, 1);
      expect(l.latitud, isNotNull);
    });
  });

  group('límite', () {
    test('el polo y el antimeridiano entran', () async {
      p.punto = (lat: 90, lon: -180);
      final l = await leer();
      expect(Coordenada.desdeCienMilesimas(l.latitud!, l.longitud!), isNotNull);
    });

    test('fuera de rango no es coordenada', () {
      expect(Coordenada.desdeCienMilesimas(9000001, 0), isNull);
    });
  });

  group('inválido: nunca lanza, devuelve el motivo', () {
    test('negado → permisoDenegado', () async {
      p
        ..permiso = LocationPermission.denied
        ..alPedir = LocationPermission.denied;
      expect((await leer()).motivo, MotivoSinUbicacion.permisoDenegado);
    });

    test(
      'negado para siempre → permisoBloqueado (sin volver a pedir)',
      () async {
        p.permiso = LocationPermission.deniedForever;
        expect((await leer()).motivo, MotivoSinUbicacion.permisoBloqueado);
        expect(p.pedidos, 0);
      },
    );

    test('servicio apagado', () async {
      p.servicio = false;
      expect((await leer()).motivo, MotivoSinUbicacion.servicioApagado);
    });

    test('sin señal (vence el plazo) → sinSenal', () async {
      p.fallo = TimeoutException('sin señal');
      expect((await leer()).motivo, MotivoSinUbicacion.sinSenal);
    });
  });
}
