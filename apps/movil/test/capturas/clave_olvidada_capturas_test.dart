@Tags(['capturas'])
library;

import 'package:aportaya_movil/pantallas/identidad/dominio/estado_clave_olvidada.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_clave_olvidada.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// CU-09 §4-§5: recuperar la clave en tres anchos, dos temas y texto al 130 %, en cada estado. No son
/// goldens de comparación: se escriben con `--update-goldens` para mirarlas.
const _salida =
    '../../../../docs/trabajo/2026-12-25-e17-acceso-personas/evidencia/capturas';

class _Fijo extends ClaveOlvidadaNotifier {
  _Fijo(this._estado);
  final EstadoClaveOlvidada _estado;
  @override
  EstadoClaveOlvidada build() => _estado;
}

final _estados = {
  'quien': const EstadoClaveOlvidada(),
  'quien-enviando': const EstadoClaveOlvidada(enviando: true),
  'quien-error': const EstadoClaveOlvidada(
    error: 'No pudimos conectarnos. Revisá tu conexión e intentá de nuevo.',
  ),
  'codigo': EstadoClaveOlvidada(
    paso: PasoDeClaveOlvidada.codigo,
    identificador: '+59160000001',
    pedidoId: 'p',
    reenviarDesde: DateTime.now().add(const Duration(minutes: 2)),
  ),
  'codigo-error': const EstadoClaveOlvidada(
    paso: PasoDeClaveOlvidada.codigo,
    identificador: '+59160000001',
    pedidoId: 'p',
    error: 'Ese código no es correcto o ya no sirve. Revisalo o pedí otro.',
    trazaId: 'traza-de-prueba',
  ),
  'codigo-clave-usada': const EstadoClaveOlvidada(
    paso: PasoDeClaveOlvidada.codigo,
    identificador: '+59160000001',
    pedidoId: 'p',
    reenviado: true,
    errorDeClave: 'Ya usaste esa contraseña antes. Elegí una nueva.',
  ),
  'lista': EstadoClaveOlvidada(
    paso: PasoDeClaveOlvidada.lista,
    identificador: '+59160000001',
    retirosDesde: DateTime.utc(2026, 12, 26, 14, 30),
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
            const PantallaDeClaveOlvidada(),
            dio,
            brillo,
            tam,
            extra: [
              estadoClaveOlvidadaProvider.overrideWith(() => _Fijo(estado)),
            ],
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
    }
  }
}
