import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/cuenta_enmascarada.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/errores.dart';
import 'dominio/mi_cobro.dart';
import 'dominio/proveedores_del_cobro.dart';
import 'dominio/puerto_del_cobro.dart';
import 'disponibilidad_de_la_cuenta.dart';
import 'formulario_de_cuenta.dart';
import 'textos_del_cobro.dart';

/// Dónde cobra la persona (CU-18), tal como lo dijo la LECTURA del cobro. Solo se monta con
/// esa lectura: sin ella no se sabe si ya hay cuenta (R3-05). Sin cuenta o rechazada: el
/// formulario. Pendiente: quién la verifica (AportaYa con el banco, nunca la persona: R3-04).
/// Verificada: lo que diga `consultarDisponibilidad` (R3-03).
///
/// CORR-A H2: en la build de TEST (`validarCuentaDePruebaProvider`) la cuenta recién
/// guardada se valida de forma SIMULADA en el mismo paso, y una pendiente ofrece «Validar mi
/// cuenta». Con [permitirCambio] (el perfil) se puede registrar otra: la nueva pasa por la
/// misma validación y su propia espera de seguridad (D3, regla 91.3.3).
class SeccionDeCuenta extends ConsumerStatefulWidget {
  const SeccionDeCuenta({
    super.key,
    required this.cuenta,
    this.permitirCambio = false,
  });
  final CuentaDestino? cuenta;
  final bool permitirCambio;

  @override
  ConsumerState<SeccionDeCuenta> createState() => _SeccionDeCuentaState();
}

class _SeccionDeCuentaState extends ConsumerState<SeccionDeCuenta> {
  /// La lectura manda; la recién registrada solo se muestra hasta la próxima lectura.
  late CuentaDestino? _cuenta = widget.cuenta;
  bool _cambiando = false;
  bool _validando = false;
  String? _errorDeValidacion;

  @override
  void didUpdateWidget(SeccionDeCuenta anterior) {
    super.didUpdateWidget(anterior);
    if (widget.cuenta != null) _cuenta = widget.cuenta;
  }

  /// Guardar y, en TEST, validar en el mismo paso: el botón del formulario queda cargando
  /// durante los dos y un fallo conserva lo escrito. Si la validación falla, la cuenta ya
  /// quedó registrada: volver a guardar devuelve la MISMA (AP-CU18-02) y la valida.
  Future<CuentaDestino> _registrarYValidar(DatosDeCuenta datos) async {
    final nueva = await ref.read(puertoDelCobroProvider).registrarCuenta(datos);
    final validar = ref.read(validarCuentaDePruebaProvider);
    if (validar == null || nueva.estado != EstadoDeCuenta.pendiente) {
      return nueva;
    }
    return await validar(nueva.cuentaId) ?? nueva;
  }

  Future<void> _validar(CuentaDestino c) async {
    final validar = ref.read(validarCuentaDePruebaProvider);
    if (validar == null || _validando) return;
    setState(() {
      _validando = true;
      _errorDeValidacion = null;
    });
    try {
      final validada = await validar(c.cuentaId);
      if (mounted && validada != null) setState(() => _cuenta = validada);
    } catch (e) {
      if (mounted) {
        setState(
          () => _errorDeValidacion = e is ErrorPresentable
              ? e.mensaje
              : mensajeDe('', estado: 500),
        );
      }
    } finally {
      if (mounted) setState(() => _validando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = _cuenta;
    if (c == null || c.estado == EstadoDeCuenta.rechazada || _cambiando) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (_cambiando)
            const Alerta(
              titulo: TextosDelCobro.cambiarCuentaTitulo,
              detalle: TextosDelCobro.cambiarCuentaDetalle,
              tono: Tono.aviso,
            )
          else
            Alerta(
              titulo: c == null
                  ? TextosDelCobro.sinCuentaTitulo
                  : TextosDelCobro.rechazada,
              detalle: c == null
                  ? TextosDelCobro.sinCuenta
                  : TextosDelCobro.rechazadaDetalle,
              tono: c == null ? Tono.info : Tono.error,
            ),
          const SizedBox(height: Espacio.s4),
          FormularioDeCuenta(
            registrar: _registrarYValidar,
            alGuardar: (nueva) => setState(() {
              _cuenta = nueva;
              _cambiando = false;
            }),
          ),
          if (_cambiando) ...[
            const SizedBox(height: Espacio.s3),
            Boton(
              texto: TextosDelCobro.seguirConMiCuenta,
              variante: BotonVariante.secundario,
              expandido: true,
              onPressed: () => setState(() => _cambiando = false),
            ),
          ],
        ],
      );
    }
    final validar = ref.watch(validarCuentaDePruebaProvider);
    final tarjeta = Tarjeta(
      etiqueta: TextosDelCobro.tuCuenta,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          CuentaEnmascarada(
            numero: c.numeroEnmascarado,
            banco: c.entidadFinanciera,
          ),
          const SizedBox(height: Espacio.s3),
          // REV-A R-A-09: en revisión la decide un segundo operador; la validación simulada no
          // actúa sobre ella, así que no se ofrece el botón.
          if (c.estado == EstadoDeCuenta.enRevision)
            const Alerta(
              titulo: TextosDelCobro.enRevision,
              detalle: TextosDelCobro.enRevisionDetalle,
              tono: Tono.aviso,
            )
          else if (c.estado == EstadoDeCuenta.pendiente) ...[
            Alerta(
              titulo: TextosDelCobro.pendiente,
              detalle: validar == null
                  ? TextosDelCobro.pendienteDetalle
                  : TextosDelCobro.validacionDePruebaDetalle,
              tono: Tono.aviso,
              accion: validar == null
                  ? null
                  : Boton(
                      key: const ValueKey('validar-cuenta-de-prueba'),
                      texto: TextosDelCobro.validarDePrueba,
                      variante: BotonVariante.secundario,
                      cargando: _validando,
                      motivoDeBloqueo: _validando
                          ? TextosDelCobro.validandoDePrueba
                          : null,
                      onPressed: _validando ? null : () => _validar(c),
                    ),
            ),
            if (_errorDeValidacion != null) ...[
              const SizedBox(height: Espacio.s3),
              Alerta(titulo: _errorDeValidacion!, tono: Tono.error),
            ],
          ] else
            DisponibilidadDeLaCuenta(cuenta: c),
        ],
      ),
    );
    if (!widget.permitirCambio) return tarjeta;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        tarjeta,
        const SizedBox(height: Espacio.s4),
        Boton(
          key: const ValueKey('cambiar-cuenta-de-cobro'),
          texto: TextosDelCobro.cambiarCuenta,
          variante: BotonVariante.secundario,
          expandido: true,
          onPressed: () => setState(() => _cambiando = true),
        ),
      ],
    );
  }
}
