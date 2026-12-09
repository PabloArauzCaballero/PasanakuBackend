import 'package:aportaya_diseno/atomos/chip_elegible.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/catalogo_de_aliados.dart';
import 'dominio/filtros_de_la_tienda.dart';
import 'hoja_de_filtros.dart';
import 'opciones_de_filtros.dart';
import 'textos_de_filtros.dart';

/// La fila de filtros de la tienda: «Filtros (n)» abre la hoja y cada filtro puesto es un
/// chip con «Quitar» (se lee y se quita sin abrir la hoja). Reusa el átomo de los chips de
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
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
      child: Wrap(
        spacing: Espacio.s2,
        runSpacing: Espacio.s2,
        children: [
          ChipElegible(
            key: const ValueKey('tienda-abrir-filtros'),
            texto: TextosDeFiltros.filtrosConCuenta(f.enLaHoja),
            icono: IconosDeMarca.filtros,
            seleccionado: f.enLaHoja > 0,
            onTap: () async {
              final nuevos = await HojaDeFiltros.mostrar(context, f);
              if (nuevos != null) poner(nuevos);
            },
          ),
          if (f.categoria != null)
            ChipElegible(
              texto: nombreDeCategoria ?? f.categoria!,
              icono: IconosDeMarca.categoria,
              onCerrar: () => poner(f.con(categoria: () => null)),
            ),
          if (precio.isNotEmpty)
            ChipElegible(
              texto: precio,
              icono: IconosDeMarca.pagos,
              onCerrar: () =>
                  poner(f.con(precioMin: () => null, precioMax: () => null)),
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
        ],
      ),
    );
  }
}
