import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/acciones_rapidas.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/acceso_a_rutas.dart' show rutaDePagarConQr;
import '../pasanaku/aporte/dominio/obligacion_abierta.dart';
import '../pasanaku/aporte/dominio/proxima_cuota.dart';
import '../pasanaku/aporte/textos_del_aporte.dart';
import 'textos.dart';
import 'textos_de_pago.dart';

/// Las acciones del saldo como círculos (ADR-053): **Cargar** (destacada: sin saldo no se puede
/// hacer nada de lo demás), **Pagar**, **Retirar** y Aportar, que además tiene su propia tarjeta
/// cuando hay una cuota por vencer (supuesto A3 del plan E2, a confirmar).
///
/// Sin [cuentaId] —la billetera todavía no está activa— se dibujan igual: tocarlas lleva a la
/// verificación, que dice qué falta (`decidirRuta`). Esconderlas dejaba a la persona sin saber
/// que la app hace esto. Transferir existe como pantalla pero ninguna vista la
/// enlaza todavía; no se expone acá sin confirmar la decisión (ambigüedad A8 del plan
/// del rediseño).
class AccionesDeSaldo extends ConsumerStatefulWidget {
  const AccionesDeSaldo({super.key, this.cuentaId});

  final String? cuentaId;

  @override
  ConsumerState<AccionesDeSaldo> createState() => _AccionesDeSaldoState();
}

class _AccionesDeSaldoState extends ConsumerState<AccionesDeSaldo> {
  bool _buscando = false;

  /// UX-M-01 / R3-15: directo a la cuota que vence primero. Mientras se busca, el círculo
  /// dice «Buscando tu cuota» y un segundo toque no hace nada; si no hay cuota se avisa y
  /// se abren mis grupos; si no se pudo leer se avisa (sin caer en silencio a la lista).
  Future<void> _aportar() async {
    if (_buscando) return;
    setState(() => _buscando = true);
    ObligacionAbierta? cuota;
    var fallo = false;
    try {
      cuota = await ref.read(proximaCuotaProvider.future);
    } catch (_) {
      fallo = true;
    }
    if (!mounted) return;
    setState(() => _buscando = false);
    if (cuota != null) {
      await context.push(
        '/pasanaku/obligaciones/${cuota.obligacionId}/aportar',
      );
      // Pudo haberla pagado: Inicio no puede seguir pidiendo una cuota ya cubierta.
      if (mounted) ref.invalidate(misCuotasAbiertasProvider);
      return;
    }
    void verMisGrupos() => context.pushNamed('pasanaku.miEstado');
    if (fallo) {
      mostrarSnackbar(
        context,
        TextosDelAporte.noSeLeyo,
        accion: TextosDelAporte.verMisGrupos,
        onAccion: verMisGrupos,
      );
      return;
    }
    mostrarSnackbar(context, TextosDelAporte.sinCuotaParaPagar);
    verMisGrupos();
  }

  @override
  Widget build(BuildContext context) {
    final cuenta = widget.cuentaId;
    final parametros = {'cuenta': ?cuenta};
    return AccionesRapidas(
      destacada: 0,
      entradaEscalonada: true,
      acciones: [
        (
          texto: TextosBilletera.cargar,
          icono: IconosDeMarca.recargar,
          onTap: () => context.pushNamed(
            'billetera.recargar',
            queryParameters: parametros,
          ),
        ),
        (
          texto: TextosDePago.pagar,
          icono: IconosDeMarca.escanearQr,
          onTap: () => context.push(rutaDePagarConQr),
        ),
        (
          texto: TextosBilletera.retirar,
          icono: IconosDeMarca.retirar,
          onTap: () => context.pushNamed(
            'billetera.retirar',
            queryParameters: parametros,
          ),
        ),
        (
          texto: _buscando ? TextosDelAporte.buscando : TextosBilletera.aportar,
          icono: IconosDeMarca.aportar,
          onTap: _aportar,
        ),
      ],
    );
  }
}
