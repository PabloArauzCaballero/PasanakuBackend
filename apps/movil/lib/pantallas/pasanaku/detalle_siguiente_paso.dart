import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';

import 'aviso_de_refirma.dart';

/// El único paso que el detalle del grupo marca como primario (UX-M-11): firmar →
/// invitar → iniciar. Todo lo demás va secundario. El botón del orden de cobro nunca
/// es primario: ese bloque se retira y no compite por la atención.
enum DetalleSiguientePaso {
  firmar,
  invitar,
  iniciar,
  ninguno;

  static DetalleSiguientePaso de(DetalleDelGrupo d) {
    if (d.debeFirmar || AvisoDeRefirma.aplica(d)) return firmar;
    final completo = d.cuposOcupados >= d.cuposTotales;
    if (d.soyOrganizador && !completo && d.puedoIniciar != true) return invitar;
    if (d.soyOrganizador && d.puedoIniciar == true) return iniciar;
    return ninguno;
  }

  /// La variante del botón que corresponde a [paso]: primario solo si es este.
  BotonVariante variantePara(DetalleSiguientePaso paso) =>
      this == paso ? BotonVariante.primario : BotonVariante.secundario;
}
