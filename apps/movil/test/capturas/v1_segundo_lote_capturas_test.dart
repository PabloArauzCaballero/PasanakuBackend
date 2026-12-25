@Tags(['capturas'])
library;

import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_movil/pantallas/notificaciones/dominio.dart';
import 'package:aportaya_movil/pantallas/notificaciones/pantalla_de_bandeja.dart';
import 'package:aportaya_movil/pantallas/notificaciones/proveedor_bandeja.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proxima_cuota.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart'
    show Importe;
import 'package:aportaya_movil/pantallas/pasanaku/dominio/detalle_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_grupos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_del_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';
import 'rediseno/adaptador_por_contrato.dart';
import 'rediseno/inventario.dart';
import 'rediseno/matriz.dart' show montarRuta;

/// El segundo lote visual (Inicio, grupos, perfil y campana) en 360, 412 y 768, claro y
/// oscuro, y a 360 con la letra al doble. La ventana es alta para ver la pantalla entera.
/// Todos los datos son SINTÉTICOS.
const _salida =
    '../../../../docs/trabajo/2026-12-25-v1-visual-app/evidencia/capturas';
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';

class _Bandeja extends BandejaNotificaciones {
  @override
  List<Notificacion> build() {
    final ahora = DateTime.now();
    Notificacion a(
      int i,
      String titulo,
      String tono,
      String? ruta,
      bool leida,
    ) => Notificacion(
      id: 'a$i',
      titulo: titulo,
      detalle: 'Detalle sintético del aviso.',
      cuando: ahora.subtract(Duration(hours: i * 9)),
      tono: tono,
      ruta: ruta,
      leida: leida,
    );
    return [
      a(0, 'Se acreditó tu carga', 'ok', '/billetera/inicio', false),
      a(1, 'Tu aporte vence mañana', 'aviso', '/pasanaku', false),
      a(2, 'Tu compra está lista', 'info', '/alianzas/mis-compras', true),
      a(3, 'Te escribió un negocio', 'info', '/conversaciones', true),
      a(4, 'Entraste desde otro teléfono', 'error', '/identidad', true),
      a(5, 'Novedades de AportaYa', 'marca', null, true),
    ];
  }
}

Map<String, Object?> _participacion(
  int n,
  String nombre, {
  bool organiza = false,
  String estado = 'ACTIVO',
}) => {
  'grupoId': 'c6900000-0000-4000-8000-00000000000$n',
  'participanteId': 'c6900000-0000-4000-8000-00000000010$n',
  'estado': estado,
  'nombreDelGrupo': nombre,
  'montoAporte': '500.00',
  'moneda': 'BOB',
  'esOrganizador': organiza,
};

DetalleDelGrupo _detalle({required bool iniciado}) => DetalleDelGrupo.fromJson({
  'grupoId': _grupo,
  'nombre': 'Pasanaku sintético',
  'estado': iniciado ? 'CONFORMADO' : 'ABIERTO_A_INSCRIPCION',
  'montoAporte': '500.00',
  'moneda': 'BOB',
  'periodicidad': 'MENSUAL',
  'cuposTotales': 4,
  'cuposOcupados': iniciado ? 4 : 3,
  'soyOrganizador': true,
  'debeFirmar': !iniciado,
  if (!iniciado) 'minimoParaIniciar': 3,
  if (!iniciado) 'puedoIniciar': false,
  'reglamento': {'texto': 'Reglamento de prueba.', 'hash': 'c' * 64},
  if (iniciado)
    'ordenDeCobro': {
      'criterio': 'CALIFICACION',
      'asignadoEn': '2026-12-02T15:00:00Z',
      'miCalificacion': {
        'turno': 2,
        'tieneHistorial': true,
        'puntaje': '612.40',
        'modeloVersion': 'v1',
        'calculadoEn': '2026-12-02T15:00:00Z',
        'factores': [
          {'codigo': 'PUNTUALIDAD_DE_APORTE', 'contribucion': '30.00'},
        ],
      },
    },
  'integrantes': [
    for (var n = 1; n <= 4; n++)
      {
        'numero': n,
        'cupoId': 'c6900000-0000-4000-8000-0000000000a$n',
        'nombre': iniciado || n < 4 ? 'Integrante Sintético $n' : null,
        'estado': iniciado || n < 3
            ? 'FIRMADO'
            : (n == 3 ? 'PENDIENTE_FIRMA' : 'LIBRE'),
        'esOrganizador': n == 1,
        'soyYo': n == 1,
        if (iniciado) 'turno': n % 4 + 1,
      },
  ],
});

