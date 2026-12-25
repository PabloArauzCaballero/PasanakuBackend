import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../soporte/tickets/accesos_a_soporte.dart' show rutaNuevoReclamo;
import 'mis_reclamos.dart';
import 'tarjeta_de_reclamo.dart';
import 'textos_del_reclamo.dart';

/// CU-52 · «Mis reclamos»: en qué está cada uno, hasta cuándo se responde y qué se
/// respondió, con los cuatro estados (95.2).
class PantallaMisReclamos extends ConsumerWidget {
  const PantallaMisReclamos({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    Future<void> nuevo() async {
      await context.push(rutaNuevoReclamo);
      if (context.mounted) ref.invalidate(misReclamosProvider);
    }

    final lista = ref.watch(misReclamosProvider);
    final vacia = lista.value?.items.isEmpty ?? false;
    return Scaffold(
      bottomNavigationBar: vacia
          ? null
          : BarraDeAccion(
              hijo: Boton(
                texto: TextosDelReclamo.titulo,
                variante: BotonVariante.primario,
                expandido: true,
                onPressed: nuevo,
              ),
            ),
      body: PantallaConCabecera(
        titulo: TextosDelReclamo.mios,
        cuerpo: EstadoDePantalla<PaginaDeMisReclamos>(
          valor: lista,
          etiquetaDeCarga: TextosDelReclamo.cargandoMios,
          vacio: (p) => p.items.isEmpty,
          tituloVacio: TextosDelReclamo.sinReclamosTitulo,
          mensajeVacio: TextosDelReclamo.sinReclamos,
          iconoVacio: IconosDeMarca.expediente,
          accionVacio: Boton(
            texto: TextosDelReclamo.titulo,
            variante: BotonVariante.primario,
            onPressed: nuevo,
          ),
          reintentar: () => ref.invalidate(misReclamosProvider),
          exito: (p) => RefreshIndicator(
            onRefresh: () => ref.refresh(misReclamosProvider.future),
            child: ListView.separated(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(Espacio.s4),
              itemCount: p.items.length + (p.proximoId == null ? 0 : 1),
              separatorBuilder: (_, _) => const SizedBox(height: Espacio.s3),
              itemBuilder: (context, i) => i == p.items.length
                  ? const _VerMas()
                  : TarjetaDeReclamo(reclamo: p.items[i]),
            ),
          ),
        ),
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
      await ref.read(misReclamosProvider.notifier).cargarMas();
    } on Object catch (e) {
      if (mounted) {
        mostrarSnackbar(
          context,
          e is ErrorPresentable ? e.mensaje : TextosDelReclamo.sinMas,
        );
      }
    } finally {
      if (mounted) setState(() => _cargando = false);
    }
  }

  @override
  Widget build(BuildContext context) => Boton(
    texto: TextosDelReclamo.verMas,
    cargando: _cargando,
    onPressed: _cargar,
  );
}
