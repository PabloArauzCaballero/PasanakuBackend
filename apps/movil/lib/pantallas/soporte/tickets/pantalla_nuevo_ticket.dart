import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_de_seleccion.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../proveedores/idempotencia.dart';
import 'accesos_a_soporte.dart';
import 'fallo_de_soporte.dart';
import 'piezas_de_formulario.dart';
import 'proveedores.dart';
import 'textos_de_tickets.dart';
import 'ticket.dart';

/// CU-160 · Pedir ayuda. El botón nunca está apagado sin motivo: al tocarlo se señala lo
/// que falta y se lleva el foco ahí. Un fallo conserva todo lo escrito (95.3.3).
class PantallaNuevoTicket extends ConsumerStatefulWidget {
  const PantallaNuevoTicket({super.key, this.referencia, this.tema});

  /// Ya elegido por quien trajo a la persona (un aviso de seguridad); se puede cambiar.
  final CategoriaDeTicket? tema;
  final ReferenciaDeTicket? referencia;

  @override
  ConsumerState<PantallaNuevoTicket> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaNuevoTicket> {
  final _asunto = TextEditingController();
  final _descripcion = TextEditingController();
  final _focoTema = FocusNode();
  final _focoAsunto = FocusNode();
  final _focoDescripcion = FocusNode();
  late ReferenciaDeTicket? _referencia = widget.referencia;
  late CategoriaDeTicket? _tema = switch (_referencia?.tipo) {
    'MOVIMIENTO' => CategoriaDeTicket.billetera,
    'GRUPO' => CategoriaDeTicket.grupo,
    'COMPRA' => CategoriaDeTicket.tienda,
    _ => widget.tema,
  };
  bool _intento = false;
  bool _enviando = false;
  ErrorPresentable? _error;

  @override
  void dispose() {
    _asunto.dispose();
    _descripcion.dispose();
    _focoTema.dispose();
    _focoAsunto.dispose();
    _focoDescripcion.dispose();
    super.dispose();
  }

  bool get _asuntoMal => _asunto.text.trim().length < 3;
  bool get _descripcionMal => _descripcion.text.trim().isEmpty;

  Future<void> _enviar() async {
    if (_enviando) return;
    setState(() => _intento = true);
    if (_tema == null) return _focoTema.requestFocus();
    if (_asuntoMal) return _focoAsunto.requestFocus();
    if (_descripcionMal) return _focoDescripcion.requestFocus();
    setState(() {
      _enviando = true;
      _error = null;
    });
    final asunto = _asunto.text.trim();
    final descripcion = _descripcion.text.trim();
    const formulario = 'cu160-ticket';
    final claves = ref.read(idempotenciaProvider.notifier);
    final clave = claves.claveDe(
      formulario,
      contenido: huellaDe([
        _tema!.codigo,
        asunto,
        descripcion,
        _referencia?.id,
      ]),
    );
    try {
      final t = await ref
          .read(apiDeSoporteProvider)
          .abrirTicket(
            idCliente: clave,
            categoria: _tema!,
            asunto: asunto,
            descripcion: descripcion,
            referencia: _referencia,
          );
      claves.cerrar(formulario);
      ref.invalidate(misTicketsProvider);
      if (mounted) {
        context.pushReplacement('$rutaMisTickets/${Uri.encodeComponent(t.id)}');
      }
    } on Object catch (e) {
      final f = FalloDeSoporte.de(e);
      if (f.definitivo) claves.cerrar(formulario);
      if (mounted) setState(() => _error = f);
    } finally {
      if (mounted) setState(() => _enviando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final atencion = ref.watch(atencionDeSoporteProvider).value;
    const aire = SizedBox(height: Espacio.s4);
    void revisar(String _) => setState(() {});
    return Scaffold(
      bottomNavigationBar: PieConError(
        texto: TextosDeTickets.enviarTicket,
        cargando: _enviando,
        error: _error,
        onPressed: _enviar,
      ),
      body: PantallaConCabecera(
        titulo: TextosDeTickets.pedirAyuda,
        cuerpo: SingleChildScrollView(
          padding: const EdgeInsets.all(Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (atencion != null) ...[
                Text(
                  TextosDeTickets.cuandoContesta(atencion),
                  style: Tipo.cuerpoChico.copyWith(color: t.text2),
                ),
                aire,
              ],
              if (_referencia case final r?) ...[
                SobreQueOperacion(
                  tipo: r.tipo,
                  alQuitar: () => setState(() => _referencia = null),
                ),
                aire,
              ],
              CampoDeSeleccion<CategoriaDeTicket>(
                etiqueta: TextosDeTickets.tema,
                ejemplo: TextosDeTickets.temaEjemplo,
                ayuda: TextosDeTickets.temaAyuda,
                foco: _focoTema,
                valor: _tema,
                habilitado: !_enviando,
                opciones: [
                  for (final c in CategoriaDeTicket.values)
                    (valor: c, texto: c.texto, detalle: null),
                ],
                onElegida: (c) => setState(() => _tema = c),
                error: _intento && _tema == null
                    ? TextosDeTickets.faltaTema
                    : null,
              ),
              aire,
              Campo(
                etiqueta: TextosDeTickets.asunto,
                ejemplo: TextosDeTickets.asuntoEjemplo,
                controlador: _asunto,
                foco: _focoAsunto,
                habilitado: !_enviando,
                accionDeTeclado: TextInputAction.next,
                formateadores: [LengthLimitingTextInputFormatter(120)],
                onChanged: revisar,
                error: _intento && _asuntoMal
                    ? TextosDeTickets.faltaAsunto
                    : null,
              ),
              aire,
              Campo(
                etiqueta: TextosDeTickets.descripcion,
                ayuda: TextosDeTickets.descripcionAyuda,
                lineasDeAyuda: 4,
                lineas: 5,
                controlador: _descripcion,
                foco: _focoDescripcion,
                habilitado: !_enviando,
                tipoDeTeclado: TextInputType.multiline,
                accionDeTeclado: TextInputAction.newline,
                formateadores: [LengthLimitingTextInputFormatter(4000)],
                onChanged: revisar,
                error: _intento && _descripcionMal
                    ? TextosDeTickets.faltaDescripcion
                    : null,
              ),
              const SizedBox(height: Espacio.s2),
              Text(
                TextosDeTickets.fotoDespues,
                style: Tipo.cuerpoChico.copyWith(color: t.text2),
              ),
              aire,
              const OtraPuerta.alReclamo(),
            ],
          ),
        ),
      ),
    );
  }
}
