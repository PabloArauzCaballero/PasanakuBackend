import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'campo_de_resena.dart';
import 'dominio/cu141_calificar_compra.dart';
import 'dominio/errores_de_la_tienda.dart';
import 'dominio/mis_compras.dart';
import 'mostrar_hoja.dart';
import 'textos_de_mis_compras.dart';

/// La hoja «Calificá tu compra» (CU-141, H1.S5.M5): estrellas del producto y del comercio y
/// una reseña opcional. Lo escrito y las estrellas viven en esta hoja: un rechazo no los
/// borra. El rechazo por el texto va al campo; los demás (409, 404, red) arriba del botón.
/// Mientras se envía, el botón muestra «cargando» y no acepta otro toque.
class HojaDeCalificar extends ConsumerStatefulWidget {
  const HojaDeCalificar({super.key, required this.compra});
  final MiCompra compra;

  static Future<void> mostrar(BuildContext context, MiCompra compra) =>
      mostrarHojaDeLaTienda<void>(context, HojaDeCalificar(compra: compra));

  @override
  ConsumerState<HojaDeCalificar> createState() => _HojaDeCalificarState();
}

class _HojaDeCalificarState extends ConsumerState<HojaDeCalificar> {
  final _texto = TextEditingController();
  int _producto = 0;
  int _socio = 0;
  bool _intento = false;

  @override
  void dispose() {
    _texto.dispose();
    super.dispose();
  }

  void _enviar() {
    setState(() => _intento = true);
    if (_producto == 0 || _socio == 0) return;
    ref
        .read(calificarCompraProvider(widget.compra.compraId).notifier)
        .enviar(
          estrellasProducto: _producto,
          estrellasSocio: _socio,
          texto: _texto.text,
        );
  }

  @override
  Widget build(BuildContext context) {
    final envio = ref.watch(calificarCompraProvider(widget.compra.compraId));
    final teclado = MediaQuery.viewInsetsOf(context).bottom;
    final hecha = envio.value;
    if (hecha != null) {
      return HojaDeConfirmacion(
        key: const ValueKey('calificar-listo'),
        titulo: TextosDeMisCompras.listoTitulo,
        detalle: Alerta(
          titulo: hecha.textoFiltrado
              ? TextosDeMisCompras.listoTextoFiltrado
              : TextosDeMisCompras.listoDetalle,
          tono: Tono.ok,
        ),
        textoConfirmar: TextosDeMisCompras.entendido,
        onConfirmar: () {
          ref.invalidate(misComprasProvider);
          Navigator.of(context).maybePop();
        },
      );
    }
    final enviando = envio.isLoading;
    final error = envio.hasError ? envio.error : null;
    final delTexto = error is ErrorDeLaTienda && error.esDelTexto;
    String? faltan(int v) =>
        _intento && v == 0 ? TextosDeMisCompras.faltanEstrellas : null;
    return Padding(
      padding: EdgeInsets.only(bottom: teclado),
      child: SingleChildScrollView(
        child: HojaDeConfirmacion(
          key: const ValueKey('calificar-hoja'),
          titulo: TextosDeMisCompras.calificarTitulo,
          detalle: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                widget.compra.titulo,
                style: Tipo.cuerpo.copyWith(color: Tokens.of(context).text2),
              ),
              const SizedBox(height: Espacio.s3),
              ElegirEstrellas(
                key: const ValueKey('calificar-producto'),
                etiqueta: TextosDeMisCompras.estrellasProducto,
                icono: IconosDeMarca.inventario,
                valor: _producto,
                error: faltan(_producto),
                onChanged: enviando
                    ? null
                    : (v) => setState(() => _producto = v),
              ),
              ElegirEstrellas(
                key: const ValueKey('calificar-socio'),
                etiqueta: TextosDeMisCompras.estrellasSocio,
                icono: IconosDeMarca.tienda,
                valor: _socio,
                error: faltan(_socio),
                onChanged: enviando ? null : (v) => setState(() => _socio = v),
              ),
              const SizedBox(height: Espacio.s3),
              CampoDeResena(
                key: const ValueKey('calificar-texto'),
                etiqueta: TextosDeMisCompras.resena,
                ayuda: TextosDeMisCompras.resenaAyuda,
                controlador: _texto,
                habilitado: !enviando,
                error: delTexto ? error.mensaje : null,
              ),
              if (error != null && !delTexto) ...[
                const SizedBox(height: Espacio.s3),
                Alerta(
                  key: const ValueKey('calificar-error'),
                  titulo: mensajeDeError(error),
                  tono: Tono.error,
                ),
              ],
            ],
          ),
          textoConfirmar: TextosDeMisCompras.enviar,
          cargando: enviando,
          onConfirmar: enviando ? null : _enviar,
        ),
      ),
    );
  }
}

/// El mensaje para la persona, sea cual sea el fallo (nunca el texto crudo del backend).
String mensajeDeError(Object error) => switch (error) {
  ErrorDeLaTienda(:final mensaje) => mensaje,
  _ => errorDeLaTienda(error).mensaje,
};
