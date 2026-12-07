@Tags(['capturas'])
library;

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_movil/pantallas/pasanaku/contrato_de_organizador.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/habilitacion_basica.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';
import 'rediseno/adaptador_por_contrato.dart';
import 'rediseno/inventario.dart';
import 'rediseno/matriz.dart';

/// UX-M-14 (H8.S2.M9 / H12.S3.M5–M8, EJEC-3z2): en toda pantalla con pie de acción, con
/// el texto al 200 % el pie entra al final del desplazamiento (no se come un cuarto de
/// la pantalla) y ahí se ve y se toca; con el texto al 100 % sigue fijo abajo, fuera
/// del desplazamiento. Sin desborde en ningún caso.
///
/// Cada pantalla se abre con la app real (enrutador y doble por contrato, ejemplo `ok`,
/// datos sintéticos) a 360/768/1280 × claro/oscuro. Con 200 % deja la captura del final
/// del desplazamiento en `docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/r9/capturas/`.
const _dir =
    '../../../../docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/r9/capturas';

const _tamanos = {
  '360': Size(360, 800),
  '768': Size(768, 1024),
  '1280': Size(1280, 900),
};

/// Las rutas del inventario cuyas pantallas tienen pie de acción (`CuerpoConPie`).
const _conPie = [
  'mfa',
  'subida',
  'recargar',
  'pedir-cupo',
  'invitar-numero',
  'retiro',
  'traspaso',
  'unirse',
  'verificacion-profunda',
  'contrasena',
];

/// Contrato de organizador SINTÉTICO (los textos no son el contrato real).
const _contrato = ContratoDeOrganizador(
  version: '1.0.0',
  titulo: 'Contrato de organizador (texto de prueba)',
  obligaciones:
      'Convocar a los integrantes, llevar el calendario y avisar de cada '
      'periodo. Texto sintético de prueba, largo a propósito para que el '
      'cuerpo ocupe más de una pantalla con la letra al doble.',
  causalesRescision:
      'Incumplir el reglamento del grupo o dejar de participar. Texto '
      'sintético de prueba.',
  limiteDeGrupos: 2,
  limiteDeMonto: '5000.00',
  habilitado: false,
);

Finder get _cuerpoConPie => find.byType(CuerpoConPie);

/// El botón del pie (el pie puede ser el botón mismo).
Finder _botonDelPie(WidgetTester t) => find.descendant(
  of: find.byWidget(t.widget<CuerpoConPie>(_cuerpoConPie).pie),
  matching: find.byType(Boton),
  matchRoot: true,
);

bool _pieEnElDesplazamiento(WidgetTester t) => find
    .descendant(
      of: find.descendant(of: _cuerpoConPie, matching: find.byType(Scrollable)),
      matching: find.byWidget(t.widget<CuerpoConPie>(_cuerpoConPie).pie),
      skipOffstage: false,
    )
    .evaluate()
    .isNotEmpty;

Future<void> _alFinal(WidgetTester t) async {
  await t.drag(
    find.descendant(of: _cuerpoConPie, matching: find.byType(Scrollable)).first,
    const Offset(0, -20000),
  );
  await t.pumpAndSettle();
}

Future<void> _verificar(
  WidgetTester t,
  String caso,
  double escala,
  String? captura,
) async {
  expect(_cuerpoConPie, findsOneWidget, reason: '$caso: tiene CuerpoConPie');
  expect(_botonDelPie(t), findsOneWidget, reason: '$caso: el pie tiene acción');
  if (escala > CuerpoConPie.escalaDePieDesplazable) {
    expect(
      _pieEnElDesplazamiento(t),
      isTrue,
      reason: '$caso: el pie va dentro del desplazamiento',
    );
    await _alFinal(t);
    expect(
      _botonDelPie(t).hitTestable(),
      findsOneWidget,
      reason: '$caso: al final la acción se ve y se toca',
    );
  } else {
    expect(
      _pieEnElDesplazamiento(t),
      isFalse,
      reason: '$caso: el pie queda fijo, fuera del desplazamiento',
    );
    expect(_botonDelPie(t).hitTestable(), findsOneWidget, reason: caso);
  }
  if (captura != null) {
    await fotoDeCaptura(t, captura, caso);
  } else {
    expect(t.takeException(), isNull, reason: '$caso: sin desborde');
  }
}

void main() {
  setUpAll(cargarFuentesReales);

  for (final nombre in _conPie) {
    final p = pantallasDeCaptura.firstWhere((p) => p.nombre == nombre);
    for (final MapEntry(key: tema, value: brillo) in temasDeCaptura.entries) {
      for (final MapEntry(key: ancho, value: tam) in _tamanos.entries) {
        for (final escala in [1.0, 2.0]) {
          final caso = '$nombre $ancho $tema texto ${(escala * 100).round()} %';
          testWidgets(caso, (t) async {
            t.platformDispatcher.textScaleFactorTestValue = escala;
            addTearDown(t.platformDispatcher.clearAllTestValues);
            final (_, salir) = await montarRuta(
              t,
              p,
              EstadoDeCaptura.datos,
              tam,
              brillo,
            );
            await _verificar(
              t,
              caso,
              escala,
              escala == 2.0 ? '$_dir/$nombre-$ancho-$tema-200.png' : null,
            );
            await salir();
          });
        }
      }
    }
  }

  for (final MapEntry(key: tema, value: brillo) in temasDeCaptura.entries) {
    for (final MapEntry(key: ancho, value: tam) in _tamanos.entries) {
      for (final escala in [1.0, 2.0]) {
        final caso =
            'contrato-de-organizador $ancho $tema texto ${(escala * 100).round()} %';
        testWidgets(caso, (t) async {
          final (:dio, adaptador: _) = dioSimulado();
          await montarParaCaptura(
            t,
            Scaffold(
              body: ContratoDeOrganizadorVista(
                contrato: _contrato,
                onAceptado: () {},
              ),
            ),
            dio,
            brillo,
            tam,
            escalaDeTexto: escala,
          );
          await t.pumpAndSettle();
          await _verificar(
            t,
            caso,
            escala,
            escala == 2.0
                ? '$_dir/contrato-de-organizador-$ancho-$tema-200.png'
                : null,
          );
        });
      }
    }
  }
}
