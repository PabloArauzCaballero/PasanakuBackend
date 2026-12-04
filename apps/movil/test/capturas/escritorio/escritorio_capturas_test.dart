import 'package:aportaya_diseno/moviles/como_en_un_telefono.dart';
import 'package:aportaya_movil/navegacion/escritorio/corte.dart';
import 'package:aportaya_movil/navegacion/escritorio/shell_a_la_vista.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../ayudas_de_captura.dart';
import '../rediseno/adaptador_por_contrato.dart';
import '../rediseno/inventario.dart';
import '../rediseno/matriz.dart';

/// Evidencia visual de CORR-D (H7): el ciclo central de la web, con la app envuelta como
/// en el navegador (`app_real.dart`). NO son goldens de comparación y los PNG no se
/// versionan (`evidencia/capturas/.gitignore`):
/// `flutter test test/capturas/escritorio --update-goldens --dart-define=FASE=antes|despues`.
///
/// - `antes`: el marco «como en un teléfono» de siempre, a 1280 en claro.
/// - `despues`: marco retirado en el shell desde 1024; 1280, 1440 y tablet 768, claro y
///   oscuro.
const _salida =
    '../../../../../docs/trabajo/2026-12-04-corr-d-web-escritorio/evidencia/capturas';

const _grupo = 'ed65a0cc-a1e4-425c-8c81-b2908f49b328';
const _participante = '55555555-5555-4555-8555-555555555555';

PantallaDeCaptura _del(String nombre) =>
    pantallasDeCaptura.firstWhere((p) => p.nombre == nombre);

final _cicloCentral = <PantallaDeCaptura>[
  _del('inicio'),
  _del('extracto'),
  const PantallaDeCaptura('grupos', 'mis-grupos', '/pasanaku/mi-estado'),
  const PantallaDeCaptura(
    'grupos',
    'grupo',
    '/pasanaku/grupos/$_grupo?participante=$_participante'
        '&usuario=$usuarioDeCaptura&nombre=Grupo%20de%20ejemplo',
  ),
  _del('aportar'),
  const PantallaDeCaptura('grupos', 'cobrar', '/pasanaku/grupos/$_grupo/cobrar'),
  _del('perfil'),
];

void main() {
  setUpAll(cargarFuentesReales);

  final despues = fase == 'despues';
  final anchos = despues
      ? const {
          '1280': Size(1280, 800),
          '1440': Size(1440, 900),
          '768': Size(768, 1024),
        }
      : const {'1280': Size(1280, 800)};
  final temas = despues
      ? temasDeCaptura
      : const {'claro': Brightness.light};

  for (final p in _cicloCentral) {
    for (final MapEntry(key: vp, value: tam) in anchos.entries) {
      for (final MapEntry(key: tema, value: brillo) in temas.entries) {
        testWidgets('${p.nombre} · $fase · $vp · $tema', (t) async {
          final (_, salir) = await montarRuta(
            t,
            p,
            EstadoDeCaptura.datos,
            tam,
            brillo,
            envolver: (enrutador, app) => EscritorioHabilitado(
              habilitado: despues,
              child: ComoEnUnTelefono(
                esWeb: true,
                sinMarco: despues ? () => shellALaVista(enrutador) : null,
                cambios: enrutador.routerDelegate,
                anchoSinMarco: anchoDeEscritorio,
                child: app,
              ),
            ),
          );
          final excepcion = t.takeException();
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile('$_salida/$fase/${p.nombre}__${vp}__$tema.png'),
          );
          await salir();
          expect(excepcion, isNull, reason: '${p.nombre}: sin excepción');
        });
      }
    }
  }
}
