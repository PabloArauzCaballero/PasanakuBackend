import 'package:aportaya_diseno/atomos/chip_elegible.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/catalogo_de_aliados.dart';
import 'dominio/filtros_de_la_tienda.dart';
import 'hoja_de_filtros.dart';
import 'hoja_de_ubicacion.dart';
import 'opciones_de_filtros.dart';
import 'textos_de_filtros.dart';

/// La fila de filtros de la tienda: «Filtros (n)» abre la hoja completa; «Ubicación» y «Precio»
/// tienen su atajo; y cada filtro puesto es un chip con «Quitar» (se lee y se quita sin abrir
/// nada). Reusa el átomo de los chips de
/// filtro del sistema de diseño.
class ChipsDeLaTienda extends ConsumerWidget {
  const ChipsDeLaTienda({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final f = ref.watch(filtrosDeLaTiendaProvider);
    void poner(FiltrosDeLaTienda nuevos) =>
        ref.read(filtrosDeLaTiendaProvider.notifier).poner(nuevos);
    final nombreDeCategoria = ref
        .watch(categoriasDeLaTiendaProvider)
        .value
        ?.where((c) => c.codigo == f.categoria)
        .firstOrNull
        ?.nombre;
    final precio = TextosDeFiltros.chipPrecio(
      f.precioMin?.replaceAll('.', ','),
      f.precioMax?.replaceAll('.', ','),
    );
    Future<void> abrir({required bool soloPrecio}) async {
      final nuevos = await HojaDeFiltros.mostrar(
        context,
        f,
        soloPrecio: soloPrecio,
      );
      if (nuevos != null) poner(nuevos);
    }

    final chips = [
      ChipElegible(
        key: const ValueKey('tienda-abrir-filtros'),
        texto: TextosDeFiltros.filtrosConCuenta(f.enLaHoja),
        icono: IconosDeMarca.filtros,
        seleccionado: f.enLaHoja > 0,
        onTap: () => abrir(soloPrecio: false),
      ),
      ChipElegible(
        key: const ValueKey('tienda-ubicacion'),
        texto: f.zona == null
            ? TextosDeFiltros.ubicacion
            : TextosDeFiltros.aKm(f.zona!.radioKm),
        icono: IconosDeMarca.ubicacion,
        onTap: () async {
          final zona = await HojaDeUbicacion.mostrar(context, f.zona);
          if (zona != null) poner(f.con(zona: () => zona));
        },
        onCerrar: f.zona == null ? null : () => poner(f.con(zona: () => null)),
      ),
      ChipElegible(
        key: const ValueKey('tienda-precio'),
        texto: precio.isEmpty ? TextosDeFiltros.precioCorto : precio,
        icono: IconosDeMarca.pagos,
        onTap: () => abrir(soloPrecio: true),
        onCerrar: precio.isEmpty
            ? null
            : () => poner(f.con(precioMin: () => null, precioMax: () => null)),
      ),
      if (f.categoria != null)
        ChipElegible(
          texto: nombreDeCategoria ?? f.categoria!,
          icono: IconosDeMarca.categoria,
          onCerrar: () => poner(f.con(categoria: () => null)),
        ),
      if (f.entregaMaxDias case final d?)
        ChipElegible(
          texto: TextosDeFiltros.hastaDias(d),
          icono: IconosDeMarca.envio,
          onCerrar: () => poner(f.con(entregaMaxDias: () => null)),
        ),
      if (f.calificacionMin case final n?)
        ChipElegible(
          texto: TextosDeFiltros.desdeEstrellas(n),
          icono: IconosDeMarca.estrella,
          onCerrar: () => poner(f.con(calificacionMin: () => null)),
        ),
      if (f.orden != OrdenDeLaTienda.recientes)
        ChipElegible(
          texto: OpcionesDeFiltros.textoDe(f.orden),
          icono: IconosDeMarca.ordenar,
          onCerrar: () => poner(f.con(orden: OrdenDeLaTienda.recientes)),
        ),
    ];
    // Un renglón que se desliza: con varios filtros puestos no le come pantalla a las fotos.
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      padding: const EdgeInsets.symmetric(
        horizontal: Espacio.s4,
        vertical: Espacio.s2,
      ),
      child: Row(
        children: [
          for (final (i, chip) in chips.indexed) ...[
            if (i > 0) const SizedBox(width: Espacio.s2),
            chip,
          ],
        ],
      ),
    );
  }
}
