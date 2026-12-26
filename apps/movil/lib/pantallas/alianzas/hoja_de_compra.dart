import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'aviso_de_la_compra.dart';
import 'compra_protegida.dart';
import 'dominio/confirmacion_de_compra.dart';
import 'dominio/cu139_comprar_a_aliado.dart';
import 'dominio/mandar_compra.dart';
import 'dominio/oferta.dart';
import 'dominio/revisar_compra_en_duda.dart';
import 'dominio/sucursal.dart';
import 'mostrar_hoja.dart';
import 'rutas_de_la_tienda.dart';
import 'sucursales_de_retiro.dart';
import 'textos_de_la_tienda.dart';
import 'textos_de_retiro.dart';

/// La hoja que confirma una compra con saldo (CU-139): **qué**, **por cuánto**, **dónde se
/// retira** y qué pasa con la plata. El botón dice el importe. Mientras la compra está en curso
/// muestra «cargando» y no acepta otro toque (doble envío bloqueado); un error se muestra acá
/// mismo, con lo que pasó y qué hacer, sin perder lo elegido.
class HojaDeCompra extends ConsumerStatefulWidget {
  const HojaDeCompra({super.key, required this.oferta});
  final Oferta oferta;

  static Future<void> mostrar(BuildContext context, Oferta o) =>
      mostrarHojaDeLaTienda<void>(context, HojaDeCompra(oferta: o));

  @override
  ConsumerState<HojaDeCompra> createState() => _HojaDeCompraState();
}

class _HojaDeCompraState extends ConsumerState<HojaDeCompra> {
  bool _faltaElegir = false;
  bool _yendo = false;
  final _aviso = GlobalKey();

  /// Lleva la hoja al comienzo del aviso, aunque la persona ya hubiera bajado.
  void _mostrarElAviso() => WidgetsBinding.instance.addPostFrameCallback((_) {
    final contexto = _aviso.currentContext;
    if (!mounted || contexto == null) return;
    final cuanto = duracion(contexto, Movimiento.entrada);
    Scrollable.ensureVisible(contexto, duration: cuanto);
  });

  Future<void> _verMisCompras() async {
    setState(() => _yendo = true);
    final rutas = GoRouter.of(context);
    await revisarLaCompraEnDuda(ref, widget.oferta.id);
    if (!mounted) return;
    Navigator.of(context).pop();
    rutas.push(rutaDeMisCompras);
  }

  /// Compra en la sucursal elegida. Con varias hay que elegir una: no se adivina dónde quiere
  /// ir. Sin ninguna, la entrega se acuerda por mensaje.
  void _comprar(
    AsyncValue<List<SucursalDeRetiro>> traidas,
    String? elegida, {
    bool otra = false,
  }) {
    final sucursales = traidas.value ?? const <SucursalDeRetiro>[];
    // Sin saber qué sucursales hay no se compra: después no se puede cambiar dónde se retira.
    if (traidas.hasError || (sucursales.length > 1 && elegida == null)) {
      return setState(() => _faltaElegir = true);
    }
    ref
        .read(comprarAAliadoProvider.notifier)
        .enviar(
          publicacionId: widget.oferta.id,
          monto: widget.oferta.precio,
          sucursalId: elegida ?? sucursales.firstOrNull?.id,
          socioId: widget.oferta.socioId,
          aunqueHayaOtra: otra,
          confirmar: (operacion) => ref.read(confirmacionDeCompraProvider)(
            context,
            operacion,
            widget.oferta.socioNombre,
          ),
        );
  }

  /// La compra existe: se cierra la hoja y se abre su seguimiento, que es donde dice qué sigue
  /// (dónde y con qué código retirar). El aviso dice en qué está; solo RETENIDA es «hecha».
  void _verla(SalidaCompra compra) {
    final rutas = GoRouter.of(context);
    final aviso = TextosDeLaTienda.avisoDe(
      compra.estado,
      widget.oferta.socioNombre,
    );
    mostrarSnackbar(context, aviso);
    Navigator.of(context).pop();
    rutas.push(rutaDeMiCompra(compra.compraId));
  }

  @override
  Widget build(BuildContext context) {
    final compra = ref.watch(comprarAAliadoProvider);
    final o = widget.oferta;
    final importe = formatearMonto(monto: o.precio, moneda: o.moneda);
    ref.listen(comprarAAliadoProvider, (_, ahora) {
      final hecha = ahora.asData?.value;
      if (hecha != null) _verla(hecha);
      if (ahora.hasError && !ahora.isLoading) _mostrarElAviso();
    });
    final t = Tokens.of(context);
    final error = compra.hasError ? compra.error : null;
    final traidas = ref.watch(sucursalesDelSocioProvider(o.socioId));
    final sucursales = traidas.value ?? const <SucursalDeRetiro>[];
    final elegida = ref.watch(sucursalElegidaProvider(o.id));
    return HojaDeConfirmacion(
      key: const ValueKey('compra-confirmar'),
      titulo: TextosDeLaTienda.confirmarTitulo,
      detalle: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          // Arriba del detalle, y a la vista: se lee entero antes de volver a comprar.
          if (error != null) ...[
            AvisoDeLaCompra(
              key: _aviso,
              error: error,
              yendo: _yendo,
              alVerMisCompras: _verMisCompras,
              alHacerOtra: () => _comprar(traidas, elegida, otra: true),
            ),
            const SizedBox(height: Espacio.s3),
          ],
          Text(o.titulo, style: Tipo.cuerpo.copyWith(color: t.text)),
          Text(
            TextosDeLaTienda.de(o.socioNombre),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s2),
          Monto(
            monto: o.precio,
            moneda: o.moneda,
            etiqueta: TextosDeLaTienda.precio,
            estilo: Tipo.cifra.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s3),
          Text(
            sucursales.length > 1
                ? TextosDeRetiro.elegir
                : TextosDeRetiro.titulo,
            style: Tipo.campoEtiqueta.copyWith(color: t.text),
          ),
          SucursalesDelComercio(
            socioId: o.socioId,
            elegida: elegida,
            compacta: true,
            alElegir: compra.isLoading
                ? null
                : (s) {
                    ref
                        .read(sucursalElegidaProvider(o.id).notifier)
                        .elegir(s.id);
                    setState(() => _faltaElegir = false);
                  },
          ),
          if (_faltaElegir && !traidas.isLoading)
            Semantics(
              liveRegion: true,
              child: Text(
                traidas.hasError
                    ? TextosDeRetiro.faltanSucursales
                    : TextosDeRetiro.faltaElegir,
                key: const ValueKey('compra-falta-sucursal'),
                style: Tipo.cuerpoChico.copyWith(color: t.errTexto),
              ),
            ),
          const SizedBox(height: Espacio.s3),
          RetencionEnBreve(importe: importe),
          if (compra.isLoading && ref.watch(terminandoLaCompraProvider)) ...[
            const SizedBox(height: Espacio.s3),
            const Alerta(
              key: ValueKey('compra-terminando'),
              titulo: TextosDeLaTienda.terminando,
            ),
          ],
        ],
      ),
      textoConfirmar: TextosDeLaTienda.confirmar(importe),
      cargando: compra.isLoading,
      // Mientras llegan las sucursales no se compra: podría haber que elegir una.
      onConfirmar: compra.isLoading || traidas.isLoading || _yendo
          ? null
          : () => _comprar(traidas, elegida),
    );
  }
}
