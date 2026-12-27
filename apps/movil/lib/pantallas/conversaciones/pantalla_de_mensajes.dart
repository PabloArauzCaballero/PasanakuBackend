import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/chat/fila_de_chat.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../alianzas/rutas_de_la_tienda.dart';
import 'dominio/api_de_conversaciones.dart';
import 'estado/proveedores.dart';
import 'presentacion/hoja_de_visto_global.dart';
import 'presentacion/pagina_siguiente.dart';
import 'presentacion/resumen.dart';
import 'textos.dart';

/// «Mensajes»: los chats del cliente, más recientes primero, con los cuatro
/// estados (regla 95.2). Tocar uno abre `/conversaciones/:id`.
class PantallaDeMensajes extends ConsumerWidget {
  const PantallaDeMensajes({super.key, this.ahora});

  /// Solo para pruebas y capturas deterministas.
  final DateTime? ahora;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final lista = ref.watch(listaDeChatsProvider);
    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
              child: CabeceraDeSeccion(
                titulo: TextosDelChat.titulo,
                accion: BotonIcono(
                  icono: IconosDeMarca.filtros,
                  etiqueta: TextosDelChat.ajustesDelChat,
                  onPressed: () => abrirVistoGlobal(context),
                ),
              ),
            ),
            Expanded(
              child: EstadoDePantalla<PaginaDeConversaciones>(
                valor: lista,
                etiquetaDeCarga: TextosDelChat.cargando,
                tituloVacio: TextosDelChat.tituloVacio,
                mensajeVacio: TextosDelChat.vacio,
                iconoVacio: IconosDeMarca.tienda,
                accionVacio: Boton(
                  texto: TextosDelChat.irATienda,
                  onPressed: () => context.go(rutaDeLaTienda),
                ),
                vacio: (p) => p.elementos.isEmpty,
                reintentar: () => ref.invalidate(listaDeChatsProvider),
                exito: (p) => _Lista(
                  p,
                  ahora ?? DateTime.now(),
                  alFinal: ref.read(listaDeChatsProvider.notifier).cargarMas,
                  alRefrescar: () => ref.refresh(listaDeChatsProvider.future),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _Lista extends StatelessWidget {
  const _Lista(
    this.pagina,
    this.ahora, {
    required this.alFinal,
    required this.alRefrescar,
  });
  final Future<void> Function() alRefrescar;
  final PaginaDeConversaciones pagina;
  final DateTime ahora;
  final Future<FalloDelChat?> Function() alFinal;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final chats = pagina.elementos;
    final hayMas = pagina.proximoCursor != null;
    // H5.S2.M6: el tirón dibuja la marca de AportaYa (antes, `RefreshIndicator` de Material).
    return CustomScrollView(
      physics: const AlwaysScrollableScrollPhysics(
        parent: BouncingScrollPhysics(),
      ),
      slivers: [
        RefrescoDeMarca(alRefrescar: alRefrescar),
        SliverPadding(
          padding: const EdgeInsets.only(bottom: Espacio.s6),
          sliver: SliverList.separated(
            itemCount: chats.length + (hayMas ? 1 : 0),
            separatorBuilder: (_, _) => Divider(height: 1, color: t.border),
            itemBuilder: (context, i) {
              if (i == chats.length) {
                return PaginaSiguiente(
                  key: ValueKey(pagina.proximoCursor),
                  cargar: alFinal,
                  etiqueta: TextosDelChat.cargandoMasChats,
                );
              }
              final c = chats[i];
              // Lo no leído se ve antes de leer: fondo propio, además del nombre y el conteo.
              return Material(
                color: c.noLeidos > 0 ? t.surface : t.bg,
                child: FilaDeChat(
                  nombre: c.nombreSocio,
                  tinte: tinteDe(c.socioId),
                  ultimoMensaje: resumenDe(c.ultimoMensaje),
                  hora: horaDeLista(c.ultimoMensajeEn ?? c.creadaEn, ahora),
                  noLeidos: c.noLeidos,
                  silenciada: c.preferencias.silencio != Silencio.ninguno,
                  bloqueada: c.bloqueada,
                  onTap: () => context.push(
                    '/conversaciones/${Uri.encodeComponent(c.conversacionId)}',
                  ),
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}
