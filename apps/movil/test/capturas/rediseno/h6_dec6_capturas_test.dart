@Tags(['capturas'])
library;

import 'package:aportaya_cliente_transparencia/aportaya_cliente_transparencia.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/dominio/cu09_baja_propia.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_baja.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu73_verificar_transparencia.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/libro_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_transparencia.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_traspaso.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import '../ayudas_de_captura.dart';

/// Evidencia visual de la sesión dec6 (2026-12-10): H6.S2.M6 libro del grupo, H6.S2.M8 traspaso
/// lado a lado y H6.S4.M3 baja propia. Se generan con `--update-goldens`; no son goldens de
/// comparación. Datos SINTÉTICOS; el libro y la baja corren contra DOBLES del contrato.
const _salida =
    '../../../../../docs/trabajo/2026-12-10-dec6-rediseno-h6/evidencia/capturas';

const _g = '11111111-1111-4111-8111-111111111111';
const _cupo = '22222222-2222-4222-8222-222222222222';

Map<String, dynamic> _i(
  int n, {
  String? cupo,
  String? usuario,
  String? nombre,
  String estado = 'FIRMADO',
  bool yo = false,
  int? turno,
}) => {
  'numero': n,
  'cupoId': ?cupo,
  'usuarioId': usuario,
  'nombre': nombre,
  'estado': estado,
  'esOrganizador': false,
  'soyYo': yo,
  'turno': turno,
};

Map<String, dynamic> _detalle() => {
  'traspasoDisponible': true,
  'grupoId': _g,
  'nombre': 'Vecinos del barrio',
  'estado': 'CONFORMADO',
  'montoAporte': '200.00',
  'moneda': 'BOB',
  'periodicidad': 'MENSUAL',
  'cuposTotales': 4,
  'cuposOcupados': 3,
  'soyOrganizador': false,
  'debeFirmar': false,
  'puedeSortear': false,
  'integrantes': [
    _i(1, cupo: _cupo, usuario: 'yo', nombre: 'Yo', yo: true, turno: 3),
    _i(
      2,
      usuario: '33333333-3333-4333-8333-333333333333',
      nombre: 'Ana Prueba',
      turno: 1,
    ),
    _i(3, usuario: 'beto', nombre: 'Beto Prueba', estado: 'PENDIENTE_FIRMA'),
    _i(4, estado: 'LIBRE'),
  ],
};

const _anchos = {
  '360': Size(360, 800),
  '412': Size(412, 915),
  '768': Size(768, 1024),
};

class _Libro implements PuertoLibroDelGrupo {
  _Libro(this.r);
  final Future<LibroDelGrupo?> Function() r;
  @override
  Future<LibroDelGrupo?> leer(String grupoId) => r();
}

class _Baja implements PuertoDeBajaPropia {
  _Baja(this.r);
  final Future<ResultadoDeBaja> Function() r;
  @override
  Future<ResultadoDeBaja> solicitar({required String claveDeIdempotencia}) =>
      r();
}

LineaDelLibro _l(int i, String monto, {String? concepto}) => LineaDelLibro(
  id: '$i',
  concepto: concepto ?? 'Aporte de la cuota $i',
  monto: monto,
  moneda: 'BOB',
  fecha: DateTime.utc(2026, 12, 1 + i),
);

final _cadena = verificarCadenaProvider.overrideWith(
  (ref, id) async =>
      SalidaVerificacionCadena(integra: true, bloquesVerificados: 128),
);

