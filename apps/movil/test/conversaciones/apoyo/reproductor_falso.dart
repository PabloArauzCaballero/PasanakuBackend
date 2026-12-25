import 'dart:async';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/reproduccion.dart';

/// Doble declarado del reproductor (regla 65): sin audio en Linux.
class ReproductorFalso implements ReproductorDeAudios {
  final _estados = StreamController<EstadoDeReproduccion>.broadcast();
  final urls = <Uri>[];
  int pausas = 0;

  @override
  Stream<EstadoDeReproduccion> get estados => _estados.stream;

  @override
  Future<void> reproducir(Uri url) async {
    urls.add(url);
    _estados.add(
      const EstadoDeReproduccion(
        reproduciendo: true,
        posicion: Duration(seconds: 21),
      ),
    );
  }

  @override
  Future<void> pausar() async {
    pausas++;
    _estados.add(const EstadoDeReproduccion());
  }

  @override
  Future<void> cerrar() => _estados.close();
}
