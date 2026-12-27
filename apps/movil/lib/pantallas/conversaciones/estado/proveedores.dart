import 'dart:typed_data';

import 'package:flutter/painting.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';
import '../../../dominio/puertos/grabadora_de_audio.dart';
import '../../../dominio/puertos/ubicacion_del_dispositivo.dart';
import '../../../infraestructura/grabadora_de_audio_record.dart';
import '../../../infraestructura/ubicacion_geolocator.dart';
import '../datos/api_de_conversaciones_dio.dart';
import '../dominio/mapas.dart';
import '../dominio/permiso_de_camara.dart';
import '../infraestructura/permiso_de_camara_handler.dart';
import '../dominio/reproduccion.dart';
import '../infraestructura/abridor_url_launcher.dart';
import '../infraestructura/reproductor_just_audio.dart';
import '../dominio/api_de_conversaciones.dart';
import '../dominio/cola_de_envio.dart' show Esperar;

export 'lista_de_chats.dart';

/// El puerto REST del chat sobre el `Dio` de la app. Las pruebas lo reemplazan por
/// el doble declarado (`ApiFalsa`).
final apiDeConversacionesProvider = Provider<ApiDeConversaciones>(
  (ref) => ApiDeConversacionesDio(ref.watch(dioProvider)),
);

/// Cuánto espera la cola antes de un reintento automático; las pruebas lo
/// controlan para no depender del reloj.
final esperaDeReintentoProvider = Provider<Esperar>((_) => Future.delayed);

/// El encabezado de un hilo (`verConversacion`).
final conversacionProvider = FutureProvider.autoDispose
    .family<Conversacion, String>((ref, id) {
      ref.watch(generacionDeSesionProvider);
      return ref.watch(apiDeConversacionesProvider).verConversacion(id);
    });

/// El micrófono (plugin `record`); las pruebas lo reemplazan por un doble.
final grabadoraDeAudioProvider = Provider<GrabadoraDeAudio>(
  (_) => GrabadoraDeAudioRecord(),
);

/// Un reproductor nuevo por audio (just_audio); las pruebas dan un doble.
final fabricaDeReproductorProvider = Provider<ReproductorDeAudios Function()>(
  (_) => ReproductorJustAudio.new,
);

/// Los bytes de una foto, pedidos con la sesión al verla. Viven mientras se la mira.
final bytesDeAdjuntoProvider = FutureProvider.autoDispose
    .family<Uint8List, ({String conversacionId, String adjuntoId})>(
      (ref, a) => ref
          .watch(apiDeConversacionesProvider)
          .verContenidoDeAdjunto(a.conversacionId, a.adjuntoId),
    );

/// El permiso de la cámara (plugin `permission_handler`); las pruebas dan un doble.
final permisoDeCamaraProvider = Provider<PermisoDeCamara>(
  (_) => const PermisoDeCamaraHandler(),
);

/// El GPS (plugin `geolocator`); las pruebas dan un doble.
final ubicacionDelDispositivoProvider = Provider<UbicacionDelDispositivo>(
  (_) => UbicacionGeolocator(),
);

final abridorDeMapasProvider = Provider<AbridorDeMapas>(
  (_) => const AbridorUrlLauncher(),
);

/// `false` en pruebas y capturas (sin red): el mapa se pinta sin teselas.
final teselasDelMapaProvider = Provider<bool>((_) => true);

/// Cómo se pinta una foto; las capturas inyectan una imagen local.
final imagenDeAdjuntoProvider = Provider<ImageProvider Function(Uint8List)>(
  (_) => MemoryImage.new,
);
