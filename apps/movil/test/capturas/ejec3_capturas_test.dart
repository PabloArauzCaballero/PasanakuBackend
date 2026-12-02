import 'dart:async';

import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_simulado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/proveedores_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/puerto_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/detalle_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_simuladas.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/esperando_primera_cuota.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_crear_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_del_grupo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// Capturas de evidencia de EJEC-3 (NO goldens de comparación). Se generan con
///   FLUTTER_ROOT=/opt/flutter flutter test test/capturas/ejec3_capturas_test.dart --update-goldens
/// a `docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/capturas/app/`. Texto al 130 %:
/// `fotoDeCaptura` falla si algo desborda. Datos SINTÉTICOS (doble declarado, regla 65).
const _dir =
    '../../../../docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/capturas/app';
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';
final _ahora = DateTime.utc(2026, 12, 1, 15);

const _anchos = {
  '360': Size(360, 1400),
  '390': Size(390, 1400),
  '768': Size(768, 1200),
  '1280': Size(1280, 1000),
};

/// El cargando: una lectura que no termina mientras se toma la foto.
class _SinRespuesta implements PuertoDelCobro {
  final _nunca = Completer<MiCobro>();
  @override
  Future<MiCobro> miCobro(String grupoId) => _nunca.future;
  @override
  dynamic noSuchMethod(Invocation i) => super.noSuchMethod(i);
}

Map<String, dynamic> _integrante(int n, String nombre, {bool yo = false}) => {
  'numero': n,
  'cupoId': 'c6900000-0000-4000-8000-0000000000a$n',
  'nombre': nombre,
  'estado': 'FIRMADO',
  'esOrganizador': n == 1,
  'soyYo': yo,
  'turno': n,
};

DetalleDelGrupo _detalle() => DetalleDelGrupo.fromJson({
  'grupoId': _grupo,
  'nombre': 'Pasanaku del barrio',
  'estado': 'CONFORMADO',
  'montoAporte': '500.00',
  'moneda': 'BOB',
  'periodicidad': 'MENSUAL',
  'cuposTotales': 3,
  'cuposOcupados': 3,
  'soyOrganizador': true,
  'debeFirmar': false,
  'puedeSortear': false,
  'sorteo': {
    'sorteoId': 'c6900000-0000-4000-8000-0000000000c1',
    'estado': 'REVELADO',
  },
  'integrantes': [
    _integrante(1, 'Rosa Quispe', yo: true),
    _integrante(2, 'Juan Mamani'),
    _integrante(3, 'Ana Choque'),
  ],
});

