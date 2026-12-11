import 'package:aportaya_diseno/atomos/logo_aporteo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// El verde del saldo como banda de entrada, con el logo de Aporteo (arcos, palabra y
/// lema) encima. Es lo primero que se ve de la app: la misma tarjeta protagonista, a lo
/// ancho.
class BandaDeMarca extends StatelessWidget {
  const BandaDeMarca({super.key, required this.t});
  final Tokens t;

  static const _altoCompacto = 800.0;
  static const _anchoCompacto = 144.0;
  static const _anchoAmplio = 200.0;

  @override
  Widget build(BuildContext context) {
    final arriba = MediaQuery.paddingOf(context).top;
    // En un teléfono bajo el logo grande empuja las garantías debajo de los botones
    // (h8_portada_mfa_oscuro_test, 360×740 con texto al 130 %): ahí se achica.
    final anchoDelLogo = MediaQuery.sizeOf(context).height < _altoCompacto
        ? _anchoCompacto
        : _anchoAmplio;
    const redondeo = BorderRadius.vertical(bottom: Radius.circular(Radios.xxl));
    return DecoratedBox(
      decoration: BoxDecoration(
        borderRadius: redondeo,
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [t.heroInicio, t.heroFin],
        ),
        boxShadow: Elevacion.heroe(t),
      ),
      child: DecoratedBox(
        decoration: BoxDecoration(
          borderRadius: redondeo,
          gradient: RadialGradient(
            center: Alignment.topRight,
            radius: 1.1,
            colors: [t.heroBrillo, t.heroBrillo.withValues(alpha: 0)],
          ),
        ),
        child: Padding(
          padding: EdgeInsets.fromLTRB(
            Espacio.s5,
            arriba + Espacio.s3,
            Espacio.s5,
            Espacio.s4,
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [LogoAporteo(ancho: anchoDelLogo)],
          ),
        ),
      ),
    );
  }
}
