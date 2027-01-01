// Filas: t2-integracion H3.S5.M10 (Tienda y ficha del negocio con el servicio apagado).
// `correr.sh` detiene el contenedor de `publicidad` antes de esta prueba: el servicio está apagado de verdad.

import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_movil/pantallas/alianzas/rutas_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/alianzas/tarjeta_de_publicacion.dart';
import 'package:flutter_test/flutter_test.dart';

import '../telefono/_telefono.dart';
import '_emulador.dart';

const _socio = '5a5d0000-0000-4000-8000-0000000000a1';

void main() {
  recorrido(
    'tienda con el servicio apagado',
    ['emulador/tienda-apagada', 'emulador/negocio-apagado'],
    (t, filas) async {
      final [tienda, negocio] = filas;
      await entrar(t);
      for (final (fila, ruta) in [
        (tienda, rutaDeLaTienda),
        (negocio, '$rutaDeLaTienda/socios/$_socio'),
      ]) {
        irA(t, ruta);
        await esperar(t, find.byType(EstadoError), segundos: 90);
        await dejarPintar(t);
        expect(find.byType(TarjetaDePublicacion), findsNothing);
        fila.paso('apagado', detalle: textosVisibles().join(' / '));
        await fila.captura(t, 'apagado');
      }
    },
  );
}
