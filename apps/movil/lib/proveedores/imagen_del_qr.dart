import 'dart:typed_data';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../infraestructura/imagen_de_la_tarjeta.dart';
import '../infraestructura/imagen_del_qr.dart';

/// Arma la imagen PNG del QR y devuelve su ruta. En pruebas se reemplaza por un doble
/// que no escribe en disco.
typedef ArmarImagenDelQr =
    Future<String> Function(String contenido, {String? titulo});

final imagenDelQrProvider = Provider<ArmarImagenDelQr>(
  (_) => guardarImagenDelQr,
);

/// Guarda la tarjeta de invitación ya convertida en PNG y devuelve su ruta (H7.S2.M2). En
/// pruebas se reemplaza por un doble que no escribe en disco.
typedef GuardarImagenDeLaTarjeta = Future<String> Function(Uint8List png);

final imagenDeLaTarjetaProvider = Provider<GuardarImagenDeLaTarjeta>(
  (_) => guardarImagenDeLaTarjeta,
);
