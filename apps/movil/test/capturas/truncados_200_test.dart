@Tags(['capturas'])
library;

import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/billetera/resumen_de_pasanakus.dart';
import 'package:aportaya_movil/pantallas/pasanaku/tarjeta_de_integrante.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// UX-M-14 (H8.S2.M9 / H12.S3.M7, EJEC-3z2): con el texto al 200 %, la fila «Estás en
/// 1 grupo · Ver mis grupos» de la billetera y el chip «Turno N» del integrante se
/// leen enteros (sin «…»), sin desborde y sin pisarse. Datos sintéticos.
/// Capturas en `docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/r9/capturas/`.
const _dir =
    '../../../../docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/r9/capturas';

const _tamanos = {
  '360': Size(360, 800),
  '768': Size(768, 1024),
  '1280': Size(1280, 900),
};

const _temas = {'claro': Brightness.light, 'oscuro': Brightness.dark};

List<String> _cortados(WidgetTester t, Finder dentro) => [
  for (final p in t.renderObjectList<RenderParagraph>(
    find.descendant(of: dentro, matching: find.byType(RichText)),
  ))
    if (p.didExceedMaxLines) p.text.toPlainText(),
];

/// Un párrafo más angosto que su palabra más ancha la parte a mitad de palabra
/// («Está / s en / 1 gr / upo»): no tiene `maxLines`, así que no cuenta como cortado.
bool _partidoAMitadDePalabra(RenderParagraph p) {
  var masAncha = 0.0;
  for (final palabra in p.text.toPlainText().split(' ')) {
    final medida = TextPainter(
      text: TextSpan(text: palabra, style: p.text.style),
      textScaler: p.textScaler,
      textDirection: TextDirection.ltr,
    )..layout();
    if (medida.width > masAncha) masAncha = medida.width;
    medida.dispose();
  }
  return p.size.width + 0.5 < masAncha;
}

void main() {
  setUpAll(cargarFuentesReales);

  for (final MapEntry(key: tema, value: brillo) in _temas.entries) {
    for (final MapEntry(key: ancho, value: tam) in _tamanos.entries) {
      testWidgets('fila de grupos $ancho $tema texto 200 %', (t) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [
            {
              'grupoId': 'g1',
              'participanteId': 'p-g1',
              'estado': 'ACTIVO',
              'nombreDelGrupo': 'Grupo de prueba',
            },
          ]),
        );
        // Sin el estado de aporte: «Estás en 1 grupo» (no dice «al día»).
        adaptador.onGet(
          '/aportes/participantes/p-g1/estado',
          (s) => s.reply(503, {'codigo': 'AP-SIS-503', 'trazaId': 't'}),
        );
        await montarParaCaptura(
          t,
          const Scaffold(
            body: SingleChildScrollView(
              padding: EdgeInsets.all(16),
              child: ResumenDePasanakus(),
            ),
          ),
          dio,
          brillo,
          tam,
          escalaDeTexto: 2,
        );
        await asentar(t);
        final texto = find.text('Estás en 1 grupo');
        expect(texto, findsOneWidget);
        expect(_cortados(t, find.byType(ResumenDePasanakus)), isEmpty);
        expect(
          _partidoAMitadDePalabra(t.renderObject<RenderParagraph>(texto)),
          isFalse,
          reason: '«Estás en 1 grupo» partido a mitad de palabra',
        );
        final fila = t.getRect(texto);
        final boton = t.getRect(find.byType(Boton));
        expect(
          fila.overlaps(boton),
          isFalse,
          reason: 'la fila y «Ver mis grupos» se pisan: $fila / $boton',
        );
        await fotoDeCaptura(t, '$_dir/fila-de-grupos-$ancho-$tema-200.png', '');
      });

      testWidgets('chip de turno $ancho $tema texto 200 %', (t) async {
        final (:dio, adaptador: _) = dioSimulado();
        await montarParaCaptura(
          t,
          Scaffold(
            body: SingleChildScrollView(
              padding: const EdgeInsets.all(16),
              child: TarjetaDeIntegrante(
                integrante: IntegranteDelGrupo(
                  numero: 12,
                  cupoId: 'cupo-12',
                  nombre: 'Integrante de prueba con nombre largo',
                  estado: IntegranteDelGrupoEstadoEnum.FIRMADO,
                  esOrganizador: false,
                  soyYo: false,
                  turno: 12,
                ),
              ),
            ),
          ),
          dio,
          brillo,
          tam,
          escalaDeTexto: 2,
        );
        await asentar(t);
        final chip = find.byKey(const ValueKey('turno-12'));
        expect(chip, findsOneWidget);
        expect(_cortados(t, chip), isEmpty);
        expect(
          find.descendant(of: chip, matching: find.text('Turno 12')),
          findsOneWidget,
        );
        // El chip no le roba el renglón al nombre («Inte…» a 360).
        // Medido en la columna que se le da al nombre (su ancho natural depende del
        // texto): con el chip al lado quedaba en un tercio de la tarjeta a 360.
        final nombre = t.getRect(
          find
              .ancestor(
                of: find.text('Integrante de prueba con nombre largo'),
                matching: find.byType(Column),
              )
              .first,
        );
        final tarjeta = t.getRect(find.byType(TarjetaDeIntegrante));
        expect(
          nombre.width,
          greaterThanOrEqualTo(tarjeta.width * 0.6),
          reason: 'nombre $nombre en tarjeta $tarjeta',
        );
        await fotoDeCaptura(t, '$_dir/chip-de-turno-$ancho-$tema-200.png', '');
      });
    }
  }
}
