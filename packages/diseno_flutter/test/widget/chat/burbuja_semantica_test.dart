import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:aportaya_diseno/organismos/chat/reproductor_de_audio.dart';
import 'package:aportaya_diseno/organismos/chat/tarjeta_de_ubicacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

/// Revisión R0 de #640, hallazgo 2: el lector de pantalla tiene que llegar al
/// contenido (audio, ubicación) que va dentro de la burbuja, y la etiqueta de la
/// burbuja dice de qué tipo es.
void main() {
  testWidgets('el audio dentro de la burbuja se puede reproducir con lector', (
    t,
  ) async {
    final h = t.ensureSemantics();
    var toques = 0;
    await t.pumpWidget(
      conTema(
        BurbujaDeMensaje(
          esMia: false,
          hora: '10:42',
          descripcion: 'Audio de 0:42',
          contenido: ReproductorDeAudio(
            duracion: '0:42',
            onAlternar: () => toques++,
          ),
          estado: null,
        ),
      ),
    );
    final boton = find.descendant(
      of: find.byType(BurbujaDeMensaje),
      matching: find.byTooltip('Reproducir audio de 0:42'),
    );
    expect(
      t.getSemantics(boton),
      containsSemantics(
        tooltip: 'Reproducir audio de 0:42',
        isButton: true,
        hasTapAction: true,
      ),
    );
    expect(
      find.bySemanticsLabel('Socio. Audio de 0:42. 10:42'),
      findsOneWidget,
    );
    await t.tap(boton);
    expect(toques, 1);
    h.dispose();
  });

  testWidgets(
    'la ubicación dentro de la burbuja se lee y sus salidas también',
    (t) async {
      final h = t.ensureSemantics();
      await t.pumpWidget(
        conTema(
          BurbujaDeMensaje(
            esMia: true,
            hora: '9:00',
            descripcion: 'Ubicación',
            contenido: TarjetaDeUbicacion(
              coordenadas: '-16.50000, -68.15000',
              etiqueta: 'Plaza',
              vistaPrevia: const SizedBox.expand(),
              onAbrirGoogleMaps: () {},
            ),
            estado: EstadoDeEnvio.enviado,
          ),
        ),
      );
      Finder dentro(String l) => find.descendant(
        of: find.byType(BurbujaDeMensaje),
        matching: find.bySemanticsLabel(l),
      );
      expect(dentro('Mapa de Plaza'), findsOneWidget);
      expect(
        t.getSemantics(dentro('Abrir en Google Maps')),
        containsSemantics(isButton: true, hasTapAction: true),
      );
      expect(
        find.bySemanticsLabel(
          'Vos. Ubicación. 9:00. ${EstadoDeEnvio.enviado.texto}',
        ),
        findsOneWidget,
      );
      h.dispose();
    },
  );
}
