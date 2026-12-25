import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/fila_de_movimiento.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/libro_del_grupo.dart';
import 'textos_del_libro.dart';

/// H6.S2.M6 · el pozo del grupo como héroe y su libro de movimientos, leídos del mayor. Cuatro
/// estados (cargando, datos, vacío, error); sin contrato del mayor no se dibuja nada.
class LibroDelGrupoVista extends ConsumerWidget {
  const LibroDelGrupoVista({super.key, required this.grupoId});
  final String grupoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final libro = ref.watch(libroDelGrupoProvider(grupoId));
    // Sin contrato (`null`) la sección no existe: ni esqueleto eterno ni cifra inventada.
    if (libro.hasValue && libro.value == null) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s4),
      child: EstadoDePantalla<LibroDelGrupo?>(
        valor: libro,
        etiquetaDeCarga: TextosDelLibro.cargando,
        mensajeVacio: TextosDelLibro.vacio,
        vacio: (l) => l != null && l.lineas.isEmpty,
        iconoVacio: IconosDeMarca.comprobante,
        reintentar: () => ref.invalidate(libroDelGrupoProvider(grupoId)),
        exito: (l) => _Libro(libro: l!),
      ),
    );
  }
}

class _Libro extends StatelessWidget {
  const _Libro({required this.libro});
  final LibroDelGrupo libro;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Tarjeta(
          child: Column(
            children: [
              Text(
                TextosDelLibro.pozo,
                style: Tipo.cuerpoChico.copyWith(color: t.text2),
              ),
              const SizedBox(height: Espacio.s2),
              // Una cifra no se parte: con texto muy grande se achica entera (scaleDown).
              FittedBox(
                fit: BoxFit.scaleDown,
                child: Monto(
                  monto: libro.pozo,
                  moneda: libro.moneda,
                  estilo: Tipo.cifraGrande.copyWith(color: t.text),
                ),
              ),
              const SizedBox(height: Espacio.s2),
              Text(
                TextosDelLibro.pozoOrigen,
                textAlign: TextAlign.center,
                style: Tipo.cuerpoChico.copyWith(color: t.text3),
              ),
            ],
          ),
        ),
        const SizedBox(height: Espacio.s4),
        Text(
          TextosDelLibro.movimientos,
          style: Tipo.titulo3.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s2),
        Tarjeta(
          child: Column(
            children: [
              for (final l in libro.lineas)
                FilaDeMovimiento(
                  concepto: l.concepto,
                  monto: l.monto,
                  moneda: l.moneda,
                  detalle: TextosDelLibro.fecha(l.fecha),
                ),
            ],
          ),
        ),
      ],
    );
  }
}
