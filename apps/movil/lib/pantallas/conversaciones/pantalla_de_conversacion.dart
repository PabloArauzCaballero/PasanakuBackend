import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../alianzas/rutas_de_la_tienda.dart';
import 'estado/envios.dart';
import 'estado/hilo.dart';
import 'estado/producto_del_hilo.dart';
import 'presentacion/burbuja_del_hilo.dart';
import 'presentacion/cinta_de_producto.dart';
import 'presentacion/hoja_de_acciones.dart';
import 'presentacion/pagina_siguiente.dart';
import 'textos.dart';

/// El hilo de una conversación con sus cuatro estados (regla 95.2). Los mensajes
/// van de abajo hacia arriba (el último, pegado a la barra de composición).
class PantallaDeConversacion extends ConsumerWidget {
  const PantallaDeConversacion({
    super.key,
    required this.conversacionId,
    this.composicion,
    this.contenido,
    this.alDenunciar,
    this.ahora,
  });

  final String conversacionId;

  /// La barra de composición (S4); `null` solo en pruebas del hilo.
  final Widget? composicion;
  final ContenidoDe? contenido;
  final void Function(Mensaje m)? alDenunciar;
  final DateTime? ahora;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final hilo = ref.watch(hiloProvider(conversacionId));
    final nombre = hilo.value?.conversacion.nombreSocio ?? '';
    return Scaffold(
      body: SafeArea(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
              child: CabeceraDeSeccion(
                titulo: nombre,
                accion: BotonIcono(
                  icono: IconosDeMarca.filtros,
                  etiqueta: TextosDelChat.ajustes,
                  onPressed: () => context.push(
                    '/conversaciones/${Uri.encodeComponent(conversacionId)}/ajustes',
                  ),
                ),
              ),
            ),
            if (hilo.value?.conversacion case final c?)
              if (ref.watch(
                    productoDelHiloProvider((
                      conversacionId: conversacionId,
                      origenId: c.publicacionOrigenId,
                    )),
                  )
                  case final p?)
                // `go` y no `push`: la ficha vive dentro de las pestañas, y apilarla sobre
                // el chat (que está encima de ellas) duplica las llaves del navegador.
                CintaDeProducto(
                  producto: p,
                  alTocar: () =>
                      context.go(rutaDeLaPublicacion(p.publicacionId)),
                ),
            Expanded(
              child: EstadoDePantalla<EstadoDelHilo>(
                valor: hilo,
                etiquetaDeCarga: TextosDelChat.cargandoHilo,
                tituloVacio: TextosDelChat.hiloVacio,
                mensajeVacio: TextosDelChat.hiloVacioDetalle,
                iconoVacio: IconosDeMarca.ayuda,
                vacio: (s) => s.mensajes.isEmpty && s.pendientes.isEmpty,
                reintentar: () => ref.invalidate(hiloProvider(conversacionId)),
                exito: (s) => _Mensajes(
                  estado: s,
                  alTope: ref
                      .read(hiloProvider(conversacionId).notifier)
                      .cargarAnteriores,
                  contenido: contenido,
                  alTocarLargo: (m) => _acciones(context, ref, m),
                  alReintentar: (id) => ref
                      .read(hiloProvider(conversacionId).notifier)
                      .cola
                      .reintentar(id),
                  alEditar: (id) => _editar(ref, id),
                ),
              ),
            ),
            ?composicion,
          ],
        ),
      ),
    );
  }

  /// Saca el envío fallido de la cola y devuelve lo escrito al campo. Un adjunto no
  /// tiene texto que editar: se descarta y se vuelve a elegir.
  void _editar(WidgetRef ref, String idCliente) {
    final entrada = ref
        .read(hiloProvider(conversacionId).notifier)
        .cola
        .recuperar(idCliente);
    final texto = entrada?.texto;
    if (texto != null) {
      ref.read(borradorProvider(conversacionId).notifier).poner(texto);
    }
  }

  Future<void> _acciones(BuildContext context, WidgetRef ref, Mensaje m) async {
    final accion = await elegirAccion(context, m, ahora: ahora);
    if (accion == null || !context.mounted) return;
    final hilo = ref.read(hiloProvider(conversacionId).notifier);
    final fallo = switch (accion) {
      Reaccionar(:final reaccion) => await hilo.reaccionar(m, reaccion),
      Borrar(:final alcance) => await hilo.borrar(m, alcance),
      Denunciar() => null,
    };
    if (accion is Denunciar) alDenunciar?.call(m);
    if (fallo != null && context.mounted) {
      mostrarSnackbar(context, fallo.mensaje);
    }
  }
}

class _Mensajes extends StatelessWidget {
  const _Mensajes({
    required this.estado,
    required this.alTocarLargo,
    required this.alReintentar,
    required this.alEditar,
    required this.alTope,
    this.contenido,
  });

  final EstadoDelHilo estado;
  final void Function(Mensaje) alTocarLargo;
  final void Function(String idCliente) alReintentar;
  final void Function(String idCliente) alEditar;
  final Future<FalloDelChat?> Function() alTope;
  final ContenidoDe? contenido;

  @override
  Widget build(BuildContext context) {
    final ms = estado.mensajes;
    final ps = estado.pendientes;
    return ListView.separated(
      reverse: true,
      padding: const EdgeInsets.all(Espacio.s4),
      // Con `reverse`, el último ítem queda arriba: ahí se piden los anteriores.
      itemCount: ms.length + ps.length + (estado.hayAnteriores ? 1 : 0),
      separatorBuilder: (_, _) => const SizedBox(height: Espacio.s2),
      itemBuilder: (context, i) {
        if (i < ps.length) {
          final p = ps[ps.length - 1 - i];
          return burbujaPendiente(
            p,
            onReintentar: () => alReintentar(p.idCliente),
            onEditar: () => alEditar(p.idCliente),
          );
        }
        if (i == ms.length + ps.length) {
          return PaginaSiguiente(
            key: ValueKey(ms.firstOrNull?.secuencia),
            cargar: alTope,
            etiqueta: TextosDelChat.cargandoAnteriores,
          );
        }
        final m = ms[ms.length - 1 - (i - ps.length)];
        return burbujaDeMensaje(
          m,
          contenido: contenido,
          onAcciones: () => alTocarLargo(m),
        );
      },
    );
  }
}