void main() {
  setUpAll(cargarFuentesReales);
  for (final MapEntry(key: ancho, value: tam) in _anchos.entries) {
    for (final (brillo, tema) in [
      (Brightness.light, 'claro'),
      (Brightness.dark, 'oscuro'),
    ]) {
      final libros = <String, Future<LibroDelGrupo?> Function()>{
        'datos': () async => LibroDelGrupo(
          pozo: '1250.50',
          moneda: 'BOB',
          lineas: [
            _l(1, '250.00'),
            _l(2, '250.00'),
            _l(3, '-100.00', concepto: 'Entrega del turno 1'),
          ],
        ),
        'vacio': () async =>
            const LibroDelGrupo(pozo: '0.00', moneda: 'BOB', lineas: []),
        'error': () async => throw Exception('mayor caído'),
        'peor-caso': () async => LibroDelGrupo(
          pozo: '12345678.90',
          moneda: 'BOB',
          lineas: [
            for (var i = 0; i < 12; i++)
              _l(
                i,
                i.isEven ? '1234567.00' : '-1234567.00',
                concepto:
                    'Aporte de Maria de los Angeles Fernandez-Villalobos de la cuota número $i',
              ),
          ],
        ),
      };
      for (final MapEntry(key: estado, value: libro) in libros.entries) {
        testWidgets('libro · $estado · $ancho · $tema', (t) async {
          await montarParaCaptura(
            t,
            const PantallaTransparencia(grupoId: 'g'),
            dioSimulado().dio,
            brillo,
            tam,
            escalaDeTexto: estado == 'peor-caso' ? 2.0 : 1.0,
            extra: [
              _cadena,
              puertoLibroDelGrupoProvider.overrideWithValue(_Libro(libro)),
            ],
          );
          await asentar(t);
          await fotoDeCaptura(
            t,
            '$_salida/libro-$estado-$ancho-$tema.png',
            'libro $estado $ancho $tema',
          );
        });
      }

      for (final paso in ['elegir', 'revisar']) {
        testWidgets('traspaso · $paso · $ancho · $tema', (t) async {
          final (:dio, :adaptador) = dioSimulado();
          adaptador.onGet(
            '/grupos/$_g/detalle',
            (s) => s.reply(200, _detalle()),
          );
          adaptador.onGet(
            '/acuerdos',
            (s) => s.reply(200, <Object>[]),
            queryParameters: {
              'grupoId': _g,
              'tipo': 'TRASPASO_CUPO',
              'referenciaAfectadaId': _cupo,
            },
          );
          await montarParaCaptura(
            t,
            const PantallaTraspaso(grupoId: _g, cupoId: _cupo),
            dio,
            brillo,
            tam,
            escalaDeTexto: 1.0,
          );
          await asentar(t);
          if (paso == 'revisar') {
            await t.tap(find.text('Ana Prueba'));
            await t.pump();
            await t.tap(find.text('Continuar'));
            await asentar(t);
            await t.enterText(
              find.byType(TextField),
              'Me mudo de ciudad y Ana sigue en el grupo',
            );
            await t.pump();
            await t.tap(find.text('Continuar'));
            await asentar(t);
          }
          await fotoDeCaptura(
            t,
            '$_salida/traspaso-$paso-$ancho-$tema.png',
            'traspaso $paso $ancho $tema',
          );
        });
      }

      final bajas = <String, Future<ResultadoDeBaja> Function()?>{
        'inicial': null,
        'saldo': () async => const BajaRechazada(MotivoDeNoBaja.saldoPendiente),
        'cupos': () async => const BajaRechazada(MotivoDeNoBaja.cuposActivos),
        'sin-contrato': () async => const BajaNoDisponible(),
        'error': () async => throw Exception('sin red'),
        'recibida': () async => const BajaSolicitada(),
      };
      for (final MapEntry(key: estado, value: baja) in bajas.entries) {
        testWidgets('baja · $estado · $ancho · $tema', (t) async {
          await montarParaCaptura(
            t,
            const PantallaDeBaja(),
            dioSimulado().dio,
            brillo,
            tam,
            escalaDeTexto: 1.0,
            extra: [
              puertoDeBajaPropiaProvider.overrideWithValue(
                _Baja(baja ?? () async => const BajaSolicitada()),
              ),
            ],
          );
          await asentar(t);
          if (baja != null) {
            await t.tap(find.widgetWithText(Boton, 'Dar de baja mi cuenta'));
            await asentar(t);
            await t.tap(find.text('Confirmar baja'));
            await asentar(t);
          }
          await fotoDeCaptura(
            t,
            '$_salida/baja-$estado-$ancho-$tema.png',
            'baja $estado $ancho $tema',
          );
        });
      }
    }
  }
}
