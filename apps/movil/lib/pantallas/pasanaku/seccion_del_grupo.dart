import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/escritorio/corte.dart';
import '../escritorio/columnas_del_grupo.dart';
import 'acceso_al_traspaso.dart';
import 'aviso_de_refirma.dart';
import 'cobro/acceso_al_cobro.dart';
import 'detalle_resumen_del_grupo.dart';
import 'detalle_siguiente_paso.dart';
import 'dominio/detalle_del_grupo.dart';
import 'inicio_del_grupo.dart';
import 'integrantes_del_grupo.dart';
import 'orden_de_cobro_del_grupo.dart';
import 'tarjeta_mi_calificacion.dart';
import 'textos_detalle_del_grupo.dart';
import 'textos_enlace_del_grupo.dart';
import 'textos_invitacion.dart';
import 'titulo_con_icono.dart';

/// El grupo por dentro (2026-10-20): resumen, lo que me toca hacer (firmar, invitar,
/// iniciar), el orden de cobro con mi calificación una vez iniciado (CU-137) y una
/// tarjeta por cupo. Lo que se puede hacer lo dice el servidor.
class SeccionDelGrupo extends ConsumerWidget {
  const SeccionDelGrupo({super.key, required this.grupoId});
  final String grupoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final detalle = ref.watch(detalleDelGrupoProvider(grupoId));
    return EstadoDePantalla<DetalleDelGrupo>(
      valor: detalle,
      mensajeVacio: '',
      reintentar: () => ref.invalidate(detalleDelGrupoProvider(grupoId)),
      exito: (d) => VistaDelGrupo(detalle: d),
    );
  }
}

class VistaDelGrupo extends StatelessWidget {
  const VistaDelGrupo({super.key, required this.detalle});
  final DetalleDelGrupo detalle;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final d = detalle;
    final id = d.grupoId;
    final completo = d.cuposOcupados >= d.cuposTotales;
    // UX-M-11: un solo primario por vista, el del siguiente paso.
    final paso = DetalleSiguientePaso.de(d);
    final principal = <Widget>[
      DetalleResumenDelGrupo(detalle: d),
      const SizedBox(height: Espacio.s3),
      // Inicio al 75 % (2026-10-30): cuánto falta y, para quien organiza, Iniciar.
      if (InicioDelGrupo.aplica(d)) ...[
        InicioDelGrupo(detalle: d),
        const SizedBox(height: Espacio.s3),
      ],
      if (d.debeFirmar) ...[
        const Alerta(
          titulo: TextosDetalleDelGrupo.debesFirmar,
          detalle: TextosDetalleDelGrupo.debesFirmarDetalle,
          tono: Tono.aviso,
        ),
        const SizedBox(height: Espacio.s2),
        Boton(
          key: const ValueKey('firmar-reglamento'),
          texto: TextosDetalleDelGrupo.firmarReglamento,
          icono: IconosDeMarca.editar,
          variante: paso.variantePara(DetalleSiguientePaso.firmar),
          expandido: true,
          onPressed: () => context.push('/pasanaku/grupos/$id/reglamento'),
        ),
        const SizedBox(height: Espacio.s3),
      ],
      // Versión nueva del reglamento tras iniciar (H1.S7.M4): aceptarla, no ocupar.
      if (AvisoDeRefirma.aplica(d)) AvisoDeRefirma(detalle: d),
      // El orden lo fija `/inicio` por calificación (ADR-059); el sorteo de desempate
      // (P-19) se comprueba en la verificación pública, no se inicia desde la app.
      if (d.sorteo != null) ...[
        Boton(
          key: const ValueKey('ver-sorteo'),
          texto: TextosDetalleDelGrupo.verSorteo,
          icono: IconosDeMarca.verificada,
          variante: BotonVariante.secundario,
          expandido: true,
          onPressed: () =>
              context.push('/pasanaku/sorteos/${d.sorteo!.sorteoId}/verificar'),
        ),
        const SizedBox(height: Espacio.s3),
      ],
      // Sin «vas a poder iniciar el sorteo» (merge EJEC-3v): antes de iniciar lo explica
      // `InicioDelGrupo`, y ya iniciado ese aviso contradecía al estado (ADR-059).
      if (d.soyOrganizador && !completo) ...[
        Boton(
          texto: TextosInvitacion.accionInvitar,
          icono: IconosDeMarca.agregarPersona,
          variante: paso.variantePara(DetalleSiguientePaso.invitar),
          expandido: true,
          onPressed: () => context.push(
            '/pasanaku/grupos/$id/invitar?nombre=${Uri.encodeQueryComponent(d.nombre)}',
          ),
        ),
        const SizedBox(height: Espacio.s3),
        // Quién pidió unirse va acá, debajo de invitar, y no dentro de «Invitar»
        // (decisión del usuario 2026-10-28): esa pantalla queda solo con QR y enlace.
        Boton(
          texto: TextosEnlaceDelGrupo.verSolicitudes,
          icono: IconosDeMarca.lista,
          variante: BotonVariante.secundario,
          expandido: true,
          onPressed: () => context.push('/pasanaku/grupos/$id/solicitudes'),
        ),
        const SizedBox(height: Espacio.s3),
      ],
      if (AccesoAlCobro.aplica(d)) AccesoAlCobro(detalle: d),
      if (TarjetaMiCalificacion.de(d) case final mia?) ...[
        TarjetaMiCalificacion(calificacion: mia),
        const SizedBox(height: Espacio.s3),
      ],
      AccesoAlTraspaso(detalle: d), // CU-64; decide solo si se muestra (CORR-C)
    ];
    // El orden de cobro (los turnos) y los integrantes: al costado en escritorio.
    final lateral = <Widget>[
      if (OrdenDeCobroDelGrupo.aplica(d)) ...[
        OrdenDeCobroDelGrupo(detalle: d),
        const SizedBox(height: Espacio.s3),
      ],
      const TituloConIcono(
        titulo: TextosDetalleDelGrupo.integrantes,
        icono: IconosDeMarca.grupos,
        tinte: Tinte.uva,
      ),
      const SizedBox(height: Espacio.s1),
      Text(
        TextosDetalleDelGrupo.queEs,
        style: Tipo.cuerpoChico.copyWith(color: t.text3),
      ),
      const SizedBox(height: Espacio.s3),
      IntegrantesDelGrupo(detalle: d),
    ];
    // H7: en la web de escritorio, lo que hay que hacer a la izquierda y los turnos e
    // integrantes a la derecha; en el celular, todo en una columna como siempre.
    if (esEscritorio(context)) {
      return ColumnasDelGrupo(principal: principal, lateral: lateral);
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [...principal, ...lateral],
    );
  }
}
