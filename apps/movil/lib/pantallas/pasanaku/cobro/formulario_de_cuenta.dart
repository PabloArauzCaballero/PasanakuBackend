import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_de_seleccion.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../../dominio/errores.dart';
import 'dominio/mi_cobro.dart';
import 'dominio/puerto_del_cobro.dart';
import 'campos_de_cuenta.dart';
import 'textos_del_cobro.dart';

/// Registrar la cuenta destino (CU-18). Lo escrito se conserva ante un rechazo, el botón
/// se bloquea mientras guarda y el error del servidor va al campo que corresponde.
class FormularioDeCuenta extends StatefulWidget {
  const FormularioDeCuenta({
    super.key,
    required this.registrar,
    required this.alGuardar,
  });

  /// `null`: la persona no confirmó con su código; no cambió nada y sigue lo escrito.
  final Future<CuentaDestino?> Function(DatosDeCuenta) registrar;
  final ValueChanged<CuentaDestino> alGuardar;

  @override
  State<FormularioDeCuenta> createState() => _FormularioDeCuentaState();
}

class _FormularioDeCuentaState extends State<FormularioDeCuenta> {
  final _banco = TextEditingController();
  final _numero = TextEditingController();
  final _titular = TextEditingController();
  final _documento = TextEditingController();
  TipoDeCuenta _tipo = TipoDeCuenta.ahorro;
  String _moneda = 'BOB';
  bool _guardando = false;
  Map<CampoDeCuenta, String> _errores = const {};
  String? _errorGeneral;

  @override
  void dispose() {
    for (final c in [_banco, _numero, _titular, _documento]) {
      c.dispose();
    }
    super.dispose();
  }

  Map<CampoDeCuenta, String> _validar() {
    final digitos = _numero.text.replaceAll(RegExp(r'\D'), '');
    return {
      if (_banco.text.trim().isEmpty) CampoDeCuenta.banco: TextosDelCobro.falta,
      if (digitos.isEmpty)
        CampoDeCuenta.numero: TextosDelCobro.falta
      else if (digitos.length < 6)
        CampoDeCuenta.numero: TextosDelCobro.numeroCorto,
      if (_titular.text.trim().isEmpty)
        CampoDeCuenta.titular: TextosDelCobro.falta,
      if (_documento.text.trim().isEmpty)
        CampoDeCuenta.documento: TextosDelCobro.falta,
    };
  }

  Future<void> _guardar() async {
    if (_guardando) return;
    final errores = _validar();
    setState(() {
      _errores = errores;
      _errorGeneral = null;
    });
    if (errores.isNotEmpty) return;
    setState(() => _guardando = true);
    try {
      final cuenta = await widget.registrar(
        DatosDeCuenta(
          tipo: _tipo,
          entidadFinanciera: _banco.text,
          numeroCuenta: _numero.text,
          titularNombre: _titular.text,
          titularDocumento: _documento.text,
          moneda: _moneda,
        ),
      );
      if (mounted && cuenta != null) widget.alGuardar(cuenta);
    } catch (e) {
      if (!mounted) return;
      final campo = e is ErrorDeApi ? campoDelRechazo(e.codigo) : null;
      final mensaje = e is ErrorPresentable
          ? e.mensaje
          : mensajeDe('', estado: 500);
      setState(() {
        if (campo != null) {
          _errores = {campo: mensaje};
        } else {
          _errorGeneral = mensaje;
        }
      });
    } finally {
      if (mounted) setState(() => _guardando = false);
    }
  }

  Widget _texto(
    CampoDeCuenta c,
    TextEditingController ctl,
    String etiqueta, {
    String? ayuda,
    String? ejemplo,
    bool numerico = false,
  }) => Padding(
    padding: const EdgeInsets.only(bottom: Espacio.s3),
    child: Campo(
      etiqueta: etiqueta,
      controlador: ctl,
      ayuda: ayuda,
      ejemplo: ejemplo,
      error: _errores[c],
      habilitado: !_guardando,
      tipoDeTeclado: numerico ? TextInputType.number : TextInputType.text,
      formateadores: numerico
          ? [FilteringTextInputFormatter.allow(RegExp(r'[0-9 ]'))]
          : null,
      autocorreccion: false,
      accionDeTeclado: TextInputAction.next,
    ),
  );

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        CampoDeSeleccion<TipoDeCuenta>(
          etiqueta: TextosDelCobro.tipo,
          valor: _tipo,
          habilitado: !_guardando,
          opciones: [
            for (final t in TipoDeCuenta.values)
              (valor: t, texto: TextosDelCobro.tipoTexto(t), detalle: null),
          ],
          onElegida: (t) => setState(() => _tipo = t),
        ),
        const SizedBox(height: Espacio.s3),
        _texto(
          CampoDeCuenta.banco,
          _banco,
          TextosDelCobro.banco,
          ejemplo: TextosDelCobro.bancoEjemplo,
        ),
        _texto(
          CampoDeCuenta.numero,
          _numero,
          TextosDelCobro.numero,
          ayuda: TextosDelCobro.numeroAyuda,
          numerico: true,
        ),
        _texto(
          CampoDeCuenta.titular,
          _titular,
          TextosDelCobro.titular,
          ayuda: TextosDelCobro.titularAyuda,
        ),
        _texto(CampoDeCuenta.documento, _documento, TextosDelCobro.documento),
        CampoDeSeleccion<String>(
          etiqueta: TextosDelCobro.moneda,
          valor: _moneda,
          error: _errores[CampoDeCuenta.moneda],
          habilitado: !_guardando,
          opciones: const [
            (valor: 'BOB', texto: TextosDelCobro.monedaBob, detalle: null),
            (valor: 'USD', texto: TextosDelCobro.monedaUsd, detalle: null),
          ],
          onElegida: (m) => setState(() => _moneda = m),
        ),
        if (_errorGeneral != null) ...[
          const SizedBox(height: Espacio.s3),
          Alerta(titulo: _errorGeneral!, tono: Tono.error),
        ],
        const SizedBox(height: Espacio.s4),
        Boton(
          key: const ValueKey('guardar-cuenta'),
          texto: TextosDelCobro.guardarCuenta,
          variante: BotonVariante.primario,
          expandido: true,
          cargando: _guardando,
          motivoDeBloqueo: _guardando ? TextosDelCobro.bloqueoGuardando : null,
          onPressed: _guardando ? null : _guardar,
        ),
      ],
    );
  }
}
