import 'dart:io';

import '../dominio/cola_de_envio.dart';

typedef LeerBytes = Future<List<int>> Function(String ruta);

Future<List<int>> leerArchivo(String ruta) => File(ruta).readAsBytes();

/// Tope de un adjunto (multipart de `subirAdjunto`): 10 MiB.
const topeDeAdjuntoEnBytes = 10 * 1024 * 1024;

/// Un adjunto listo para subir; si falla, se conserva para reintentar sin volver
/// a elegirlo (regla 95.3.3).
class AdjuntoPorEnviar {
  const AdjuntoPorEnviar({
    required this.tipo,
    required this.bytes,
    required this.nombre,
    this.duracionMs,
  });
  final TipoMensaje tipo;
  final List<int> bytes;
  final String nombre;
  final int? duracionMs;
}

/// Sube el archivo (`subirAdjunto`, queda PENDIENTE) y recién después manda el
/// mensaje que lo usa por la cola (mismo `idCliente` en cada reintento). Devuelve
/// el fallo de la subida, si hubo; el del envío queda en la cola como pendiente.
Future<FalloDelChat?> enviarAdjunto(
  ApiDeConversaciones api,
  ColaDeEnvio cola,
  AdjuntoPorEnviar a,
) async {
  // El servidor corta en 10 MiB con un 413 (CU-152); la app lo dice antes de subir.
  if (a.bytes.length > topeDeAdjuntoEnBytes) {
    return const FalloDelChat(MotivoDelFallo.adjuntoNoAdmitido);
  }
  final Adjunto subido;
  try {
    subido = await api.subirAdjunto(
      cola.conversacionId,
      bytes: a.bytes,
      nombre: a.nombre,
      duracionMs: a.duracionMs,
    );
  } on FalloDelChat catch (f) {
    return f;
  }
  await cola.enviar(tipo: a.tipo, adjuntoId: subido.adjuntoId);
  return null;
}

/// El nombre que viaja en el multipart: solo la extensión importa (el servidor
/// decide el tipo por los primeros bytes); nunca la ruta del teléfono.
String nombreDeFoto(String ruta) {
  final punto = ruta.lastIndexOf('.');
  final ext = punto < 0 ? 'jpg' : ruta.substring(punto + 1).toLowerCase();
  return 'foto.$ext';
}
