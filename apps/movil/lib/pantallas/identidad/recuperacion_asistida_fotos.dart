import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'aviso_de_fallo.dart';
import 'dominio/estado_recuperacion_asistida.dart';
import 'dominio/recuperacion_asistida.dart';
import 'textos_de_recuperacion_asistida.dart';

/// Paso 3: las tres fotos. Cada una se manda apenas se toma, y se puede repetir.
class PasoFotosDeAsistida extends StatelessWidget {
  const PasoFotosDeAsistida({
    super.key,
    required this.estado,
    required this.onTomar,
  });

  final EstadoAsistida estado;
  final ValueChanged<FotoDeRecuperacion> onTomar;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const IntroDePantalla(
        icono: IconosDeMarca.camara,
        titulo: TextosDeAsistida.fotosTitulo,
        explicacion: TextosDeAsistida.fotosExplicacion,
      ),
      AvisoDeFallo(error: estado.error, trazaId: estado.trazaId),
      Tarjeta(
        child: Column(
          children: [
            for (final foto in FotoDeRecuperacion.values)
              _FilaDeFoto(
                foto: foto,
                recibida: estado.fotos.contains(foto),
                subiendo: estado.subiendo == foto,
                onTomar: estado.ocupado ? null : () => onTomar(foto),
              ),
          ],
        ),
      ),
    ],
  );
}

class _FilaDeFoto extends StatelessWidget {
  const _FilaDeFoto({
    required this.foto,
    required this.recibida,
    required this.subiendo,
    required this.onTomar,
  });

  final FotoDeRecuperacion foto;
  final bool recibida;
  final bool subiendo;
  final VoidCallback? onTomar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s2),
      child: MergeSemantics(
        child: Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    TextosDeAsistida.foto(foto),
                    style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                  ),
                  const SizedBox(height: Espacio.s1),
                  Text(
                    recibida
                        ? TextosDeAsistida.recibida
                        : TextosDeAsistida.consejo(foto),
                    style: Tipo.cuerpoChico.copyWith(color: t.text2),
                  ),
                ],
              ),
            ),
            const SizedBox(width: Espacio.s3),
            Boton(
              key: Key('tomar-${foto.name}'),
              texto: recibida
                  ? TextosDeAsistida.cambiar
                  : TextosDeAsistida.tomar,
              icono: recibida ? IconosDeMarca.tilde : IconosDeMarca.camara,
              variante: BotonVariante.secundario,
              cargando: subiendo,
              onPressed: onTomar,
            ),
          ],
        ),
      ),
    );
  }
}

/// Paso 4: en qué está, qué falta y desde cuándo.
class PasoSeguimientoDeAsistida extends StatelessWidget {
  const PasoSeguimientoDeAsistida({super.key, required this.estado});
  final EstadoAsistida estado;

  @override
  Widget build(BuildContext context) {
    final s = estado.seguimiento;
    String? fecha(DateTime? d) =>
        d == null ? null : Fecha.formatear(d.toIso8601String());
    final (titulo, detalle) = TextosDeAsistida.seguimiento(
      s?.estado ?? 'EN_REVISION',
      fecha(s?.habilitadaDesde),
      equipoHasta: fecha(s?.resuelvenAntesDe),
      faltanVerla: s?.faltanVerla,
    );
    final (icono, tono) = switch (s?.estado) {
      'LISTA' || 'COMPLETADA' => (IconosDeMarca.listo, Tono.ok),
      'RECHAZADA' || 'FRENADA' => (IconosDeMarca.tramiteFallido, Tono.error),
      'VENCIDA' => (IconosDeMarca.vencimiento, Tono.aviso),
      _ => (IconosDeMarca.enEspera, Tono.info),
    };
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        AvisoDeFallo(error: estado.error, trazaId: estado.trazaId),
        if (s != null)
          Semantics(
            liveRegion: true,
            child: EstadoDeTramite(
              icono: icono,
              tono: tono,
              titulo: titulo,
              detalle: detalle,
            ),
          ),
      ],
    );
  }
}
