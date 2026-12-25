import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'accesos_a_soporte.dart';
import 'proveedores.dart';
import 'textos_de_tickets.dart';
import 'ticket.dart';

/// CU-160 · «Mis tickets»: el último movido primero, con los cuatro estados (95.2).
class PantallaMisTickets extends ConsumerWidget {
  const PantallaMisTickets({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    void nuevo() => context.push(rutaNuevoTicket);
    final lista = ref.watch(misTicketsProvider);
    final vacia = lista.value?.elementos.isEmpty ?? false;
    return Scaffold(
      bottomNavigationBar: vacia
          ? null
          : BarraDeAccion(
              hijo: Boton(
                texto: TextosDeTickets.pedirAyuda,
                variante: BotonVariante.primario,
                expandido: true,
                onPressed: nuevo,
              ),
            ),
      body: PantallaConCabecera(
        titulo: TextosDeTickets.misTickets,
        cuerpo: EstadoDePantalla<PaginaDeTickets>(
          valor: lista,
          etiquetaDeCarga: TextosDeTickets.cargandoTickets,
          vacio: (p) => p.elementos.isEmpty,
          tituloVacio: TextosDeTickets.sinTicketsTitulo,
          mensajeVacio: TextosDeTickets.sinTickets,
          iconoVacio: IconosDeMarca.chat,
          accionVacio: Boton(
            texto: TextosDeTickets.pedirAyuda,
            variante: BotonVariante.primario,
            onPressed: nuevo,
          ),
          reintentar: () => ref.invalidate(misTicketsProvider),
          exito: (p) => RefreshIndicator(
            onRefresh: () => ref.refresh(misTicketsProvider.future),
            child: ListView.separated(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(Espacio.s4),
              itemCount: p.elementos.length + (p.proximoCursor == null ? 0 : 1),
              separatorBuilder: (_, _) => const SizedBox(height: Espacio.s3),
              itemBuilder: (context, i) => i == p.elementos.length
                  ? const _VerMas()
                  : TarjetaDeTicket(ticket: p.elementos[i]),
            ),
          ),
        ),
      ),
    );
  }
}

/// El color acompaña a la palabra, nunca la reemplaza (95.4.6).
Tono tonoDe(EstadoDeTicket e) => switch (e) {
  EstadoDeTicket.esperandoPersona => Tono.aviso,
  EstadoDeTicket.resuelto => Tono.ok,
  EstadoDeTicket.cerrado => Tono.neutro,
  _ => Tono.info,
};

class TarjetaDeTicket extends StatelessWidget {
  const TarjetaDeTicket({super.key, required this.ticket});
  final Ticket ticket;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final k = ticket;
    return Tarjeta(
      onTap: () => context.push('$rutaMisTickets/${Uri.encodeComponent(k.id)}'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(k.asunto, style: Tipo.cuerpoFuerte.copyWith(color: t.text)),
          const SizedBox(height: Espacio.s1),
          Text(
            '${k.codigo} · ${k.categoria.texto}',
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s2),
          Wrap(
            spacing: Espacio.s2,
            runSpacing: Espacio.s1,
            children: [
              ChipEstado(texto: k.estado.texto, tono: tonoDe(k.estado)),
              if (k.noLeidos > 0)
                ChipEstado(
                  texto: TextosDeTickets.sinLeer(k.noLeidos),
                  tono: Tono.marca,
                  icono: IconosDeMarca.mensaje,
                ),
            ],
          ),
          const SizedBox(height: Espacio.s2),
          Text(
            Fecha.formatear(k.ultimoMovimientoEn),
            style: Tipo.cuerpoChico.copyWith(color: t.text3),
          ),
        ],
      ),
    );
  }
}

class _VerMas extends ConsumerStatefulWidget {
  const _VerMas();
  @override
  ConsumerState<_VerMas> createState() => _VerMasState();
}

class _VerMasState extends ConsumerState<_VerMas> {
  bool _cargando = false;

  Future<void> _cargar() async {
    setState(() => _cargando = true);
    try {
      await ref.read(misTicketsProvider.notifier).cargarMas();
    } on ErrorPresentable catch (e) {
      if (mounted) mostrarSnackbar(context, e.mensaje);
    } finally {
      if (mounted) setState(() => _cargando = false);
    }
  }

  @override
  Widget build(BuildContext context) => Boton(
    texto: TextosDeTickets.verMas,
    cargando: _cargando,
    onPressed: _cargar,
  );
}
