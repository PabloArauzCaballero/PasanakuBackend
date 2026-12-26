import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/organismos/encabezado_de_saldo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/escritorio/corte.dart';
import '../anuncios/anuncio_del_lugar.dart';
import '../anuncios/dominio/anuncio.dart';
import '../escritorio/inicio_en_columnas.dart';
import 'acceso_a_simular_carga.dart';
import 'acciones_de_saldo.dart';
import 'activacion_de_inicio.dart';
import 'explicacion_del_retenido.dart';
import 'lista_de_movimientos.dart';
import 'resumen_de_pasanakus.dart';
import 'tarjeta_de_proximo_aporte.dart';
import 'textos.dart';

/// La cifra, las acciones principales y el contexto financiero de la billetera.
class CuerpoDeSaldo extends StatelessWidget {
  const CuerpoDeSaldo({
    super.key,
    required this.saldo,
    required this.movimientos,
    required this.reintentarMovimientos,
    this.alRefrescar,
    this.conMovimientos = true,
  });

  final SaldoBilletera saldo;
  final AsyncValue<ListaMovimientosBilletera> movimientos;
  final VoidCallback reintentarMovimientos;

  /// H5.S2.M6: lo que hace el tirón con la marca; `null` = la lista no se refresca (la columna
  /// izquierda del escritorio no lleva refresco propio).
  final Future<void> Function()? alRefrescar;

  /// `false` en la columna izquierda del escritorio: los movimientos van a la derecha.
  final bool conMovimientos;

  @override
  Widget build(BuildContext context) {
    // H7: en la web de escritorio, saldo y pasanakus a la izquierda, movimientos al lado.
    if (conMovimientos && esEscritorio(context)) {
      return InicioEnColumnas(
        resumen: CuerpoDeSaldo(
          saldo: saldo,
          movimientos: movimientos,
          reintentarMovimientos: reintentarMovimientos,
          conMovimientos: false,
        ),
        cuentaId: saldo.cuentaId,
        movimientos: ListaDeMovimientos(
          valor: movimientos,
          reintentar: reintentarMovimientos,
        ),
      );
    }
    final hijos = <Widget>[
      MarcaDeTutorial(
        id: 'billetera.saldo',
        hijo: EncabezadoDeSaldo(
          etiqueta: TextosBilletera.disponible,
          etiquetaHablada: TextosBilletera.saldoDisponible,
          monto: saldo.disponible.monto,
          moneda: saldo.disponible.moneda.value,
          cifras: [
            (
              etiqueta: TextosBilletera.saldoRetenido,
              monto: saldo.retenido.monto,
            ),
          ],
          distintivo: TextosBilletera.custodia,
          acciones: MarcaDeTutorial(
            id: 'billetera.acciones',
            hijo: AccionesDeSaldo(cuentaId: saldo.cuentaId),
          ),
        ),
      ),
      ExplicacionDelRetenido(monto: saldo.retenido.monto),
      const AccesoASimularCarga(),
      const TarjetaDeProximoAporte(),
      // Para quien recién llega: tres pasos hasta su primera recarga y su primer grupo.
      // Se oculta sola al completarlos y mientras no se sepa alguno.
      ActivacionDeInicio(cuentaId: saldo.cuentaId),
      const SizedBox(height: Espacio.s5),
      const TituloDeSeccion(titulo: TextosBilletera.tusPasanakus),
      const ResumenDePasanakus(),
      AnuncioDelLugar(LugarDeAnuncio.inicio, alFinal: !conMovimientos),
      if (conMovimientos) ...[
        const SizedBox(height: Espacio.s5),
        TituloDeSeccion(
          titulo: TextosBilletera.movimientos,
          accion: TextosBilletera.todos,
          alTocarAccion: () => context.pushNamed(
            'billetera.extracto',
            queryParameters: {'cuenta': saldo.cuentaId},
          ),
        ),
        ListaDeMovimientos(
          valor: movimientos,
          reintentar: reintentarMovimientos,
        ),
      ],
    ];
    const relleno = EdgeInsets.only(top: Espacio.s4, bottom: Espacio.s6);
    final refrescar = alRefrescar;
    if (refrescar == null) {
      return ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: relleno,
        children: hijos,
      );
    }
    return ListaConRefrescoDeMarca(
      alRefrescar: refrescar,
      padding: relleno,
      children: hijos,
    );
  }
}
