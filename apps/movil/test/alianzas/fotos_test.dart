import 'dart:async';
import 'dart:ui' as ui;

import 'package:aportaya_diseno/atomos/icono_de_categoria.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/alianzas/foto_de_la_oferta.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// Una imagen que llega cuando la prueba quiere.
class _Lenta extends ImageProvider<_Lenta> {
  final llegada = Completer<ui.Image>();

  @override
  Future<_Lenta> obtainKey(ImageConfiguration c) async => this;

  @override
  ImageStreamCompleter loadImage(_Lenta key, ImageDecoderCallback d) =>
      OneFrameImageStreamCompleter(
        llegada.future.then((i) => ImageInfo(image: i)),
      );
}

/// H1.S1.M4 · la foto ocupa su lugar desde el principio, tiene respaldo y se decodifica al ancho
/// que mide en pantalla.
void main() {
  Future<void> montar(
    WidgetTester t,
    String? url,
    ImageProvider imagen, {
    String? categoria,
  }) => t.pumpWidget(
    ProviderScope(
      overrides: [imagenDeLaTiendaProvider.overrideWithValue((_) => imagen)],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: Center(
          child: SizedBox(
            width: 160,
            child: FotoDeLaOferta(url: url, categoria: categoria),
          ),
        ),
      ),
    ),
  );

  testWidgets(
    'correcto: mide lo mismo antes y después de llegar, y entra con un fundido',
    (t) async {
      final lenta = _Lenta();
      await montar(t, '/a', lenta);
      await t.pump();
      expect(t.getSize(find.byType(FotoDeLaOferta)), const Size(160, 160));
      double opacidad() =>
          t.widget<AnimatedOpacity>(find.byType(AnimatedOpacity)).opacity;
      expect(opacidad(), 0);
      lenta.llegada.complete(
        await t.runAsync(() => createTestImage(width: 4, height: 3)),
      );
      await t.pumpAndSettle();
      expect(opacidad(), 1);
      expect(t.getSize(find.byType(FotoDeLaOferta)), const Size(160, 160));
    },
  );

  testWidgets(
    'sin foto: el ícono de su categoría, o el paquete si no se sabe',
    (t) async {
      for (final (categoria, icono) in [
        ('MASCOTAS', iconoDeCategoria('MASCOTAS')),
        ('CATEGORIA_NUEVA', iconoDeCategoriaDesconocida),
        (null, IconosDeMarca.inventario),
      ]) {
        await montar(t, null, _Lenta(), categoria: categoria);
        expect(find.byIcon(icono), findsOneWidget);
        expect(t.getSize(find.byType(FotoDeLaOferta)), const Size(160, 160));
      }
    },
  );

  testWidgets(
    'se decodifica al ancho en píxeles del teléfono, no al original',
    (t) async {
      t.view.devicePixelRatio = 3;
      addTearDown(t.view.reset);
      await montar(t, '/a', _Lenta());
      final imagen = t.widget<Image>(find.byType(Image)).image as ResizeImage;
      expect(imagen.width, 480);
      expect(imagen.height, isNull);
    },
  );

  testWidgets(
    'límite: sin foto; inválido: no se puede bajar → respaldo del mismo tamaño',
    (t) async {
      await montar(t, null, _Lenta());
      expect(find.byIcon(IconosDeMarca.inventario), findsOneWidget);
      expect(t.getSize(find.byType(FotoDeLaOferta)), const Size(160, 160));
      final rota = _Lenta();
      await montar(t, '/rota', rota);
      rota.llegada.completeError(StateError('sin red'));
      await t.pumpAndSettle();
      expect(find.byIcon(IconosDeMarca.inventario), findsOneWidget);
      expect(t.getSize(find.byType(FotoDeLaOferta)), const Size(160, 160));
    },
  );

  test(
    'una ruta del gateway se resuelve contra su origen; una absoluta queda igual',
    () {
      final c = ProviderContainer(
        overrides: [
          dioProvider.overrideWithValue(
            Dio(BaseOptions(baseUrl: 'https://api.ejemplo.invalid/api/v1')),
          ),
        ],
      );
      addTearDown(c.dispose);
      String url(String u) =>
          (c.read(imagenDeLaTiendaProvider)(u) as NetworkImage).url;
      expect(
        url('/api/v1/publicidad/imagenes/p1?v=2'),
        'https://api.ejemplo.invalid/api/v1/publicidad/imagenes/p1?v=2',
      );
      expect(url('https://otro.invalid/x.png'), 'https://otro.invalid/x.png');
    },
  );
}
