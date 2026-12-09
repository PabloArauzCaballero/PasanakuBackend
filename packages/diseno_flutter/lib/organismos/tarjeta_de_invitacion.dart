import 'package:flutter/material.dart';

import '../atomos/codigo_q_r.dart';
import '../tokens/tokens.dart';

/// La **tarjeta de invitación** de un grupo (H7.S2.M2, `referrals`): lo que se ve —y se
/// manda— cuando alguien invita a su pasanaku. Nombre del grupo, el QR y una **vista previa
/// del enlace** para que quien lo reciba sepa adónde va antes de tocarlo.
///
/// Es presentacional y no inventa datos: muestra solo lo que recibe. Sin [nombre], el título
/// es genérico; [resumen] (monto, cupos…) es opcional y lo arma quien conoce los datos reales.
///
/// - Verde de marca en claro y en oscuro: se manda como imagen y tiene que verse igual en
///   cualquier chat; el QR siempre va sobre fondo blanco (`CodigoQR`).
/// - El QR y el enlace llevan un nombre accesible; el texto del enlace se puede seleccionar.
class TarjetaDeInvitacion extends StatelessWidget {
  const TarjetaDeInvitacion({
    super.key,
    required this.enlace,
    this.nombre,
    this.resumen,
    this.titulo = 'Te invito a mi pasanaku',
    this.etiquetaDelQr = 'Código QR para entrar al grupo',
    this.claveDelQr,
  });

  final String enlace;
  final String? nombre;
  final String? resumen;
  final String titulo;
  final String etiquetaDelQr;
  final Key? claveDelQr;

  /// Lo que se ve del enlace: dominio y ruta, sin el protocolo ni los parámetros. Si no es
  /// una dirección web válida, se muestra tal cual (nunca se inventa otra).
  static String vistaPreviaDelEnlace(String enlace) {
    final uri = Uri.tryParse(enlace.trim());
    if (uri == null || !uri.hasAuthority || uri.host.isEmpty) return enlace;
    final ruta = uri.path == '/' ? '' : uri.path;
    return '${uri.host}$ruta';
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final conNombre = nombre != null && nombre!.trim().isNotEmpty;
    final previa = vistaPreviaDelEnlace(enlace);
    return Semantics(
      container: true,
      label: [
        titulo,
        if (conNombre) nombre!,
        ?resumen,
        'Enlace $previa',
      ].join('. '),
      child: DecoratedBox(
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(Radios.xxl),
          gradient: LinearGradient(
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
            colors: [t.heroInicio, t.heroFin],
          ),
          boxShadow: Elevacion.heroe(t),
        ),
        child: Padding(
          padding: const EdgeInsets.all(Espacio.s5),
          child: ExcludeSemantics(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  titulo,
                  textAlign: TextAlign.center,
                  style: Tipo.cuerpoChico.copyWith(color: t.heroTexto2),
                ),
                if (conNombre) ...[
                  const SizedBox(height: Espacio.s1),
                  Text(
                    nombre!,
                    textAlign: TextAlign.center,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: Tipo.titulo1.copyWith(color: t.heroTexto),
                  ),
                ],
                if (resumen != null) ...[
                  const SizedBox(height: Espacio.s1),
                  Text(
                    resumen!,
                    textAlign: TextAlign.center,
                    style: Tipo.cuerpo.copyWith(color: t.heroTexto2),
                  ),
                ],
                const SizedBox(height: Espacio.s4),
                CodigoQR(
                  key: claveDelQr,
                  contenido: enlace,
                  etiqueta: etiquetaDelQr,
                ),
                const SizedBox(height: Espacio.s4),
                DecoratedBox(
                  decoration: BoxDecoration(
                    color: t.heroTexto.withValues(alpha: 0.14),
                    borderRadius: BorderRadius.circular(Radios.pill),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: Espacio.s4,
                      vertical: Espacio.s2,
                    ),
                    child: Text(
                      previa,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Tipo.cuerpoChico.copyWith(color: t.heroTexto),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
