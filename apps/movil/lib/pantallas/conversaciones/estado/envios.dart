import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import '../dominio/cola_de_envio.dart';
import 'proveedores.dart';

/// La cola de envío de una conversación. No es `autoDispose`: salir del hilo no
/// pierde lo escrito ni corta un reintento (regla 95.3.3). Se rehace al cambiar
/// de sesión, así otra persona no ve lo que escribió la anterior.
final colaDeEnvioProvider = Provider.family<ColaDeEnvio, String>((ref, id) {
  ref.watch(generacionDeSesionProvider);
  final cola = ColaDeEnvio(
    conversacionId: id,
    api: ref.watch(apiDeConversacionesProvider),
    esperar: ref.watch(esperaDeReintentoProvider),
  );
  ref.onDispose(() => unawaited(cola.cerrar()));
  return cola;
});

/// Lo que se está escribiendo en una conversación y todavía no se mandó. Vive
/// lo mismo que la cola: mientras dure la sesión.
class Borrador extends Notifier<String> {
  Borrador(this.id);
  final String id;

  @override
  String build() {
    ref.watch(generacionDeSesionProvider);
    return '';
  }

  /// Lo que la persona va tecleando (lo anota la barra).
  void fijar(String texto) {
    if (texto != state) state = texto;
  }

  /// Devuelve a la barra un texto que no se pudo mandar; la barra lo muestra.
  /// Si ya hay algo escrito, lo recuperado va primero y lo nuevo no se pierde.
  void poner(String texto) => state = state.isEmpty ? texto : '$texto $state';
}

final borradorProvider = NotifierProvider.family<Borrador, String, String>(
  Borrador.new,
);
