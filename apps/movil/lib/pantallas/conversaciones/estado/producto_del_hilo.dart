import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import '../../alianzas/dominio/catalogo_de_aliados.dart';
import '../../alianzas/dominio/oferta.dart';
import '../dominio/modelo.dart';
import 'envios.dart';

/// De qué producto se habla en una conversación.
typedef ProductoDelHilo = ({
  String publicacionId,
  String titulo,
  String precio,
  String moneda,
  String? foto,
});

ProductoDelHilo productoDe(Oferta o) => (
  publicacionId: o.id,
  titulo: o.titulo,
  precio: o.precio,
  moneda: o.moneda,
  foto: o.fotos.firstOrNull,
);

/// El producto desde el que la persona abrió cada conversación en esta sesión, con el primer
/// mensaje que se le sugirió. Con un comercio hay **una** sola conversación: si después le escribe
/// por otro producto, el contexto es el nuevo, no el primero.
class ProductosDeLosHilos
    extends
        Notifier<Map<String, ({ProductoDelHilo producto, String sugerido})>> {
  @override
  Map<String, ({ProductoDelHilo producto, String sugerido})> build() {
    ref.watch(generacionDeSesionProvider);
    return const {};
  }

  /// Fija el contexto y deja el primer mensaje escrito en la barra, **sin mandarlo**. Nunca pisa
  /// lo que la persona escribió: solo reemplaza un borrador vacío o la sugerencia anterior
  /// intacta. Si ya hablaban de este mismo producto, no vuelve a sugerir.
  void abrirCon(Conversacion c, ProductoDelHilo producto, String sugerido) {
    final id = c.conversacionId;
    final previo = state[id];
    final borrador = ref.read(borradorProvider(id));
    final libre = borrador.trim().isEmpty || borrador == previo?.sugerido;
    final hablabanDe = previo?.producto.publicacionId ?? c.publicacionOrigenId;
    // Al iniciar desde un producto, el servidor deja un aviso suyo en el hilo: eso no es hablar.
    final soloElAviso = c.ultimoMensaje?.tipo == TipoMensaje.sistema;
    final yaHablaron =
        c.ultimaSecuencia > 0 &&
        !soloElAviso &&
        hablabanDe == producto.publicacionId;
    if (libre && !yaHablaron) {
      ref.read(borradorProvider(id).notifier).fijar(sugerido);
    }
    state = {...state, id: (producto: producto, sugerido: sugerido)};
  }
}

final productosDeLosHilosProvider =
    NotifierProvider<
      ProductosDeLosHilos,
      Map<String, ({ProductoDelHilo producto, String sugerido})>
    >(ProductosDeLosHilos.new);

/// El producto de un hilo: el de esta sesión o, al volver otro día, el que guardó el servidor al
/// iniciar la conversación. `null` si no hay o si la oferta ya no está a la venta.
final productoDelHiloProvider = Provider.autoDispose
    .family<ProductoDelHilo?, ({String conversacionId, String? origenId})>((
      ref,
      hilo,
    ) {
      final deLaSesion = ref.watch(
        productosDeLosHilosProvider.select(
          (m) => m[hilo.conversacionId]?.producto,
        ),
      );
      if (deLaSesion != null) return deLaSesion;
      final origen = hilo.origenId;
      if (origen == null) return null;
      final oferta = ref.watch(publicacionDeAliadoProvider(origen)).value;
      return oferta == null ? null : productoDe(oferta);
    });
