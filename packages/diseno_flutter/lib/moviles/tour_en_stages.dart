import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';
import '../atomos/boton.dart';
import '../atomos/boton_variante.dart';
import '../atomos/movimiento.dart';
import '../tokens/tokens.dart';
import 'mostrar_hoja_de_marca.dart';

part 'tour_en_stages_datos.dart';
part 'tour_en_stages_pagina.dart';
part 'tour_en_stages_pie.dart';

/// Un paso del recorrido o walkthrough por etapas.
class EtapaDelTour {
  const EtapaDelTour({
    required this.etiqueta,
    required this.titulo,
    required this.subtitulo,
    required this.descripcion,
    required this.icono,
    required this.colorAcento,
    required this.destacados,
  });

  final String etiqueta;
  final String titulo;
  final String subtitulo;
  final String descripcion;
  final IconData icono;
  final Color colorAcento;
  final List<String> destacados;
}

/// Walkthrough interactivo en etapas (Stages) con diseño ultra-estético
/// y psicología de marketing enfocada en progreso, estatus y confianza comunitaria.
class TourEnStages extends StatefulWidget {
  const TourEnStages({
    super.key,
    this.etapas = etapasPorDefecto,
    this.onCompletar,
  });

  final List<EtapaDelTour> etapas;
  final VoidCallback? onCompletar;

  static const List<EtapaDelTour> etapasPorDefecto = _etapasPorDefecto;

  static Future<void> mostrar(
    BuildContext context, {
    List<EtapaDelTour> etapas = etapasPorDefecto,
    VoidCallback? onCompletar,
  }) => mostrarHojaDeMarca<void>(
    context,
    useSafeArea: true,
    backgroundColor: Colors.transparent,
    builder: (c) => TourEnStages(
      etapas: etapas,
      onCompletar: () {
        Navigator.of(c).pop();
        onCompletar?.call();
      },
    ),
  );

  @override
  State<TourEnStages> createState() => _TourEnStagesState();
}

class _TourEnStagesState extends State<TourEnStages> {
  late final PageController _pageController;
  int _paginaActual = 0;

  @override
  void initState() {
    super.initState();
    _pageController = PageController();
  }

  @override
  void dispose() {
    _pageController.dispose();
    super.dispose();
  }

  /// Cambia de etapa. Con «reducir movimiento» salta sin recorrido: `animateToPage` no
  /// admite duración cero (lo comprueba el framework), así que ahí se usa `jumpToPage`.
  void _irA(int pagina) {
    if (reducirMovimiento(context)) {
      _pageController.jumpToPage(pagina);
    } else {
      _pageController.animateToPage(
        pagina,
        duration: Movimiento.pagina,
        curve: Movimiento.llega,
      );
    }
  }

  void _irASiguiente() {
    if (_paginaActual < widget.etapas.length - 1) {
      _irA(_paginaActual + 1);
    } else {
      widget.onCompletar?.call();
    }
  }

  void _irAAtras() {
    if (_paginaActual > 0) _irA(_paginaActual - 1);
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final esUltima = _paginaActual == widget.etapas.length - 1;

    return Container(
      constraints: BoxConstraints(
        maxHeight: MediaQuery.of(context).size.height * 0.90,
      ),
      decoration: BoxDecoration(
        color: t.surface,
        borderRadius: const BorderRadius.vertical(
          top: Radius.circular(Radios.xl),
        ),
        border: Border.all(color: t.border),
      ),
      child: SafeArea(
        top: false,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            // Barra superior con botón cerrar y título
            Padding(
              padding: const EdgeInsets.fromLTRB(
                Espacio.s4,
                Espacio.s3,
                Espacio.s4,
                Espacio.s1,
              ),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Row(
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: Espacio.s2,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: t.surface2,
                          borderRadius: BorderRadius.circular(Radios.sm),
                          border: Border.all(color: t.border),
                        ),
                        child: Text(
                          'Paso ${_paginaActual + 1} de ${widget.etapas.length}',
                          style: Tipo.etiqueta.copyWith(
                            color: t.text2,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ],
                  ),
                  TextButton(
                    onPressed: widget.onCompletar,
                    child: Text(
                      esUltima ? 'Cerrar' : 'Saltar tour',
                      style: Tipo.etiqueta.copyWith(color: t.text3),
                    ),
                  ),
                ],
              ),
            ),

            // Contenedor deslizable de etapas
            Flexible(
              child: PageView.builder(
                controller: _pageController,
                itemCount: widget.etapas.length,
                onPageChanged: (i) => setState(() => _paginaActual = i),
                itemBuilder: (context, index) =>
                    _PaginaDeEtapa(widget.etapas[index]),
              ),
            ),
            // Puntos indicadores y botones de navegación
            _PieDelTour(
              etapas: widget.etapas,
              paginaActual: _paginaActual,
              esUltima: esUltima,
              onAtras: _irAAtras,
              onSiguiente: _irASiguiente,
            ),
          ],
        ),
      ),
    );
  }
}
