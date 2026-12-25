import 'dart:io';

import 'package:aportaya_movil/pantallas/conversaciones/composicion_del_hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/contenido/contenido_del_mensaje.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_mensajes.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_ubicacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/misc.dart' show Override;

import 'api_falsa.dart';
import 'dispositivo_falso.dart';
import 'grabadora_falsa.dart';
import 'reproductor_falso.dart';
import 'sinteticos.dart';

/// Escenas **sintéticas** para goldens y capturas (regla 97.6): nombres y textos
/// inventados, sin personas reales. La «foto» es la marca de AportaYa.
final ahoraDeEscena = DateTime.utc(2026, 12, 5, 10, 50);

Map<String, Object?> _adj(String tipo, {int? ms}) => {
  'texto': null,
  'adjunto': {
    'adjuntoId': 'adj-$tipo',
    'tipoDetectado': tipo,
    'bytes': 1000,
    'duracionMs': ?ms,
    'ancho': 800,
    'alto': 600,
  },
};

ApiFalsa apiDeEscena() => ApiFalsa()
  ..conversacion = conversacionCon()
  ..lista = PaginaDeConversaciones([
    conversacionCon(noLeidos: 3),
    conversacionCon(id: 'c2', socioId: 'socio-2', nombre: 'Panadería Ejemplo'),
    conversacionCon(
      id: 'c3',
      socioId: 'socio-3',
      nombre: 'Librería de Prueba',
      bloqueada: true,
    ),
  ])
  ..mensajes = PaginaDeMensajes(
    [
      mensajeSintetico(
        1,
        tipo: 'SISTEMA',
        texto: 'Consulta desde «Taladro 600 W»',
      ),
      mensajeSintetico(2, texto: 'Hola, ¿tienen taladros en stock?'),
      mensajeSintetico(
        3,
        esMio: true,
        texto: 'Sí, ¿te mando una foto?',
        extra: {'entregado': true, 'visto': true},
      ),
      mensajeSintetico(
        4,
        esMio: true,
        tipo: 'IMAGEN',
        extra: _adj('image/jpeg'),
      ),
      mensajeSintetico(5, tipo: 'INSTANTANEA', extra: _adj('image/jpeg')),
      mensajeSintetico(6, tipo: 'AUDIO', extra: _adj('audio/mp4', ms: 42000)),
      mensajeSintetico(
        7,
        esMio: true,
        tipo: 'UBICACION',
        extra: {
          'texto': null,
          'entregado': true,
          'ubicacion': {
            'latitud': '-16.49554',
            'longitud': '-68.13362',
            'etiqueta': 'Puerta verde',
          },
        },
      ),
    ],
    hayAnteriores: false,
    hayPosteriores: false,
  );

List<Override> dispositivosDeEscena() => [
  grabadoraDeAudioProvider.overrideWithValue(GrabadoraFalsa()),
  fabricaDeReproductorProvider.overrideWithValue(ReproductorFalso.new),
  ubicacionDelDispositivoProvider.overrideWithValue(UbicacionFalsa()),
  abridorDeMapasProvider.overrideWithValue(AbridorFalso()),
  teselasDelMapaProvider.overrideWithValue(false),
  imagenDeAdjuntoProvider.overrideWithValue(
    (_) => MemoryImage(
      File(
        '../../packages/diseno_flutter/test/goldens/imagenes/marca_claro.png',
      ).readAsBytesSync(),
    ),
  ),
];

Widget escenaLista() => PantallaDeMensajes(ahora: ahoraDeEscena);

Widget escenaConversacion() => PantallaDeConversacion(
  conversacionId: conversacionSintetica,
  contenido: contenidoDelMensaje,
  ahora: ahoraDeEscena,
  composicion: const ComposicionDelHilo(conversacionId: conversacionSintetica),
);

Widget escenaMapa() =>
    const PantallaDeUbicacion(conversacionId: conversacionSintetica);
