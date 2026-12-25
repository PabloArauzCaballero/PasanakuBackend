import 'dart:async';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/api_de_conversaciones.dart';
import 'estado/producto_del_hilo.dart';
import 'estado/proveedores.dart';
import 'textos.dart';

/// «Escribir al socio»: inicia (o recupera, CU-151 devuelve la misma con 200) la
/// conversación y abre el hilo. Se bloquea mientras espera: dos toques no inician
/// dos pedidos (regla 95.3.4). Va en la ficha de la oferta, en la página del comercio y en
/// cada compra. Con [producto], el hilo lo muestra arriba y deja el [primerMensaje] escrito en
/// la barra: la persona lo cambia o lo manda, nunca sale solo.
class BotonEscribirAlSocio extends ConsumerStatefulWidget {
  const BotonEscribirAlSocio({
    super.key,
    required this.socioId,
    this.producto,
    this.primerMensaje = '',
    this.variante = BotonVariante.primario,
    this.expandido = false,
    this.soloIcono = false,
  });

  final String socioId;
  final ProductoDelHilo? producto;
  final String primerMensaje;
  final BotonVariante variante;
  final bool expandido;

  /// Sin el texto a la vista (barra angosta con letra grande); el lector lo dice igual.
  final bool soloIcono;

  @override
  ConsumerState<BotonEscribirAlSocio> createState() => _Estado();
}

class _Estado extends ConsumerState<BotonEscribirAlSocio> {
  bool _abriendo = false;

  Future<void> _abrir() async {
    if (_abriendo) return;
    setState(() => _abriendo = true);
    final producto = widget.producto;
    try {
      final c = await ref
          .read(apiDeConversacionesProvider)
          .iniciarConversacion(
            widget.socioId,
            publicacionId: producto?.publicacionId,
          );
      if (!mounted) return;
      if (producto != null) {
        ref
            .read(productosDeLosHilosProvider.notifier)
            .abrirCon(c, producto, widget.primerMensaje);
      }
      ref.invalidate(listaDeChatsProvider);
      // Sin esperar a que se cierre el hilo: si de ahí se vuelve con `go`, ese futuro no
      // termina nunca y el botón quedaba girando.
      unawaited(
        context.push(
          '/conversaciones/${Uri.encodeComponent(c.conversacionId)}',
        ),
      );
    } on FalloDelChat catch (f) {
      if (mounted) mostrarSnackbar(context, f.mensaje);
    } finally {
      if (mounted) setState(() => _abriendo = false);
    }
  }

  @override
  Widget build(BuildContext context) => widget.soloIcono
      ? BotonIcono(
          icono: IconosDeMarca.chat,
          etiqueta: TextosDelChat.escribirAlSocio,
          onPressed: _abriendo ? null : _abrir,
        )
      : Boton(
          texto: TextosDelChat.escribirAlSocio,
          variante: widget.variante,
          icono: IconosDeMarca.chat,
          expandido: widget.expandido,
          cargando: _abriendo,
          onPressed: _abriendo ? null : _abrir,
        );
}
