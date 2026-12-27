import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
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
import 'burbuja_de_soporte.dart';
import 'fallo_de_soporte.dart';
import 'hilo_del_ticket.dart';
import 'pantalla_mis_tickets.dart' show tonoDe;
import 'proveedores.dart';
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
                exito: (s) => _Mensajes(
                  estado: s,
                  alPedirAnteriores: () =>
                      _avisando(context, acciones.cargarAnteriores),
                  alCerrar: limitada ? null : () => _cerrar(context, acciones),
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

class _Mensajes extends ConsumerWidget {
  const _Mensajes({
    required this.estado,
    required this.alPedirAnteriores,
    required this.alCerrar,
  });
  final EstadoDelHiloDeSoporte estado;
  final VoidCallback alPedirAnteriores;
  final VoidCallback? alCerrar;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final k = estado.ticket;
    final ms = estado.mensajes;
    final aviso = TextosDeTickets.aviso(
      k.estado,
      k.estado == EstadoDeTicket.abierto
          ? ref.watch(atencionDeSoporteProvider).value
          : null,
    );
    final encabezado = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          header: true,
          child: Text(k.asunto, style: Tipo.titulo3.copyWith(color: t.text)),
        ),
        const SizedBox(height: Espacio.s2),
        Wrap(
          spacing: Espacio.s2,
          runSpacing: Espacio.s1,
          children: [
            ChipEstado(texto: k.estado.texto, tono: tonoDe(k.estado)),
            ChipEstado(texto: k.categoria.texto),
          ],
        ),
        if (k.referenciaTipo case final r?) ...[
          const SizedBox(height: Espacio.s2),
          Text(
            TextosDeTickets.sobre(r),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
        ],
        const SizedBox(height: Espacio.s3),
        if (estado.hayAnteriores)
          Boton(
            texto: TextosDeTickets.anteriores,
            variante: BotonVariante.enlace,
            onPressed: alPedirAnteriores,
          ),
      ],
    );
    final pie = Semantics(
      liveRegion: true,
      child: Alerta(
        titulo: aviso.titulo,
        detalle: aviso.detalle,
        tono: tonoDe(k.estado),
        accion: k.estado == EstadoDeTicket.cerrado || alCerrar == null
            ? null
            : Boton(
                texto: TextosDeTickets.cerrar,
                variante: BotonVariante.enlace,
                onPressed: alCerrar,
              ),
      ),
    );
    return ListView.separated(
      reverse: true,
      padding: const EdgeInsets.all(Espacio.s4),
      itemCount: ms.length + 2,
      separatorBuilder: (_, _) => const SizedBox(height: Espacio.s3),
      itemBuilder: (context, i) => i == 0
          ? pie
          : i == ms.length + 1
          ? encabezado
          : BurbujaDeSoporte(mensaje: ms[ms.length - i], ticketId: k.id),
    );
  }
}
