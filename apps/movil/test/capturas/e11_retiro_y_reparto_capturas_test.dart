@Tags(['capturas'])
library;

import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_grupos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_retiro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/reparto/pantalla_lo_que_me_corresponde.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// E11 · salir con una cuota vencida (CU-65) y lo que corresponde al terminar un grupo (CU-215).
/// Datos SINTÉTICOS; el backend es un doble con la forma del contrato.
const _g = 'c6900000-0000-4000-8000-000000000001';
const _yo = 'c6900000-0000-4000-8000-000000000101';
const _salida =
    '../../../../docs/trabajo/2026-12-25-e11-pantallas-retiro-y-reparto/evidencia/capturas';

Map<String, Object?> _reparto(
  int n,
  String tipo,
  String estado, [
  String? motivo,
]) => {
  'repartoId': 'c6900000-0000-4000-8000-0000000004$n',
  'grupoId': _g,
  'tipo': tipo,
  'monto': {'monto': n == 10 ? '1250.00' : '300.00', 'moneda': 'BOB'},
  'estado': estado,
  'motivoDeEspera': ?motivo,
  'creadoEn': '2026-12-20T12:00:00Z',
  if (estado == 'PAGADO') 'pagadoEn': '2026-12-21T15:30:00Z',
};

void _conDatos(DioAdapter a) => a
  ..onGet(
    '/grupos/participaciones',
    (s) => s.reply(200, [
      {
        'grupoId': _g,
        'participanteId': _yo,
        'estado': 'ACTIVO',
        'nombreDelGrupo': 'Ahorro familiar de los Quispe y amigos',
        'montoAporte': '500.00',
        'moneda': 'BOB',
        'esOrganizador': false,
      },
    ]),
  )
  ..onGet(
    '/billetera/repartos',
    (s) => s.reply(200, {
      'items': [
        _reparto(10, 'COMPLETA_BOLSA', 'PAGADO'),
        _reparto(11, 'DEVOLUCION', 'PENDIENTE', 'SIN_PLATA_EN_EL_GRUPO'),
      ],
    }),
  )
  ..onGet(
    '/grupos/mis-retiros',
    (s) => s.reply(200, {
      'items': [
        {
          'solicitudId': 'c6900000-0000-4000-8000-000000000501',
          'grupoId': 'c6900000-0000-4000-8000-000000000009',
          'grupo': 'Los del barrio',
          'solicitadoEn': '2026-11-01T12:00:00Z',
          'estado': 'ESPERA_AL_CIERRE',
          'estimado': {'monto': '240.00', 'moneda': 'BOB'},
          'desde': '2027-02-01',
        },
      ],
    }),
  );

void _vacio(DioAdapter a) {
  _conDatos(a);
  a
    ..onGet('/billetera/repartos', (s) => s.reply(200, {'items': <Object>[]}))
    ..onGet('/grupos/mis-retiros', (s) => s.reply(200, {'items': <Object>[]}));
}

void _falla(DioAdapter a) {
  _conDatos(a);
  a.onGet(
    '/billetera/repartos',
    (s) => s.reply(500, {'codigo': 'AP-X', 'trazaId': 'T-0001'}),
  );
}

void _puedeIrse(DioAdapter a) => a.onGet(
  '/grupos/$_g/retiros/previa',
  (s) => s.reply(200, {
    'posicion': 'ACREEDORA',
    'momento': 'AL_CIERRE',
    'montoADevolver': {'monto': '1500.00', 'moneda': 'BOB'},
    'desde': '2027-02-01',
  }),
);

void _debe(DioAdapter a) => a
  ..onGet(
    '/grupos/$_g/retiros/previa',
    (s) => s.reply(422, {
      'codigo': 'AP-CU65-06',
      'trazaId': 'T-0002',
      'detalle': {'monto': '500.00', 'moneda': 'BOB'},
    }),
  )
  ..onGet(
    '/aportes/participantes/$_yo/obligaciones-abiertas',
    (s) => s.reply(200, {
      'items': [
        {
          'obligacionId': 'c6900000-0000-4000-8000-000000000201',
          'grupoId': _g,
          'periodoId': 'c6900000-0000-4000-8000-000000000301',
          'tipo': 'APORTE_PERIODICO',
          'pendiente': {'monto': '500.00', 'moneda': 'BOB'},
          'estado': 'EN_MORA',
          'vence': '2026-12-20',
        },
      ],
    }),
  );

void main() {
  setUpAll(cargarFuentesReales);
  const reparto = PantallaLoQueMeCorresponde();
  final escenas = <String, (void Function(DioAdapter), Widget, double)>{
    'retiro-como-quedarias': (
      _puedeIrse,
      const PantallaRetiro(grupoId: _g, participanteId: _yo),
      1,
    ),
    'retiro-con-cuota-vencida': (
      _debe,
      const PantallaRetiro(grupoId: _g, participanteId: _yo),
      1,
    ),
    'retiro-con-cuota-vencida-200': (
      _debe,
      const PantallaRetiro(grupoId: _g, participanteId: _yo),
      2,
    ),
    'reparto-datos': (_conDatos, reparto, 1),
    'reparto-datos-200': (_conDatos, reparto, 2),
    'reparto-vacio': (_vacio, reparto, 1),
    'reparto-error': (_falla, reparto, 1),
    'grupos-con-acceso': (_conDatos, const PantallaMisGrupos(), 1),
  };
  for (final MapEntry(key: nombre, value: (doble, pantalla, escala))
      in escenas.entries) {
    for (final MapEntry(key: vp, value: tam) in tamanosDeCaptura.entries) {
      for (final brillo in Brightness.values) {
        testWidgets('$nombre · $vp · ${brillo.name}', (t) async {
          final (:dio, :adaptador) = dioSimulado();
          doble(adaptador);
          await montarParaCaptura(
            t,
            pantalla,
            dio,
            brillo,
            tam,
            escalaDeTexto: escala,
          );
          await asentar(t);
          await t.pump(const Duration(seconds: 1));
          await fotoDeCaptura(
            t,
            '$_salida/${nombre}__${vp}__${brillo.name}.png',
            nombre,
          );
        });
      }
    }
  }
}
