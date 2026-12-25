import 'package:aportaya_cliente_transparencia/aportaya_cliente_transparencia.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/moleculas/fila_de_dato.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/cu73_verificar_transparencia.dart';
import 'libro_del_grupo_vista.dart';
import 'textos.dart';
import 'textos_de_verificacion_del_grupo.dart';

/// CU-73 · verificar la cadena de transparencia del grupo. Ruta pública. Un grupo
/// sin bloques (`bloquesVerificados == 0`) NO es una cadena rota — el propio CU lo
/// aclara — así que esta pantalla los distingue con dos mensajes distintos, nunca
/// uno solo de "no hay nada".
class PantallaTransparencia extends ConsumerWidget {
  const PantallaTransparencia({super.key, required this.grupoId});
  final String grupoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final verificacion = ref.watch(verificarCadenaProvider(grupoId));
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: PantallaConCabecera(
        titulo: TextosPasanaku.tituloTransparencia,
        cuerpo: SafeArea(
          top: false,
          // UX-M-14: el desplazamiento envuelve todos los estados, no solo el
          // resultado: al 200 % el vacío desbordaba 124 px a 360.
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: EstadoDePantalla<SalidaVerificacionCadena>(
              valor: verificacion,
              etiquetaDeCarga: TextosPasanaku.cargando,
              // Sin «bloques sellados»: la persona no sabe qué es un bloque. Qué va a ver y para qué.
              mensajeVacio:
                  'Todavía no hay registros en este grupo. Cuando empiece a moverse, '
                  'cada registro queda sellado acá y cualquiera puede comprobar que '
                  'nadie lo cambió.',
              vacio: (v) => v.bloquesVerificados == 0,
              iconoVacio: IconosDeMarca.escudo,
              reintentar: () =>
                  ref.invalidate(verificarCadenaProvider(grupoId)),
              exito: (v) => Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  // El pozo y el libro salen del mayor (puerto); sin contrato no se dibujan.
                  LibroDelGrupoVista(grupoId: grupoId),
                  _Resultado(v: v),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _Resultado extends StatelessWidget {
  const _Resultado({required this.v});
  final SalidaVerificacionCadena v;

  @override
  Widget build(BuildContext context) {
    final fallido = v.componenteFallido;
    final t = Tokens.of(context);
    // El sello de la cadena es el héroe cuando no hay libro; el pozo y los movimientos vienen
    // del mayor por su propio puerto (`LibroDelGrupoVista`), nunca de este contrato (CU-73 solo
    // trae integridad y conteo): inventarlos sería una segunda fuente de verdad (regla 91.1.5).
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Tarjeta(
          child: EstadoDeTramite(
            icono: v.integra
                ? IconosDeMarca.custodia
                : IconosDeMarca.estadoError,
            tono: v.integra ? Tono.ok : Tono.error,
            titulo: v.integra
                ? TextosPasanaku.cadenaVerificada
                : TextosPasanaku.cadenaRotaTitulo,
            detalle: v.integra
                ? TextosDeVerificacionDelGrupo.transparenciaExplicacion
                : TextosPasanaku.cadenaRota,
            extra: Semantics(
              label:
                  '${TextosDeVerificacionDelGrupo.bloquesVerificados}: ${v.bloquesVerificados}',
              excludeSemantics: true,
              child: Column(
                children: [
                  Text(
                    '${v.bloquesVerificados}',
                    style: Tipo.cifraGrande.copyWith(color: t.text),
                  ),
                  Text(
                    TextosDeVerificacionDelGrupo.bloquesVerificados,
                    style: Tipo.cuerpoChico.copyWith(color: t.text2),
                  ),
                ],
              ),
            ),
          ),
        ),
        if (!v.integra && v.primerBloqueFallido != null) ...[
          const SizedBox(height: Espacio.s4),
          Tarjeta(
            child: FilaDeDato(
              etiqueta: TextosDeVerificacionDelGrupo.fallaEn,
              valor: TextosDeVerificacionDelGrupo.desdeBloque(
                v.primerBloqueFallido!,
                TextosDeVerificacionDelGrupo.componente(fallido?.name ?? ''),
              ),
            ),
          ),
        ],
      ],
    );
  }
}
