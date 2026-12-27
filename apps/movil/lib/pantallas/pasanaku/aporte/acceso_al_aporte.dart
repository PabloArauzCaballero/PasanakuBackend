import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/motivos_del_aporte.dart';
import 'dominio/obligacion_abierta.dart';
import 'dominio/proveedores_de_obligaciones.dart';
import 'textos_del_aporte.dart';

/// UX-M-01: el camino a pagar la cuota. La acción principal cuando hay algo por pagar:
/// «Aportar Bs 500,00 · vence el 5 dic 2026», que abre esa cuota por su id, y debajo qué
/// pasa si no se paga (R3-14), con la fecha del servidor. Sin cuotas no se dibuja nada.
///
/// R3-27: el botón refleja el estado real de la lectura. Mientras se pide (al abrir o al
/// reintentar) se ve apagado con «Buscando tu cuota»; si no se pudo leer, apagado con el
/// motivo y, cuando es una caída (red, 5xx, respuesta fuera de contrato), su propio
/// «Volver a intentar», que vuelve a pedir la cuota. Una falla de regla (404, la lectura
/// que todavía no existe, un 4xx de regla) no se reintenta (R3-12).
class AccesoAlAporte extends ConsumerWidget {
  const AccesoAlAporte({
    super.key,
    required this.participanteId,
    this.conReintentoPropio = true,
    this.yaVencio = false,
    this.sinEmpezar = false,
  });
  final String participanteId;

  /// En falso cuando la pantalla ya muestra un «Volver a intentar» que también vuelve a
  /// pedir la cuota (en «mi estado», cuando cayó la lectura del estado): dos botones
  /// iguales para lo mismo confunden. El botón apagado sigue mostrando el motivo.
  final bool conReintentoPropio;

  /// El servidor ya dijo que la primera cuota venció, aunque su estado todavía sea el del plazo
  /// de gracia: el botón no puede decir «vence el» con una fecha que pasó.
  final bool yaVencio;

  /// El grupo todavía no empezó: no hay cuotas que buscar, y se dice por qué.
  final bool sinEmpezar;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    if (participanteId.isEmpty) return const SizedBox.shrink();
    if (sinEmpezar) {
      return const Padding(
        padding: EdgeInsets.only(bottom: Espacio.s3),
        child: _Apagado(TextosDelAporte.sinEmpezar),
      );
    }
    final abiertas = ref.watch(obligacionesAbiertasProvider(participanteId));
    // `isLoading` primero: al reintentar, Riverpod conserva el error anterior con
    // `isLoading` en verdadero, y mostrar el error viejo diría que no pasó nada.
    final Widget boton = abiertas.isLoading
        ? const _Apagado(TextosDelAporte.buscando)
        : switch (abiertas) {
            AsyncData(value: final l) when l.isEmpty => const SizedBox.shrink(),
            AsyncData(value: final l) => _Pagar(
              l.first,
              vencida: yaVencio || l.first.vencida,
            ),
            AsyncError(:final error) => _Apagado(
              switch (error) {
                LecturaDeCuotaNoDisponible() => TextosDelAporte.sinLectura,
                CuotaNoEncontrada() => TextosDelAporte.noEncontrada,
                _ => TextosDelAporte.noSeLeyo,
              },
              reintentar: conReintentoPropio && _seReintenta(error)
                  ? () => ref.invalidate(
                      obligacionesAbiertasProvider(participanteId),
                    )
                  : null,
            ),
            _ => const _Apagado(TextosDelAporte.buscando),
          };
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s3),
      child: boton,
    );
  }
}

/// Una caída se reintenta; una regla no (R3-12, el mismo criterio que la lectura de la
/// cuota en `cuota_a_pagar.dart`).
bool _seReintenta(Object error) =>
    error is! LecturaDeCuotaNoDisponible &&
    error is! CuotaNoEncontrada &&
    !esRechazoDeRegla(error);

class _Apagado extends StatelessWidget {
  const _Apagado(this.motivo, {this.reintentar});
  final String motivo;

  /// Solo con una caída: vuelve a pedir la cuota (R3-27).
  final VoidCallback? reintentar;

  @override
  Widget build(BuildContext context) {
    final apagado = Boton(
      texto: TextosDelAporte.aportarCuota,
      variante: BotonVariante.urgencia,
      expandido: true,
      motivoDeBloqueo: motivo,
      onPressed: null,
    );
    final accion = reintentar;
    if (accion == null) return apagado;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        apagado,
        const SizedBox(height: Espacio.s2),
        Boton(
          key: const ValueKey('reintentar-cuota'),
          texto: TextosDelAporte.reintentar,
          icono: IconosDeMarca.reintentar,
          expandido: true,
          onPressed: accion,
        ),
      ],
    );
  }
}

class _Pagar extends StatelessWidget {
  const _Pagar(this.o, {required this.vencida});
  final ObligacionAbierta o;
  final bool vencida;

  @override
  Widget build(BuildContext context) {
    // Fecha de calendario: `formatearDia`, sin corrimiento de zona.
    final vence = Fecha.formatearDia(o.vence);
    final importe = formatearMonto(
      monto: o.pendiente.monto,
      moneda: o.pendiente.moneda,
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Boton(
          key: const ValueKey('aportar-cuota'),
          // P-22: una cuota vencida (o reversada después de vencer) no dice «vence».
          texto: vencida
              ? TextosDelAporte.aportarVencida(importe, vence)
              : TextosDelAporte.aportarProxima(importe, vence),
          variante: BotonVariante.urgencia,
          expandido: true,
          onPressed: () =>
              context.push('/pasanaku/obligaciones/${o.obligacionId}/aportar'),
        ),
        const SizedBox(height: Espacio.s2),
        Text(
          vencida
              ? TextosDelAporte.vencidaSigue
              : TextosDelAporte.siNoPagas(vence),
          style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
        ),
      ],
    );
  }
}