void main() {
  setUpAll(cargarFuentesReales);

  Future<void> cobro(
    WidgetTester t,
    String estado,
    PuertoDelCobro puerto,
    String ancho,
    Brightness brillo, {
    bool espera = true,
  }) async {
    final (:dio, adaptador: _) = dioSimulado();
    await montarParaCaptura(
      t,
      const PantallaCobrarMiTurno(
        grupoId: _grupo,
        nombre: 'Pasanaku del barrio',
      ),
      dio,
      brillo,
      _anchos[ancho]!,
      extra: [
        puertoDelCobroProvider.overrideWithValue(puerto),
        relojDeSesionProvider.overrideWithValue(() => _ahora),
      ],
    );
    if (espera) {
      await asentar(t);
    } else {
      await t.pump(const Duration(milliseconds: 300));
    }
    await fotoDeCaptura(
      t,
      '$_dir/cobrar-$estado-$ancho-${brillo.name}.png',
      'cobrar $estado $ancho ${brillo.name}',
    );
  }

  for (final brillo in Brightness.values) {
    for (final ancho in _anchos.keys) {
      testWidgets('cobrar datos $ancho ${brillo.name}', (t) async {
        await cobro(
          t,
          'datos',
          CobroSimulado(EscenarioDelCobro.correcto),
          ancho,
          brillo,
        );
      });
      testWidgets('cobrar neto-cero $ancho ${brillo.name}', (t) async {
        await cobro(
          t,
          'neto-cero',
          CobroSimulado(EscenarioDelCobro.netoCero),
          ancho,
          brillo,
        );
      });
    }
    for (final ancho in ['360', '1280']) {
      testWidgets('cobrar sin-cuenta $ancho ${brillo.name}', (t) async {
        await cobro(
          t,
          'sin-cuenta',
          CobroSimulado(EscenarioDelCobro.limite),
          ancho,
          brillo,
        );
      });
      testWidgets('cobrar vacio $ancho ${brillo.name}', (t) async {
        await cobro(
          t,
          'vacio',
          CobroSimulado(EscenarioDelCobro.sinTurno),
          ancho,
          brillo,
        );
      });
      testWidgets('cobrar error $ancho ${brillo.name}', (t) async {
        await cobro(
          t,
          'error',
          CobroSimulado(EscenarioDelCobro.invalido),
          ancho,
          brillo,
        );
      });
      testWidgets('cobrar cargando $ancho ${brillo.name}', (t) async {
        await cobro(
          t,
          'cargando',
          _SinRespuesta(),
          ancho,
          brillo,
          espera: false,
        );
      });
      testWidgets('primera cuota $ancho ${brillo.name}', (t) async {
        final (:dio, adaptador: _) = dioSimulado();
        await montarParaCaptura(
          t,
          Scaffold(
            body: SingleChildScrollView(
              padding: const EdgeInsets.all(16),
              child: EsperandoPrimeraCuota(
                detalle: _detalle(),
                cuposPendientes: const [2, 3],
                revisando: false,
                alRevisar: () {},
              ),
            ),
          ),
          dio,
          brillo,
          _anchos[ancho]!,
        );
        await asentar(t);
        await fotoDeCaptura(
          t,
          '$_dir/primera-cuota-$ancho-${brillo.name}.png',
          'primera cuota $ancho ${brillo.name}',
        );
      });
    }
    // UX-M-02: aportar con la cuota leída del servidor (doble), pagada y sin lectura (404 real).
    for (final ancho in ['360', '1280']) {
      for (final caso in ['cuota', 'pagada', 'sin-lectura']) {
        testWidgets('aportar $caso $ancho ${brillo.name}', (t) async {
          final (:dio, :adaptador) = dioSimulado();
          adaptador.onGet(
            '/aportes/obligaciones/$obligacionSintetica',
            (s) => s.reply(404, {'codigo': 'AP-VAL-05', 'trazaId': 't'}),
          );
          await montarParaCaptura(
            t,
            const PantallaAportar(obligacionId: obligacionSintetica),
            dio,
            brillo,
            _anchos[ancho]!,
            extra: [
              if (caso != 'sin-lectura')
                puertoDeObligacionesProvider.overrideWithValue(
                  ObligacionesSimuladas(
                    caso == 'cuota'
                        ? EscenarioDeObligaciones.correcto
                        : EscenarioDeObligaciones.pagada,
                  ),
                ),
            ],
          );
          await asentar(t);
          await fotoDeCaptura(
            t,
            '$_dir/aportar-$caso-$ancho-${brillo.name}.png',
            'aportar $caso $ancho ${brillo.name}',
          );
        });
      }
    }
    // UX-M-03: crear grupo con cupos, día de cobro e inicio elegibles y el resumen.
    for (final ancho in ['360', '1280']) {
      testWidgets('crear grupo $ancho ${brillo.name}', (t) async {
        final (:dio, :adaptador) = dioSimulado();
        organizadorHabilitado(adaptador);
        await montarParaCaptura(
          t,
          const PantallaCrearGrupo(),
          dio,
          brillo,
          ancho == '360' ? const Size(360, 2600) : const Size(1280, 1900),
        );
        await asentar(t);
        await fotoDeCaptura(
          t,
          '$_dir/crear-grupo-$ancho-${brillo.name}.png',
          'crear grupo $ancho ${brillo.name}',
        );
      });
    }
    // F-01: PantallaDelGrupo en 3 anchos × datos/cargando/error.
    for (final ancho in ['360', '768', '1280']) {
      for (final estado in ['datos', 'cargando', 'error']) {
        testWidgets('grupo $estado $ancho ${brillo.name}', (t) async {
          final (:dio, adaptador: _) = dioSimulado();
          final nunca = Completer<DetalleDelGrupo>();
          await montarParaCaptura(
            t,
            const PantallaDelGrupo(
              grupoId: _grupo,
              nombre: 'Pasanaku del barrio',
            ),
            dio,
            brillo,
            _anchos[ancho]!,
            extra: [
              detalleDelGrupoProvider.overrideWith(
                (ref, id) => switch (estado) {
                  'datos' => Future.value(_detalle()),
                  'cargando' => nunca.future,
                  _ => Future<DetalleDelGrupo>.error(
                    StateError('doble: grupos no respondió'),
                  ),
                },
              ),
            ],
          );
          if (estado == 'cargando') {
            await t.pump(const Duration(milliseconds: 300));
          } else {
            await asentar(t);
          }
          await fotoDeCaptura(
            t,
            '$_dir/grupo-$estado-$ancho-${brillo.name}.png',
            'grupo $estado $ancho ${brillo.name}',
          );
        });
      }
    }
  }
}
