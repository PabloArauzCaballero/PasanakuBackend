import 'dart:async';
import 'dart:typed_data';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/reproduccion.dart';

/// Doble declarado del reproductor (regla 65): sin audio en Linux.
class ReproductorFalso implements ReproductorDeAudios {
  final _estados = StreamController<EstadoDeReproduccion>.broadcast();
  final cargados = <(int, String)>[];
  int veces = 0;
  Object? falla;
  int pausas = 0;

  @override
  Stream<EstadoDeReproduccion> get estados => _estados.stream;

  @override
  Future<void> cargar(Uint8List bytes, {required String tipo}) async {
    if (falla case final f?) throw f;
    cargados.add((bytes.length, tipo));
    return seguir();
  }

  @override
  Future<void> seguir() async {
    veces++;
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
