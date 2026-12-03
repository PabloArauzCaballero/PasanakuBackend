import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/cuenta_enmascarada.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/reloj_de_plazo.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import 'dominio/mi_cobro.dart';
import 'dominio/proveedores_del_cobro.dart';
import 'formulario_de_cuenta.dart';
import 'textos_del_cobro.dart';

/// Dónde cobra la persona (CU-18), tal como lo dijo la LECTURA del cobro. Solo se monta con
/// esa lectura: sin ella no se sabe si ya hay cuenta (R3-05). Sin cuenta o rechazada: el
/// formulario. Pendiente: quién la verifica (AportaYa con el banco, nunca la persona: R3-04).
/// Verificada: lo que diga `consultarDisponibilidad` (R3-03).
class SeccionDeCuenta extends ConsumerStatefulWidget {
  const SeccionDeCuenta({super.key, required this.cuenta});
  final CuentaDestino? cuenta;

  @override
  ConsumerState<SeccionDeCuenta> createState() => _SeccionDeCuentaState();
}

class _SeccionDeCuentaState extends ConsumerState<SeccionDeCuenta> {
  /// La lectura manda; la recién registrada solo se muestra hasta la próxima lectura.
  late CuentaDestino? _cuenta = widget.cuenta;

  @override
  void didUpdateWidget(SeccionDeCuenta anterior) {
    super.didUpdateWidget(anterior);
    if (widget.cuenta != null) _cuenta = widget.cuenta;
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
          if (c.estado == EstadoDeCuenta.pendiente)
            const Alerta(
              titulo: TextosDelCobro.pendiente,
              detalle: TextosDelCobro.pendienteDetalle,
              tono: Tono.aviso,
            )
          else
            _Disponibilidad(cuenta: c),
        ],
      ),
    );
  }
}

/// Solo `disponible == true` del servidor pinta «Lista para recibir». Mientras se consulta,
/// o si la consulta falla, no se deduce nada de la fecha local (regla 91.3.3).
class _Disponibilidad extends ConsumerWidget {
  const _Disponibilidad({required this.cuenta});
  final CuentaDestino cuenta;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final proveedor = disponibilidadDeCuentaProvider(cuenta.cuentaId);
    final d = ref.watch(proveedor);
    if (d.hasError) {
      return Alerta(
        titulo: TextosDelCobro.disponibilidadNoLeida,
        detalle: TextosDelCobro.disponibilidadNoLeidaDetalle,
        tono: Tono.aviso,
        accion: Boton(
          texto: TextosDelCobro.reintentar,
          icono: Icons.refresh_rounded,
          variante: BotonVariante.secundario,
          cargando: d.isLoading,
          onPressed: d.isLoading ? null : () => ref.invalidate(proveedor),
        ),
      );
    }
    final valor = d.value;
    if (valor == null) {
      return Semantics(
        liveRegion: true,
        child: const Align(
          alignment: Alignment.centerLeft,
          child: ChipEstado(
            texto: TextosDelCobro.comprobandoDisponibilidad,
            tono: Tono.neutro,
          ),
        ),
      );
    }
    if (valor.disponible) {
      return const Align(
        alignment: Alignment.centerLeft,
        child: ChipEstado(texto: TextosDelCobro.disponible, tono: Tono.ok),
      );
    }
    final t = Tokens.of(context);
    final desde = cuenta.disponibleDesde;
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
            ahora: ref.watch(relojDeSesionProvider)(),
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
