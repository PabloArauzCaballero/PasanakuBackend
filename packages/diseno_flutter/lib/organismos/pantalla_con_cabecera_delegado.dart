part of 'pantalla_con_cabecera.dart';

/// La cabecera que se compacta al desplazar: título grande abajo, chico arriba. Aparte de
/// [PantallaConCabecera] para que ninguno de los dos archivos pase de 200 líneas.
class _Cabecera extends SliverPersistentHeaderDelegate {
  _Cabecera({
    required this.t,
    required this.titulo,
    required this.accion,
    required this.alVolver,
    required this.conVolver,
    required this.heroe,
    required this.arriba,
    required this.altoDelTitulo,
  });

  /// Del build de la pantalla: leídos acá no seguían al tema en caliente (R3-08).
  final Tokens t;
  final String titulo;
  final Widget? accion;
  final VoidCallback? alVolver;
  final bool conVolver;
  final Object? heroe;
  final double arriba;
  final double altoDelTitulo;

  static const _fila = kToolbarHeight;

  /// Desde qué parte del recorrido aparece el título chico.
  static const _entraElChico = 0.6;

  @override
  double get minExtent => arriba + _fila;

  @override
  double get maxExtent => arriba + _fila + altoDelTitulo;

  @override
  Widget build(BuildContext context, double desplazado, bool encima) {
    final avance = (desplazado / (maxExtent - minExtent)).clamp(0.0, 1.0);
    final puedeVolver =
        conVolver && (alVolver != null || Navigator.of(context).canPop());
    return DecoratedBox(
      decoration: BoxDecoration(
        color: t.bg,
        border: Border(
          bottom: BorderSide(
            color: t.border.withValues(alpha: avance),
            width: Borde.fino,
          ),
        ),
      ),
      child: Padding(
        padding: EdgeInsets.only(top: arriba),
        child: Stack(
          fit: StackFit.expand,
          children: [
            Positioned(
              top: 0,
              left: 0,
              right: 0,
              height: _fila,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
                child: Row(
                  children: [
                    if (puedeVolver)
                      Padding(
                        padding: const EdgeInsets.only(right: Espacio.s3),
                        child: BotonDeCabecera(
                          icono: IconosDeMarca.volver,
                          etiqueta: 'Volver',
                          onTap:
                              alVolver ??
                              () => Navigator.of(context).maybePop(),
                        ),
                      ),
                    // El título chico es el mismo que el grande: el lector lo lee una vez.
                    Expanded(
                      child: ExcludeSemantics(
                        child: Opacity(
                          // Entra recién cuando el grande ya se fue debajo de la fila.
                          opacity:
                              ((avance - _entraElChico) / (1 - _entraElChico))
                                  .clamp(0.0, 1.0),
                          child: Text(
                            titulo,
                            style: Tipo.titulo3.copyWith(color: t.text),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                      ),
                    ),
                    ?accion,
                  ],
                ),
              ),
            ),
            // El título grande vive en su franja, debajo de la fila: al compactarse la
            // franja, sube con el contenido y se recorta en el borde de la fila. Nunca
            // se superpone al título chico.
            Positioned(
              top: _fila,
              left: Espacio.s4,
              right: Espacio.s4,
              bottom: 0,
              child: ClipRect(
                child: OverflowBox(
                  alignment: Alignment.bottomLeft,
                  minHeight: 0,
                  maxHeight: altoDelTitulo,
                  child: Align(
                    alignment: Alignment.topLeft,
                    child: Semantics(
                      header: true,
                      child: Opacity(
                        opacity: 1 - avance,
                        child: heroe == null
                            ? Text(
                                titulo,
                                style: Tipo.tituloPantalla.copyWith(
                                  color: t.text,
                                ),
                                maxLines: 3,
                                overflow: TextOverflow.ellipsis,
                              )
                            : HeroeDeTexto(
                                etiqueta: heroe!,
                                texto: titulo,
                                estilo: Tipo.tituloPantalla.copyWith(
                                  color: t.text,
                                ),
                                maxLineas: 3,
                              ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  @override
  bool shouldRebuild(_Cabecera viejo) =>
      viejo.t != t ||
      viejo.titulo != titulo ||
      viejo.accion != accion ||
      viejo.heroe != heroe ||
      viejo.conVolver != conVolver ||
      viejo.arriba != arriba ||
      viejo.altoDelTitulo != altoDelTitulo;
}