void main() {
  setUpAll(cargarFuentesReales);
  const formatos = <String, (Size, Brightness, double)>{
    '360__claro': (Size(360, 1700), Brightness.light, 1),
    '360__oscuro': (Size(360, 1700), Brightness.dark, 1),
    '412__claro': (Size(412, 1700), Brightness.light, 1),
    '768__claro': (Size(768, 1700), Brightness.light, 1),
    '768__oscuro': (Size(768, 1700), Brightness.dark, 1),
    '360x2__claro': (Size(360, 2600), Brightness.light, 2),
  };
  final escenas = <String, (Widget, List<Override>)>{
    'grupos': (const PantallaMisGrupos(), const []),
    'grupos-con-cuota': (
      const PantallaMisGrupos(),
      [
        misCuotasAbiertasProvider.overrideWith(
          (_) async => [
            ObligacionAbierta(
              obligacionId: 'c6900000-0000-4000-8000-0000000000c1',
              grupoId: 'c6900000-0000-4000-8000-000000000001',
              periodoId: 'periodo-sintetico',
              pendiente: const Importe(monto: '500.00', moneda: 'BOB'),
              estado: ObligacionDelParticipanteEstadoEnum.PENDIENTE,
              vence: DateTime(2099, 1, 15),
            ),
          ],
        ),
      ],
    ),
    'grupo-abierto': (
      const PantallaDelGrupo(grupoId: _grupo),
      [
        detalleDelGrupoProvider(
          _grupo,
        ).overrideWith((_) async => _detalle(iniciado: false)),
      ],
    ),
    'grupo-iniciado': (
      const PantallaDelGrupo(grupoId: _grupo),
      [
        detalleDelGrupoProvider(
          _grupo,
        ).overrideWith((_) async => _detalle(iniciado: true)),
      ],
    ),
    'campana': (
      const PantallaDeBandeja(),
      [bandejaProvider.overrideWith(_Bandeja.new)],
    ),
  };

  for (final MapEntry(key: formato, value: (tam, brillo, letra))
      in formatos.entries) {
    void preparar(WidgetTester t) {
      t.view.physicalSize = tam;
      t.view.devicePixelRatio = 1;
      t.platformDispatcher.textScaleFactorTestValue = letra;
      addTearDown(t.view.reset);
      addTearDown(t.platformDispatcher.clearAllTestValues);
    }

    for (final MapEntry(key: nombre, value: (pantalla, extra))
        in escenas.entries) {
      testWidgets('$nombre · $formato', (t) async {
        preparar(t);
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [
            _participacion(1, 'Pasanaku sintético uno', organiza: true),
            _participacion(2, 'Ahorro sintético dos'),
            _participacion(
              3,
              'Grupo sintético tres',
              estado: 'ACEPTADO_PENDIENTE_FIRMA',
            ),
          ]),
        );
        await t.pumpWidget(
          conApp(
            pantalla,
            dio: dio,
            brillo: brillo,
            sinCintaDeDepuracion: true,
            extra: extra,
          ),
        );
        await asentar(t);
        await t.pump(const Duration(seconds: 1));
        expect(t.takeException(), isNull);
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('$_salida/${nombre}__$formato.png'),
        );
      });
    }

    for (final (nombre, estado) in [
      ('inicio', EstadoDeCaptura.datos),
      ('inicio', EstadoDeCaptura.vacio),
      ('perfil', EstadoDeCaptura.datos),
    ]) {
      testWidgets('$nombre ${estado.name} · $formato', (t) async {
        preparar(t);
        final (_, salir) = await montarRuta(
          t,
          pantallasDeCaptura.firstWhere((p) => p.nombre == nombre),
          estado,
          tam,
          brillo,
        );
        expect(t.takeException(), isNull);
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('$_salida/$nombre-${estado.name}__$formato.png'),
        );
        await salir();
      });
    }
  }
}
