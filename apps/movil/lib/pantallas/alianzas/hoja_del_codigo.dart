import 'dart:async';

import 'package:aportaya_diseno/atomos/codigo_q_r.dart';
import 'package:aportaya_diseno/atomos/girador.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cuenta_regresiva.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/compra.dart';
import 'dominio/cu160_codigo_de_entrega.dart';
import 'dominio/mis_compras.dart';
import 'mostrar_hoja.dart';
import 'textos_de_mis_compras.dart';

/// El código que se muestra al retirar: un QR, los ocho dígitos y cuánto le queda. Se pide al
/// abrir y se olvida al cerrar. Mientras está a la vista mira si el comercio ya confirmó: cuando
/// pasa, se cierra sola y lo dice.
class HojaDelCodigo extends ConsumerStatefulWidget {
  const HojaDelCodigo({super.key, required this.compraId});
  final String compraId;

  static Future<void> mostrar(BuildContext context, Compra c) =>
      mostrarHojaDeLaTienda<void>(context, HojaDelCodigo(compraId: c.id));

  @override
  ConsumerState<HojaDelCodigo> createState() => _HojaDelCodigoState();
}

class _HojaDelCodigoState extends ConsumerState<HojaDelCodigo> {
  late final Timer _mirar;
  bool _vencido = false;

  @override
  void initState() {
    super.initState();
    _mirar = Timer.periodic(
      cadaCuantoSeMiraLaEntrega,
      (_) => ref.read(misComprasProvider.notifier).mirar(),
    );
  }

  @override
  void dispose() {
    _mirar.cancel();
    super.dispose();
  }

  void _otro() {
    setState(() => _vencido = false);
    ref.invalidate(codigoDeEntregaProvider(widget.compraId));
  }

  @override
  Widget build(BuildContext context) {
    final codigo = ref.watch(codigoDeEntregaProvider(widget.compraId));
    ref.listen(miCompraProvider(widget.compraId), (_, ahora) {
      if (ahora.value?.entregada != true) return;
      mostrarSnackbar(context, TextosDeMisCompras.codigoListo);
      Navigator.of(context).pop();
    });
    final t = Tokens.of(context);
    void cerrar() => Navigator.of(context).pop();
    return HojaDeConfirmacion(
      key: const ValueKey('hoja-del-codigo'),
      titulo: TextosDeMisCompras.codigoTitulo,
      // Pedir otro anula el que se está mostrando: es lo principal solo cuando venció.
      textoConfirmar: _vencido
          ? TextosDeMisCompras.codigoOtro
          : TextosDeMisCompras.codigoCerrar,
      onConfirmar: _vencido ? _otro : cerrar,
      textoCancelar: _vencido
          ? TextosDeMisCompras.codigoCerrar
          : TextosDeMisCompras.codigoOtro,
      onCancelar: _vencido ? cerrar : _otro,
      detalle: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Alerta(
            titulo: TextosDeMisCompras.codigoCuando,
            tono: Tono.aviso,
          ),
          const SizedBox(height: Espacio.s4),
          if (_vencido)
            Text(
              TextosDeMisCompras.codigoVencido,
              key: const ValueKey('codigo-vencido'),
              textAlign: TextAlign.center,
              style: Tipo.cuerpo.copyWith(color: t.text),
            )
          else
            EstadoDePantalla<CodigoDeEntrega>(
              valor: codigo,
              omitirSkeletonAlActualizar: false,
              etiquetaDeCarga: TextosDeMisCompras.codigoCargando,
              esqueleto: const SizedBox(
                height: Espacio.s7 * 4,
                child: Center(child: Girador()),
              ),
              mensajeVacio: '',
              reintentar: _otro,
              exito: (c) => _Codigo(
                codigo: c,
                alVencer: () => setState(() => _vencido = true),
              ),
            ),
        ],
      ),
    );
  }
}

class _Codigo extends StatelessWidget {
  const _Codigo({required this.codigo, required this.alVencer});
  final CodigoDeEntrega codigo;
  final VoidCallback alVencer;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = codigo;
    return Column(
      children: [
        CodigoQR(
          contenido: c.contenidoQr,
          etiqueta: TextosDeMisCompras.codigoQr,
        ),
        const SizedBox(height: Espacio.s3),
        Semantics(
          // Dígito por dígito: leído como un número de ocho cifras no se puede dictar.
          label: c.codigo.split('').join(' '),
          excludeSemantics: true,
          child: FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(
              c.enGrupos,
              style: Tipo.titulo1.copyWith(
                color: t.text,
                letterSpacing: Espacio.s1 / 2,
                fontFeatures: const [FontFeature.tabularFigures()],
              ),
            ),
          ),
        ),
        const SizedBox(height: Espacio.s2),
        CuentaRegresiva(
          key: ValueKey(c.venceEn),
          vence: c.venceEn,
          etiqueta: TextosDeMisCompras.codigoVence,
          alVencer: alVencer,
        ),
      ],
    );
  }
}
