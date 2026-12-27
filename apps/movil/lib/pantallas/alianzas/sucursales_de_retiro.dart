import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../conversaciones/contenido/mapa_osm.dart';
import '../conversaciones/dominio/mapas.dart';
import '../conversaciones/estado/proveedores.dart';
import 'dominio/sucursal.dart';
import 'fila_de_sucursal.dart';
import 'textos_de_retiro.dart';

/// Por qué no se compró: falta elegir dónde retirar, o las sucursales no cargaron.
class FaltaLaSucursal extends StatelessWidget {
  const FaltaLaSucursal({super.key, required this.noCargaron});
  final bool noCargaron;

  @override
  Widget build(BuildContext context) => Semantics(
    liveRegion: true,
    child: Text(
      noCargaron ? TextosDeRetiro.faltanSucursales : TextosDeRetiro.faltaElegir,
      key: const ValueKey('compra-falta-sucursal'),
      style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).errTexto),
    ),
  );
}

/// Las sucursales de un comercio, traídas: sus cuatro estados sin tapar el resto de la ficha.
class SucursalesDelComercio extends ConsumerWidget {
  const SucursalesDelComercio({
    super.key,
    required this.socioId,
    this.elegida,
    this.alElegir,
    this.compacta = false,
  });

  final String socioId;
  final String? elegida;
  final ValueChanged<SucursalDeRetiro>? alElegir;

  /// Sin mapa ni horario completo: para elegir en la hoja de compra.
  final bool compacta;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    Widget texto(String que) =>
        Text(que, style: Tipo.cuerpo.copyWith(color: t.text2));
    return ref
        .watch(sucursalesDelSocioProvider(socioId))
        .when(
          skipLoadingOnRefresh: false,
          loading: () => Semantics(
            label: TextosDeRetiro.cargando,
            liveRegion: true,
            child: const Esqueleto(filas: 2),
          ),
          error: (_, _) => Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              texto(TextosDeRetiro.fallo),
              Boton(
                key: const ValueKey('sucursales-reintentar'),
                texto: TextosDeRetiro.reintentar,
                variante: BotonVariante.enlace,
                onPressed: () =>
                    ref.invalidate(sucursalesDelSocioProvider(socioId)),
              ),
            ],
          ),
          data: (todas) => todas.isEmpty
              ? texto(TextosDeRetiro.sinSucursales)
              : SucursalesDeRetiro(
                  sucursales: todas,
                  elegida: elegida,
                  alElegir: alElegir,
                  compacta: compacta,
                ),
        );
  }
}

/// Dónde se retira: hasta tres sucursales a la vista (el resto, con un toque), **un** mapa —el de
/// la elegida—, su horario y «Cómo llegar». Un mapa por pantalla y no uno por sucursal: es la
/// política de uso de las teselas de OpenStreetMap y la batería de la persona.
class SucursalesDeRetiro extends ConsumerStatefulWidget {
  const SucursalesDeRetiro({
    super.key,
    required this.sucursales,
    required this.elegida,
    this.alElegir,
    this.compacta = false,
    this.ahora,
  });

  final List<SucursalDeRetiro> sucursales;

  /// La marcada, o `null` si todavía no se eligió (el mapa muestra la primera).
  final String? elegida;

  /// `null` si no hay nada que elegir (el seguimiento de una compra).
  final ValueChanged<SucursalDeRetiro>? alElegir;

  /// Sin mapa ni horario completo: para elegir en la hoja de compra.
  final bool compacta;

  /// Solo para pruebas y capturas deterministas.
  final DateTime? ahora;

  static const aLaVista = 3;

  @override
  ConsumerState<SucursalesDeRetiro> createState() => _Estado();
}

class _Estado extends ConsumerState<SucursalesDeRetiro> {
  bool _todas = false;

  @override
  Widget build(BuildContext context) {
    final elegida = widget.sucursales
        .where((s) => s.id == widget.elegida)
        .firstOrNull;
    final alElegir = widget.sucursales.length > 1 ? widget.alElegir : null;
    // La elegida siempre a la vista, aunque esté al final de una lista larga.
    final orden = [
      ?elegida,
      for (final s in widget.sucursales)
        if (s.id != elegida?.id) s,
    ];
    final recorta = !_todas && orden.length > SucursalesDeRetiro.aLaVista;
    final visibles = recorta
        ? orden.take(SucursalesDeRetiro.aLaVista).toList()
        : widget.sucursales;
    final actual = elegida ?? widget.sucursales.first;
    final punto = actual.punto;
    final abridor = ref.read(abridorDeMapasProvider);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (punto != null && !widget.compacta) ...[
          ClipRRect(
            borderRadius: BorderRadius.circular(Radios.lg),
            child: SizedBox(
              height: Espacio.s7 * 3,
              child: Semantics(
                image: true,
                label: TextosDeRetiro.mapaDe(actual.nombre),
                child: MapaOsm(
                  // Otra sucursal, otro centro: el mapa se arma de nuevo.
                  key: ValueKey(actual.id),
                  centro: punto,
                  punto: punto,
                  // Quieto: dentro de una ficha que se desplaza, arrastrar es bajar.
                  interactivo: false,
                  conTeselas: ref.watch(teselasDelMapaProvider),
                  alAtribucion: () => abridor.abrir(urlDeDerechosOsm),
                ),
              ),
            ),
          ),
          const SizedBox(height: Espacio.s2),
        ],
        for (final s in visibles)
          FilaDeSucursal(
            sucursal: s,
            ahora: widget.ahora ?? DateTime.now(),
            conHorario: !widget.compacta,
            elegida: alElegir == null ? null : s.id == elegida?.id,
            alTocar: alElegir == null ? null : () => alElegir(s),
          ),
        if (recorta)
          Boton(
            key: const ValueKey('sucursales-ver-todas'),
            texto: TextosDeRetiro.verTodas(orden.length),
            variante: BotonVariante.enlace,
            onPressed: () => setState(() => _todas = true),
          ),
        if (punto != null && !widget.compacta)
          Align(
            alignment: Alignment.centerLeft,
            child: Boton(
              key: const ValueKey('sucursal-como-llegar'),
              texto: TextosDeRetiro.comoLlegar,
              icono: IconosDeMarca.ubicacion,
              variante: BotonVariante.enlace,
              onPressed: () => abridor.abrir(urlDeGoogleMaps(punto)),
            ),
          ),
      ],
    );
  }
}
