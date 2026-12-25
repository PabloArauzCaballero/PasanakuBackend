import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'boton_de_guardar.dart';
import 'dominio/guardados.dart';
import 'listado_de_ofertas.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_la_tienda.dart';

/// Las ofertas que la persona guardó. Quitar una marca no la saca de la lista en el momento: se
/// puede volver a guardar si fue sin querer; al refrescar ya no está.
class PantallaGuardados extends ConsumerWidget {
  const PantallaGuardados({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) => Scaffold(
    body: PantallaConCabecera(
      titulo: TextosDeLaTienda.guardados,
      cuerpo: CustomScrollView(
        physics: const AlwaysScrollableScrollPhysics(
          parent: BouncingScrollPhysics(),
        ),
        slivers: [
          RefrescoDeMarca(
            alRefrescar: () => ref.refresh(ofertasGuardadasProvider.future),
          ),
          SliverPadding(
            padding: const EdgeInsets.all(Espacio.s4),
            sliver: ListadoDeOfertas(
              valor: ref.watch(ofertasGuardadasProvider),
              reintentar: () => ref.invalidate(ofertasGuardadasProvider),
              cargarMas: ref.read(ofertasGuardadasProvider.notifier).cargarMas,
              vacio: EstadoVacio(
                titulo: TextosDeLaTienda.sinGuardados,
                mensaje: TextosDeLaTienda.sinGuardadosDetalle,
                icono: iconoDeGuardar,
                accion: Boton(
                  key: const ValueKey('guardados-ir-a-la-tienda'),
                  texto: TextosDeLaTienda.volverALaTienda,
                  onPressed: () => context.go(rutaDeLaTienda),
                ),
              ),
            ),
          ),
        ],
      ),
    ),
  );
}
