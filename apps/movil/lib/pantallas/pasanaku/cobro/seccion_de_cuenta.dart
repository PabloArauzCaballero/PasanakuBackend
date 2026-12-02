import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/cuenta_enmascarada.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/reloj_de_plazo.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';
import 'dominio/mi_cobro.dart';
import 'dominio/proveedores_del_cobro.dart';
import 'formulario_de_cuenta.dart';
import 'textos_del_cobro.dart';

/// Dónde cobra la persona (CU-18). Sin cuenta o rechazada: el formulario. Pendiente: la
/// confirmación de titularidad. Verificada: la espera de seguridad con cuánto falta, o
/// «lista para recibir». La cuenta registrada en esta visita queda en el estado local
/// porque el contrato todavía no tiene una lectura de «mis cuentas».
class SeccionDeCuenta extends ConsumerStatefulWidget {
  const SeccionDeCuenta({super.key, this.cuenta});
  final CuentaDestino? cuenta;

  @override
  ConsumerState<SeccionDeCuenta> createState() => _SeccionDeCuentaState();
}

class _SeccionDeCuentaState extends ConsumerState<SeccionDeCuenta> {
  late CuentaDestino? _cuenta = widget.cuenta;
  bool _confirmando = false;
  String? _error;

  Future<void> _confirmar(CuentaDestino c) async {
    if (_confirmando) return;
    setState(() {
      _confirmando = true;
      _error = null;
    });
    try {
      final v = await ref.read(puertoDelCobroProvider).verificarCuenta(c);
      if (mounted) setState(() => _cuenta = v);
    } catch (e) {
      if (mounted) {
        setState(
          () => _error = e is ErrorPresentable
              ? e.mensaje
              : mensajeDe('', estado: 500),
        );
      }
    } finally {
      if (mounted) setState(() => _confirmando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = _cuenta;
    if (c == null || c.estado == EstadoDeCuenta.rechazada) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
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
            registrar: ref.read(puertoDelCobroProvider).registrarCuenta,
            alGuardar: (nueva) => setState(() => _cuenta = nueva),
          ),
        ],
      );
    }
    return Tarjeta(
      etiqueta: TextosDelCobro.tuCuenta,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          CuentaEnmascarada(
            numero: c.numeroEnmascarado,
            banco: c.entidadFinanciera,
          ),
          const SizedBox(height: Espacio.s3),
          if (c.estado == EstadoDeCuenta.pendiente) ...[
            const Alerta(
              titulo: TextosDelCobro.pendiente,
              detalle: TextosDelCobro.pendienteDetalle,
              tono: Tono.aviso,
            ),
            if (_error != null) ...[
              const SizedBox(height: Espacio.s2),
              Alerta(titulo: _error!, tono: Tono.error),
            ],
            const SizedBox(height: Espacio.s3),
            Boton(
              key: const ValueKey('confirmar-titularidad'),
              texto: TextosDelCobro.confirmarTitularidad,
              variante: BotonVariante.primario,
              expandido: true,
              cargando: _confirmando,
              onPressed: _confirmando ? null : () => _confirmar(c),
            ),
          ] else
            _Disponibilidad(cuenta: c),
        ],
      ),
    );
  }
}

class _Disponibilidad extends ConsumerWidget {
  const _Disponibilidad({required this.cuenta});
  final CuentaDestino cuenta;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final ahora = ref.watch(relojDeSesionProvider)();
    final desde = cuenta.disponibleDesde;
    final d = ref.watch(disponibilidadDeCuentaProvider(cuenta.cuentaId));
    // Lo que decide es el servidor; la fecha guardada solo dice hasta cuándo.
    final disponible =
        d.value?.disponible ?? (desde == null || !desde.isAfter(ahora));
    if (disponible) {
      return const Align(
        alignment: Alignment.centerLeft,
        child: ChipEstado(texto: TextosDelCobro.disponible, tono: Tono.ok),
      );
    }
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const Align(
          alignment: Alignment.centerLeft,
          child: ChipEstado(texto: TextosDelCobro.enEspera, tono: Tono.aviso),
        ),
        if (desde != null) ...[
          const SizedBox(height: Espacio.s3),
          RelojDePlazo(
            etiqueta: TextosDelCobro.disponibleDesde,
            venceIso: desde.toIso8601String(),
            ahora: ahora,
          ),
        ],
        const SizedBox(height: Espacio.s2),
        Text(
          TextosDelCobro.esperaPorque,
          style: Tipo.cuerpoChico.copyWith(color: t.text2),
        ),
      ],
    );
  }
}
