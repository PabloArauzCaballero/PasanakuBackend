import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/selector_segmentado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'cabecera_del_socio.dart';
import 'dominio/mis_compras.dart';
import 'dominio/socio_de_la_tienda.dart';
import 'dominio/sucursal.dart';
import 'estadisticas_del_socio.dart';
import '../conversaciones/boton_escribir_al_socio.dart';
import 'listado_de_ofertas.dart';
import 'sucursales_de_retiro.dart';
import 'hoja_de_sugerir.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_del_socio.dart';

/// La página de un comercio (H1.S5.M4, CU-140 paso 5): cabecera, estadísticas y sus ofertas.
///
/// Dos lecturas con sus cuatro estados cada una: el perfil (404 → «no está en la tienda»,
/// igual para todo motivo) y el catálogo del socio (vacío que orienta, error con reintento).
/// «Sugerirle algo» aparece solo si «Mis compras» tiene una entregada de este socio.
class PantallaSocio extends ConsumerStatefulWidget {
  const PantallaSocio({super.key, required this.socioId});
  final String socioId;

  @override
  ConsumerState<PantallaSocio> createState() => _PantallaSocioState();
}

/// Qué se mira del comercio debajo de sus datos.
enum _Vista { ofertas, retiro, opiniones }

class _PantallaSocioState extends ConsumerState<PantallaSocio> {
  _Vista _vista = _Vista.ofertas;

  @override
  Widget build(BuildContext context) {
    final socioId = widget.socioId;
    final perfil = ref.watch(perfilDeSocioProvider(socioId));
    final esta = perfil.value != null && !perfil.hasError;
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelSocio.titulo,
        cuerpo: CustomScrollView(
          physics: const AlwaysScrollableScrollPhysics(
            parent: BouncingScrollPhysics(),
          ),
          slivers: [
            RefrescoDeMarca(
              alRefrescar: () {
                ref
                  ..invalidate(catalogoDelSocioProvider(socioId))
                  ..invalidate(sucursalesDelSocioProvider(socioId));
                return ref.refresh(perfilDeSocioProvider(socioId).future);
              },
            ),
            SliverPadding(
              padding: const EdgeInsets.all(Espacio.s4),
              sliver: SliverToBoxAdapter(
                child: EstadoDePantalla<PerfilPublicoDeSocio?>(
                  valor: perfil,
                  etiquetaDeCarga: TextosDelSocio.cargando,
                  esqueleto: const Esqueleto(filas: 4),
                  reintentar: () =>
                      ref.invalidate(perfilDeSocioProvider(socioId)),
                  vacio: (p) => p == null,
                  tituloVacio: TextosDelSocio.noEstaTitulo,
                  mensajeVacio: TextosDelSocio.noEstaDetalle,
                  iconoVacio: IconosDeMarca.tienda,
                  accionVacio: Boton(
                    key: const ValueKey('socio-volver'),
                    texto: TextosDelSocio.volver,
                    onPressed: () => context.go(rutaDeLaTienda),
                  ),
                  exito: (p) => _Perfil(perfil: p!),
                ),
              ),
            ),
            if (esta) ...[
              SliverPadding(
                padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
                sliver: SliverToBoxAdapter(
                  child: SelectorSegmentado<_Vista>(
                    opciones: const {
                      _Vista.ofertas: TextosDelSocio.vistaOfertas,
                      _Vista.retiro: TextosDelSocio.vistaRetiro,
                      _Vista.opiniones: TextosDelSocio.vistaOpiniones,
                    },
                    valor: _vista,
                    onChanged: (v) => setState(() => _vista = v),
                  ),
                ),
              ),
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(
                  Espacio.s4,
                  Espacio.s4,
                  Espacio.s4,
                  Espacio.s5,
                ),
                sliver: switch (_vista) {
                  _Vista.retiro => SliverToBoxAdapter(
                    child: _Sucursales(socioId: socioId),
                  ),
                  _Vista.opiniones => SliverToBoxAdapter(
                    child: EstadisticasDelSocio(perfil: perfil.value!),
                  ),
                  _Vista.ofertas => ListadoDeOfertas(
                    valor: ref.watch(catalogoDelSocioProvider(socioId)),
                    conSocio: false,
                    reintentar: () =>
                        ref.invalidate(catalogoDelSocioProvider(socioId)),
                    cargarMas: ref
                        .read(catalogoDelSocioProvider(socioId).notifier)
                        .cargarMas,
                    vacio: EstadoVacio(
                      titulo: TextosDelSocio.sinProductosTitulo,
                      mensaje: TextosDelSocio.sinProductosDetalle,
                      icono: IconosDeMarca.tienda,
                      accion: Boton(
                        texto: TextosDelSocio.volver,
                        onPressed: () => context.go(rutaDeLaTienda),
                      ),
                    ),
                  ),
                },
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// Lo que se lee del comercio antes de sus ofertas: quién es, cómo le va y escribirle.
class _Perfil extends ConsumerWidget {
  const _Perfil({required this.perfil});
  final PerfilPublicoDeSocio perfil;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final id = perfil.socioId;
    final puedeSugerir = ref.watch(puedeSugerirAProvider(id));
    final escribir = BotonEscribirAlSocio(
      key: const ValueKey('socio-mensaje'),
      socioId: id,
      expandido: true,
    );
    final sugerir = Boton(
      key: const ValueKey('socio-sugerir'),
      texto: TextosDelSocio.sugerir,
      icono: IconosDeMarca.idea,
      variante: BotonVariante.secundario,
      expandido: true,
      onPressed: () => HojaDeSugerir.mostrar(context, perfil),
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        CabeceraDelSocio(perfil: perfil),
        const SizedBox(height: Espacio.s4),
        if (!puedeSugerir || esTextoGrande(context)) ...[
          escribir,
          if (puedeSugerir) ...[const SizedBox(height: Espacio.s2), sugerir],
        ] else
          Row(
            children: [
              Expanded(child: escribir),
              const SizedBox(width: Espacio.s3),
              Expanded(child: sugerir),
            ],
          ),
      ],
    );
  }
}

/// Las sucursales en la página del comercio: tocar una la muestra en el mapa.
class _Sucursales extends StatefulWidget {
  const _Sucursales({required this.socioId});
  final String socioId;

  @override
  State<_Sucursales> createState() => _SucursalesState();
}

class _SucursalesState extends State<_Sucursales> {
  String? _enElMapa;

  @override
  Widget build(BuildContext context) => SucursalesDelComercio(
    socioId: widget.socioId,
    elegida: _enElMapa,
    alElegir: (s) => setState(() => _enElMapa = s.id),
  );
}
