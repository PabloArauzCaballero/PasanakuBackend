@Tags(['capturas'])
library;

import 'package:aportaya_movil/pantallas/identidad/dominio/estado_recuperacion_asistida.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/recuperacion_asistida.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_frenar_recuperacion.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_recuperacion_asistida.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// CU-09 §4b: recuperar con ayuda, y el freno de la dueña, en tres anchos, dos temas y texto al 130 %, en cada estado. No son
/// goldens de comparación: se escriben con `--update-goldens` para mirarlas.
const _salida =
    '../../../../docs/trabajo/2026-12-25-e17-acceso-personas/evidencia/capturas';

class _Fijo extends AsistidaNotifier {
  _Fijo(this._estado);
  final EstadoAsistida _estado;
  @override
  EstadoAsistida build() => _estado;
}

SeguimientoAsistido _seg(String estado, {DateTime? desde}) =>
    SeguimientoAsistido(
      estado: estado,
      fotos: const {FotoDeRecuperacion.anverso},
      habilitadaDesde: desde,
      resuelvenAntesDe: desde,
      faltanVerla: 1,
    );

final _desde = DateTime.utc(2026, 12, 26, 14, 30);
final _estados = <String, EstadoAsistida>{
  'asistida-abriendo': const EstadoAsistida(),
  'asistida-datos': const EstadoAsistida(paso: PasoAsistido.datos),
  'asistida-datos-error': const EstadoAsistida(
    paso: PasoAsistido.datos,
    error: 'No pudimos conectarnos. Revisá tu conexión e intentá de nuevo.',
  ),
  'asistida-codigo': const EstadoAsistida(
    paso: PasoAsistido.codigo,
    correoNuevo: 'persona@ejemplo.test',
  ),
  'asistida-fotos': EstadoAsistida(
    paso: PasoAsistido.fotos,
    seguimiento: _seg('FOTOS_PENDIENTES'),
    subiendo: FotoDeRecuperacion.reverso,
  ),
  for (final e in [
    'EN_REVISION',
    'EN_VIVO',
    'EN_ESPERA',
    'LISTA',
    'RECHAZADA',
    'VENCIDA',
  ])
    'asistida-${e.toLowerCase().replaceAll('_', '-')}': EstadoAsistida(
      paso: PasoAsistido.seguimiento,
      seguimiento: _seg(e, desde: _desde),
    ),
};

void main() {
  setUpAll(cargarFuentesReales);

  for (final MapEntry(key: nombreTam, value: tam) in tamanosDeCaptura.entries) {
    for (final brillo in Brightness.values) {
      for (final MapEntry(key: nombre, value: estado) in _estados.entries) {
        final tema = brillo == Brightness.dark ? 'oscuro' : 'claro';
        testWidgets('$nombre · $nombreTam · $tema', (t) async {
          final (:dio, adaptador: _) = dioSimulado();
          await montarParaCaptura(
            t,
            const PantallaDeRecuperacionAsistida(),
            dio,
            brillo,
            tam,
            extra: [asistidaProvider.overrideWith(() => _Fijo(estado))],
          );
          await t.pump(const Duration(milliseconds: 600));
          await fotoDeCaptura(
            t,
            '$_salida/$nombre-$nombreTam-$tema.png',
            nombre,
          );
          await t.pumpWidget(const SizedBox());
        });
      }
      for (final (nombre, desde) in [
        ('freno', _desde),
        ('freno-nada', null),
        ('freno-equipo', _desde),
      ]) {
        final tema = brillo == Brightness.dark ? 'oscuro' : 'claro';
        testWidgets('$nombre · $nombreTam · $tema', (t) async {
          final (:dio, :adaptador) = dioSimulado();
          adaptador.onPost(
            '/cuenta/recuperacion-asistida/freno',
            (r) => r.reply(200, {
              'frenadas': 1,
              'pasoAlEquipo': true,
              'resuelvenAntesDe': '2027-01-01T14:30:00Z',
            }),
          );
          await montarParaCaptura(
            t,
            const PantallaDeFrenarRecuperacion(),
            dio,
            brillo,
            tam,
            extra: [
              recuperacionEnEsperaProvider.overrideWith((_) async => desde),
            ],
          );
          // La respuesta llega en un cuadro y recién ahí empieza la entrada del dibujo.
          await t.pump();
          await t.pump(const Duration(milliseconds: 600));
          await t.pump(const Duration(milliseconds: 600));
          if (nombre == 'freno-equipo') {
            await t.tap(find.text('No fui yo: frenarla'));
            await t.pump(const Duration(milliseconds: 100));
            await t.pump(const Duration(milliseconds: 600));
            await t.pump(const Duration(milliseconds: 600));
          }
          await fotoDeCaptura(
            t,
            '$_salida/$nombre-$nombreTam-$tema.png',
            nombre,
          );
          await t.pumpWidget(const SizedBox());
        });
      }
    }
  }
}
