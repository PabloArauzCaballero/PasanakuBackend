import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'campo_de_resena.dart';
import 'dominio/compra.dart';
import 'dominio/reclamo_de_entrega.dart';
import 'hoja_de_calificar.dart' show mensajeDeError;
import 'mostrar_hoja.dart';
import 'textos_del_reclamo.dart';

/// «No la recibí»: la persona cuenta qué pasó. Lo escrito queda si el envío falla, y no se manda dos
/// veces.
class HojaDelReclamo extends ConsumerStatefulWidget {
  const HojaDelReclamo({super.key, required this.compra});
  final Compra compra;

  static Future<void> mostrar(BuildContext context, Compra c) =>
      mostrarHojaDeLaTienda<void>(context, HojaDelReclamo(compra: c));

  @override
  ConsumerState<HojaDelReclamo> createState() => _HojaDelReclamoState();
}

class _HojaDelReclamoState extends ConsumerState<HojaDelReclamo> {
  final _motivo = TextEditingController();
  bool _intento = false;

  @override
  void dispose() {
    _motivo.dispose();
    super.dispose();
  }

  void _enviar() {
    setState(() => _intento = true);
    if (_motivo.text.trim().isEmpty) return;
    ref
        .read(responderReclamoProvider(widget.compra.id).notifier)
        .enviar(_motivo.text);
  }

  @override
  Widget build(BuildContext context) {
    final proveedor = responderReclamoProvider(widget.compra.id);
    final envio = ref.watch(proveedor);
    ref.listen(proveedor, (_, ahora) {
      if (ahora.asData?.value != true) return;
      mostrarSnackbar(context, TextosDelReclamo.enviado);
      Navigator.of(context).pop();
    });
    final enviando = envio.isLoading;
    final error = envio.hasError ? envio.error : null;
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: SingleChildScrollView(
        child: HojaDeConfirmacion(
          key: const ValueKey('reclamo-hoja'),
          titulo: TextosDelReclamo.hojaTitulo,
          detalle: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              CampoDeResena(
                key: const ValueKey('reclamo-motivo'),
                etiqueta: TextosDelReclamo.motivo,
                ayuda: TextosDelReclamo.motivoAyuda,
                controlador: _motivo,
                habilitado: !enviando,
                error: _intento && _motivo.text.trim().isEmpty
                    ? TextosDelReclamo.motivoVacio
                    : null,
              ),
              const SizedBox(height: Espacio.s2),
              Text(
                TextosDelReclamo.unaVez,
                style: Tipo.cuerpoChico.copyWith(
                  color: Tokens.of(context).text2,
                ),
              ),
              if (error != null) ...[
                const SizedBox(height: Espacio.s3),
                Alerta(
                  key: const ValueKey('reclamo-error'),
                  titulo: mensajeDeError(error),
                  tono: Tono.error,
                ),
              ],
            ],
          ),
          textoConfirmar: TextosDelReclamo.enviar,
          cargando: enviando,
          onConfirmar: enviando ? null : _enviar,
        ),
      ),
    );
  }
}
