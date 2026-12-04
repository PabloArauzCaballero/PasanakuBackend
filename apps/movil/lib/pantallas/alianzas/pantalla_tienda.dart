import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos_de_la_tienda.dart';

/// La tienda de aliados (D1-b), alcanzable desde la barra.
///
/// **Estado honesto, no fachada.** El servicio `publicidad` no expone todavía un catálogo
/// para el participante, ni existe una compra o canje con débito de saldo
/// (`docs/trabajo/2026-12-04-corr-c-marketplace/evidencia/h3-inventario.md`). Mostrar
/// productos o precios sin ese contrato sería inventar datos de comercios; por eso la
/// pestaña dice que la tienda está en camino y ofrece lo que sí se puede hacer hoy.
class PantallaTienda extends StatelessWidget {
  const PantallaTienda({super.key});

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeLaTienda.titulo,
        cuerpo: SafeArea(
          top: false,
          child: ListView(
            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              const Align(
                alignment: Alignment.centerLeft,
                child: ChipEstado(
                  texto: TextosDeLaTienda.proximamente,
                  tono: Tono.info,
                ),
              ),
              const SizedBox(height: Espacio.s4),
              EstadoVacio(
                titulo: TextosDeLaTienda.vacioTitulo,
                mensaje: TextosDeLaTienda.vacioDetalle,
                icono: IconosDeMarca.tienda,
                accion: Boton(
                  key: const ValueKey('tienda-ir-a-mis-grupos'),
                  texto: TextosDeLaTienda.irAMisGrupos,
                  variante: BotonVariante.secundario,
                  onPressed: () => context.go('/pasanaku/mi-estado'),
                ),
              ),
              const SizedBox(height: Espacio.s4),
              Text(
                TextosDeLaTienda.mientrasTanto,
                textAlign: TextAlign.center,
                style: Tipo.cuerpoChico.copyWith(color: t.text2),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
