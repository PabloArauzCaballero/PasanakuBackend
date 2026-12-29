import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';

typedef Invitado = ({String grupoId, String telefono});
typedef PedidoDeInvitacion = ({
  String grupoId,
  String telefono,
  String canal,
  String? nombre,
});

/// Lo que se recuerda de las personas invitadas: solo en memoria y solo mientras dura la sesión.
/// Se vacía apenas cambia, sin esperar a que alguna pantalla lo vuelva a leer.
class MemoriaDeLaSesion<K> extends Notifier<Map<K, String>> {
  @override
  Map<K, String> build() {
    final sesion = ref.watch(sesionProvider);
    var generacion = sesion.generacion;
    void alCambiar() {
      if (sesion.generacion == generacion) return;
      generacion = sesion.generacion;
      state = {};
    }

    sesion.addListener(alCambiar);
    ref.onDispose(() => sesion.removeListener(alCambiar));
    return {};
  }

  void recordar(K clave, String valor) => state = {...state, clave: valor};

  void olvidar(K clave) => state = {...state}..remove(clave);

  void olvidarValor(String valor) =>
      state = {...state}..removeWhere((_, v) => v == valor);
}

/// El identificador de cada invitación hecha en esta sesión, para ofrecer anularla junto a su número
/// (la lista del servidor lo trae enmascarado y no permite reconocerla por el número completo).
final invitacionesHechasProvider =
    NotifierProvider<MemoriaDeLaSesion<Invitado>, Map<Invitado, String>>(
      MemoriaDeLaSesion.new,
    );

/// Con qué nombre al azar se guardó la clave de idempotencia de cada pedido. Las claves sobreviven
/// a la sesión, así que ahí no puede ir el teléfono.
final pedidosDeInvitacionProvider =
    NotifierProvider<
      MemoriaDeLaSesion<PedidoDeInvitacion>,
      Map<PedidoDeInvitacion, String>
    >(MemoriaDeLaSesion.new);
