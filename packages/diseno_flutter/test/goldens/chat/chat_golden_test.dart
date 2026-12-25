import 'dart:convert';

import 'package:aportaya_diseno/organismos/chat/barra_de_composicion.dart';
import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:aportaya_diseno/organismos/chat/fila_de_chat.dart';
import 'package:aportaya_diseno/organismos/chat/reproductor_de_audio.dart';
import 'package:aportaya_diseno/organismos/chat/selector_de_reacciones.dart';
import 'package:aportaya_diseno/organismos/chat/tarjeta_de_ubicacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

/// Los organismos del chat (MKT Ola 3 · L3), en claro y oscuro, con las fuentes
/// reales. Generados en Linux (el job «App — goldens (Linux)» es el árbitro).
Future<void> _fuentes() async {
  final m =
      jsonDecode(await rootBundle.loadString('FontManifest.json')) as List;
  for (final e in m.cast<Map<String, dynamic>>()) {
    final l = FontLoader(e['family'] as String);
    for (final f in (e['fonts'] as List).cast<Map<String, dynamic>>()) {
      l.addFont(rootBundle.load(f['asset'] as String));
    }
    await l.load();
  }
}

class _Catalogo extends StatelessWidget {
  const _Catalogo();

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const FilaDeChat(
          nombre: 'Ferretería Sintética',
          ultimoMensaje: 'Audio de 0:42',
          hora: '10:42',
          noLeidos: 3,
        ),
        const FilaDeChat(
          nombre: 'Panadería Ejemplo',
          ultimoMensaje: 'Vos: gracias',
          hora: 'ayer',
          silenciada: true,
        ),
        const SizedBox(height: Espacio.s3),
        const BurbujaDeMensaje(
          esMia: false,
          hora: '10:40',
          texto: 'Hola, ¿tienen taladros?',
          reacciones: [
            ReaccionVisible(
              emoji: '👍',
              nombre: 'Me gusta',
              cantidad: 2,
              mia: true,
            ),
          ],
        ),
        const SizedBox(height: Espacio.s2),
        const BurbujaDeMensaje(
          esMia: true,
          hora: '10:41',
          texto: 'Sí, ¿cuál buscás?',
          estado: EstadoDeEnvio.visto,
        ),
        const SizedBox(height: Espacio.s2),
        BurbujaDeMensaje(
          esMia: false,
          hora: '10:42',
          contenido: ReproductorDeAudio(duracion: '0:42', onAlternar: () {}),
        ),
        const SizedBox(height: Espacio.s2),
        BurbujaDeMensaje(
          esMia: true,
          hora: '10:43',
          estado: EstadoDeEnvio.entregado,
          contenido: TarjetaDeUbicacion(
            coordenadas: '-16.49554, -68.13362',
            etiqueta: 'Puerta verde',
            vistaPrevia: ColoredBox(color: t.surface2),
            altoDeVista: Espacio.s7 * 2,
            onAbrirGoogleMaps: () {},
          ),
        ),
        const SizedBox(height: Espacio.s2),
        const BurbujaDeMensaje(
          esMia: false,
          hora: '10:44',
          retirado: ContenidoRetirado.retirado,
        ),
        const SizedBox(height: Espacio.s2),
        BurbujaDeMensaje(
          esMia: true,
          hora: '',
          texto: 'Sin señal',
          estado: EstadoDeEnvio.noSeEnvio,
          onReintentar: () {},
        ),
        const SizedBox(height: Espacio.s3),
        SelectorDeReacciones(
          opciones: const [
            OpcionDeReaccion(emoji: '👍', nombre: 'Me gusta', elegida: true),
            OpcionDeReaccion(emoji: '❤️', nombre: 'Me encanta'),
            OpcionDeReaccion(emoji: '🙏', nombre: 'Gracias'),
          ],
          onElegir: (_) {},
        ),
      ],
    );
  }
}

class _Barra extends StatelessWidget {
  const _Barra({required this.grabando});
  final bool grabando;

  @override
  Widget build(BuildContext context) => BarraDeComposicion(
    controlador: TextEditingController(),
    grabando: grabando,
    duracion: '0:42 de 5:00',
    onEnviar: () {},
    onAdjuntar: () {},
    onEmpezarGrabacion: () {},
    onTerminarGrabacion: () {},
    onCancelarGrabacion: () {},
  );
}

void main() {
  setUpAll(_fuentes);

  for (final (nombre, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('organismos del chat · $nombre', (t) async {
      t.view.physicalSize = const Size(360, 1100);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      await t.pumpWidget(
        conTema(
          const Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              _Catalogo(),
              SizedBox(height: Espacio.s3),
              _Barra(grabando: false),
              SizedBox(height: Espacio.s2),
              _Barra(grabando: true),
            ],
          ),
          brillo: brillo,
        ),
      );
      await t.pumpAndSettle();
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('imagenes/organismos_$nombre.png'),
      );
    });
  }
}
