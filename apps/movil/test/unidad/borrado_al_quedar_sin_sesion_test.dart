import 'dart:typed_data';

import 'package:aportaya_movil/dominio/puertos/entrega_de_archivo.dart';
import 'package:aportaya_movil/proveedores/entrega_de_archivo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

class _Entrega implements EntregaDeArchivo {
  var borrados = 0;

  @override
  Future<bool> entregar({
    required String nombre,
    required String tipo,
    required Uint8List bytes,
  }) async => true;

  @override
  Future<void> descartar() async => borrados++;
}

void main() {
  test(
    'si la sesión vence sin pasar por «cerrar sesión», se borra lo compartido',
    () async {
      final entrega = _Entrega();
      final caja = ProviderContainer(
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          entregaDeArchivoProvider.overrideWithValue(entrega),
        ],
      );
      addTearDown(caja.dispose);
      final sesion = caja.read(sesionProvider);
      await sesion.abrir(acceso: 'una');
      await Future<void>.delayed(Duration.zero);
      expect(entrega.borrados, 0);

      // Lo que hace el cliente cuando el servidor rechaza el refresco.
      await sesion.cerrar(motivo: MotivoDeSalida.cerrada);
      await Future<void>.delayed(Duration.zero);
      expect(entrega.borrados, 1);
    },
  );
}
