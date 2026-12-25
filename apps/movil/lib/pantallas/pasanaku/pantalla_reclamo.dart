import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_de_seleccion.dart';
import 'package:aportaya_diseno/atomos/campo_monto.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../soporte/tickets/accesos_a_soporte.dart' show rutaNuevoTicket;
import '../soporte/tickets/piezas_de_formulario.dart';
import 'reclamo_ingresado.dart';
import 'reclamo_propio.dart';
import 'textos_del_reclamo.dart';

/// CU-52 · Hacer un reclamo formal (`POST /reclamos/propios`). Explica en qué se
/// diferencia de un ticket antes de pedir nada. Un fallo conserva lo escrito.
class PantallaReclamo extends ConsumerStatefulWidget {
  const PantallaReclamo({super.key});

  @override
  ConsumerState<PantallaReclamo> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaReclamo> {
  final _descripcion = TextEditingController();
  final _producto = TextEditingController();
  final _importe = TextEditingController();
  final _focoImporte = FocusNode();
  final _focoMotivo = FocusNode();
  final _focoProducto = FocusNode();
  final _focoDescripcion = FocusNode();
  CategoriaDeReclamo? _motivo;
  bool _intento = false;

  @override
  void dispose() {
    _descripcion.dispose();
    _producto.dispose();
    _importe.dispose();
    _focoImporte.dispose();
    _focoMotivo.dispose();
    _focoProducto.dispose();
    _focoDescripcion.dispose();
    super.dispose();
  }

  bool get _productoMal => _producto.text.trim().isEmpty;
  bool get _descripcionMal => _descripcion.text.trim().isEmpty;

  void _enviar() {
    setState(() => _intento = true);
    if (_motivo == null) return _focoMotivo.requestFocus();
    if (_productoMal) return _focoProducto.requestFocus();
    if (_descripcionMal) return _focoDescripcion.requestFocus();
    // Lo que no es un importe no se manda callado como si no se hubiera escrito.
    final monto = CampoMonto.aCadenaDelContrato(_importe.text);
    if (monto == null && _importe.text.trim().isNotEmpty) {
      return _focoImporte.requestFocus();
    }
    ref.read(ingresarReclamoProvider.notifier).enviar((
      categoria: _motivo!,
      producto: _producto.text.trim(),
      descripcion: _descripcion.text.trim(),
      monto: monto,
    ));
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final envio = ref.watch(ingresarReclamoProvider);
    final hecho = envio.value;
    if (hecho != null) return ReclamoIngresado(reclamo: hecho);
    final enviando = envio.isLoading;
    final error = envio.error;
    final lectura = CampoMonto.lecturaDe(_importe.text, 'BOB');
    const aire = SizedBox(height: Espacio.s4);
    return Scaffold(
      bottomNavigationBar: PieConError(
        texto: TextosDelReclamo.enviar,
        cargando: enviando,
        error: !enviando && error is ErrorPresentable ? error : null,
        onPressed: _enviar,
      ),
      body: PantallaConCabecera(
        titulo: TextosDelReclamo.titulo,
        cuerpo: SingleChildScrollView(
          padding: const EdgeInsets.all(Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                TextosDelReclamo.queEs,
                style: Tipo.cuerpo.copyWith(color: t.text2),
              ),
              aire,
              const OtraPuerta(
                titulo: TextosDelReclamo.prefieroConsultar,
                detalle: TextosDelReclamo.prefieroConsultarDetalle,
                accion: TextosDelReclamo.consultar,
                ruta: rutaNuevoTicket,
              ),
              aire,
              CampoDeSeleccion<CategoriaDeReclamo>(
                etiqueta: TextosDelReclamo.motivo,
                ejemplo: TextosDelReclamo.motivoEjemplo,
                foco: _focoMotivo,
                valor: _motivo,
                habilitado: !enviando,
                opciones: [
                  for (final c in categoriasDeReclamo.entries)
                    (valor: c.key, texto: c.value, detalle: null),
                ],
                onElegida: (v) => setState(() => _motivo = v),
                error: _intento && _motivo == null
                    ? TextosDelReclamo.faltaMotivo
                    : null,
              ),
              aire,
              Campo(
                etiqueta: TextosDelReclamo.producto,
                ejemplo: TextosDelReclamo.productoEjemplo,
                controlador: _producto,
                foco: _focoProducto,
                habilitado: !enviando,
                formateadores: [
                  LengthLimitingTextInputFormatter(largoDeProducto),
                ],
                onChanged: (_) => setState(() {}),
                error: _intento && _productoMal
                    ? TextosDelReclamo.faltaProducto
                    : null,
              ),
              aire,
              Campo(
                etiqueta: TextosDelReclamo.descripcion,
                ayuda: TextosDelReclamo.descripcionAyuda,
                lineasDeAyuda: 4,
                lineas: 5,
                controlador: _descripcion,
                foco: _focoDescripcion,
                habilitado: !enviando,
                tipoDeTeclado: TextInputType.multiline,
                accionDeTeclado: TextInputAction.newline,
                formateadores: [LengthLimitingTextInputFormatter(2000)],
                onChanged: (_) => setState(() {}),
                error: _intento && _descripcionMal
                    ? TextosDelReclamo.faltaDescripcion
                    : null,
              ),
              aire,
              // Las reglas de `CampoMonto` con el texto a mano: ese átomo avisa lo mismo
              // por «vacío» que por «mal escrito», y acá vacío es válido.
              Campo(
                etiqueta: TextosDelReclamo.monto,
                prefijo: 'Bs',
                controlador: _importe,
                foco: _focoImporte,
                habilitado: !enviando,
                tipoDeTeclado: const TextInputType.numberWithOptions(
                  decimal: true,
                ),
                formateadores: [
                  FilteringTextInputFormatter.allow(RegExp('[0-9.,]')),
                  LengthLimitingTextInputFormatter(14),
                ],
                ayuda: lectura.ayuda,
                error: lectura.error,
                onChanged: (_) => setState(() {}),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
