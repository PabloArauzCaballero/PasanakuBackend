import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/mis_expedientes.dart';
import 'dominio/responder_el_caso.dart';
import 'rutas_del_expediente.dart';
import 'tarjeta_del_expediente.dart';
import 'textos_del_expediente.dart';
import 'tope_del_escrito.dart';

/// Contar qué pasó, o pedir otra revisión. Lo escrito queda al fallar el envío y también al salir y
/// volver; no se manda dos veces.
class PantallaEscritoDelCaso extends ConsumerStatefulWidget {
  const PantallaEscritoDelCaso({super.key, required this.pedido});
  final EscritoPedido pedido;

  @override
  ConsumerState<PantallaEscritoDelCaso> createState() =>
      _PantallaEscritoDelCasoState();
}

class _PantallaEscritoDelCasoState
    extends ConsumerState<PantallaEscritoDelCaso> {
  late final TextEditingController _texto;
  late final TextEditingController _comprobante;
  bool _falta = false;

  @override
  void initState() {
    super.initState();
    final b = ref.read(borradorProvider(widget.pedido));
    _texto = TextEditingController(text: b.texto);
    _comprobante = TextEditingController(text: b.comprobante);
  }

  @override
  void dispose() {
    _texto.dispose();
    _comprobante.dispose();
    super.dispose();
  }

  void _enviar() {
    setState(() => _falta = _texto.text.trim().isEmpty);
    if (_falta) return;
    ref.read(responderElCasoProvider(widget.pedido).notifier).enviar();
  }

  void _volver() => context.canPop()
      ? context.pop()
      : context.go(rutaDelExpediente(widget.pedido.expedienteId));

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final tipo = widget.pedido.tipo;
    final proveedor = responderElCasoProvider(widget.pedido);
    final borrador = ref.read(borradorProvider(widget.pedido).notifier);
    final envio = ref.watch(proveedor);
    final limite = ref
        .watch(miExpedienteProvider(widget.pedido.expedienteId))
        .value
        ?.limite;
    ref.listen(proveedor, (_, ahora) {
      if (ahora.asData?.value != Envio.recibido) return;
      mostrarSnackbar(context, TextosDelExpediente.enviado);
      _volver();
    });
    final enviando = envio.isLoading;
    final error = envio.hasError ? envio.error : null;
    final valeElAnterior = envio.value == Envio.valeElAnterior;
    const aire = SizedBox(height: Espacio.s4);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelExpediente.tituloDelEscrito(tipo),
        cuerpo: SafeArea(
          top: false,
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (limite != null) ...[
                  Text(
                    TextosDelExpediente.respondeHasta(fechaDelCaso(limite)),
                    style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                  ),
                  aire,
                ],
                Campo(
                  key: const ValueKey('caso-texto'),
                  etiqueta: TextosDelExpediente.campo(tipo),
                  ayuda: TextosDelExpediente.ayudaDelCampo(tipo),
                  lineasDeAyuda: 5,
                  controlador: _texto,
                  habilitado: !enviando,
                  error: _falta ? TextosDelExpediente.vacioElCampo : null,
                  lineas: 6,
                  accionDeTeclado: TextInputAction.newline,
                  tipoDeTeclado: TextInputType.multiline,
                  formateadores: const [
                    TextInputFormatter.withFunction(hastaElTope),
                  ],
                  onChanged: (v) => borrador.escribir(texto: v),
                ),
                ListenableBuilder(
                  listenable: _texto,
                  builder: (context, _) => Text(
                    TextosDelExpediente.contador(
                      _texto.text.length,
                      topeDelEscrito,
                    ),
                    textAlign: TextAlign.end,
                    style: Tipo.ayuda.copyWith(color: t.text3),
                  ),
                ),
                if (tipo == TipoDeEscrito.descargo) ...[
                  aire,
                  Campo(
                    key: const ValueKey('caso-comprobante'),
                    etiqueta: TextosDelExpediente.comprobante,
                    ayuda: TextosDelExpediente.comprobanteAyuda,
                    lineasDeAyuda: 5,
                    controlador: _comprobante,
                    habilitado: !enviando,
                    autocorreccion: false,
                    formateadores: [LengthLimitingTextInputFormatter(60)],
                    onChanged: (v) => borrador.escribir(comprobante: v),
                  ),
                ],
                aire,
                Text(
                  TextosDelExpediente.unaVez,
                  style: Tipo.cuerpoChico.copyWith(color: t.text2),
                ),
                if (error != null) ...[
                  aire,
                  Alerta(
                    key: const ValueKey('caso-error'),
                    titulo: TextosDelExpediente.fallo(error),
                    tono: Tono.error,
                  ),
                ],
                if (valeElAnterior) ...[
                  aire,
                  const Alerta(
                    key: ValueKey('caso-vale-el-anterior'),
                    titulo: TextosDelExpediente.valeElAnterior,
                    detalle: TextosDelExpediente.valeElAnteriorDetalle,
                    tono: Tono.aviso,
                  ),
                ],
                aire,
                Boton(
                  key: const ValueKey('caso-enviar'),
                  texto: valeElAnterior
                      ? TextosDelExpediente.verLoRecibido
                      : TextosDelExpediente.enviar,
                  variante: BotonVariante.primario,
                  expandido: true,
                  cargando: enviando,
                  onPressed: enviando
                      ? null
                      : valeElAnterior
                      ? _volver
                      : _enviar,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
