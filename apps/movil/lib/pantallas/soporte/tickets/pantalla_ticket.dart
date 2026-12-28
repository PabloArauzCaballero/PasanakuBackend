import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../proveedores/sesion.dart';
import 'accesos_a_soporte.dart';
import 'fallo_de_soporte.dart';
import 'hilo_del_ticket.dart';
import 'mensajes_del_ticket.dart';
import 'redactor_de_soporte.dart';
import 'textos_de_tickets.dart';
import 'ticket.dart';

/// CU-160 · Un ticket: qué pasa con él, la conversación y dónde escribir. Los mensajes van
/// de abajo hacia arriba, el último pegado al redactor.
class PantallaTicket extends ConsumerWidget {
  const PantallaTicket({super.key, required this.ticketId});
  final String ticketId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final proveedor = hiloDelTicketProvider(ticketId);
    final hilo = ref.watch(proveedor);
    final acciones = ref.read(proveedor.notifier);
    final ticket = hilo.value?.ticket;
    // Con la cuenta suspendida se lee y se contesta; ni fotos ni cerrar (CU-160).
    final limitada = ref.watch(sesionProvider).limitada;
    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
              child: CabeceraDeSeccion(titulo: ticket?.codigo ?? ''),
            ),
            Expanded(
              child: EstadoDePantalla<EstadoDelHiloDeSoporte>(
                valor: hilo,
                etiquetaDeCarga: TextosDeTickets.cargandoHilo,
                mensajeVacio: '',
                reintentar: () => ref.invalidate(proveedor),
                exito: (s) => MensajesDelTicket(
                  estado: s,
                  alPedirAnteriores: () =>
                      _avisando(context, acciones.cargarAnteriores),
                  alCerrar: limitada ? null : () => _cerrar(context, acciones),
                  alCalificar: acciones.calificar,
                ),
              ),
            ),
            if (ticket?.estado == EstadoDeTicket.cerrado)
              BarraDeAccion(
                hijo: Boton(
                  texto: TextosDeTickets.abrirOtro,
                  expandido: true,
                  onPressed: () => context.push(rutaNuevoTicket),
                ),
              )
            else if (ticket != null)
              RedactorDeSoporte(
                conFoto: !limitada,
                enviar: (texto, foto) =>
                    acciones.enviar(texto: texto, rutaDeFoto: foto),
              ),
          ],
        ),
      ),
    );
  }

  Future<void> _avisando(
    BuildContext context,
    Future<void> Function() acto,
  ) async {
    try {
      await acto();
    } on Object catch (e) {
      if (context.mounted) {
        mostrarSnackbar(context, FalloDeSoporte.de(e).mensaje);
      }
    }
  }

  Future<void> _cerrar(BuildContext context, HiloDelTicket acciones) async {
    final si = await HojaDeConfirmacion.mostrar<bool>(
      context,
      hoja: Builder(
        builder: (hoja) => HojaDeConfirmacion(
          titulo: TextosDeTickets.cerrarTitulo,
          detalle: const Text(TextosDeTickets.cerrarDetalle),
          textoConfirmar: TextosDeTickets.cerrarConfirmar,
          onConfirmar: () => Navigator.pop(hoja, true),
          onCancelar: () => Navigator.pop(hoja, false),
        ),
      ),
    );
    if (si != true || !context.mounted) return;
    await _avisando(context, acciones.cerrar);
  }
}
