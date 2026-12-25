/// El orden del catálogo, por la lista blanca del contrato (AP-CU140-01). La app solo manda
/// uno de estos cuatro valores; nunca texto escrito por la persona.
enum OrdenDeLaTienda {
  recientes('RECIENTES'),
  precioAsc('PRECIO_ASC'),
  precioDesc('PRECIO_DESC'),
  mejorCalificados('MEJOR_CALIFICADOS'),

  /// Exige una zona (AP-CU140-06): sin ella no se ofrece ni se manda.
  cercania('CERCANIA');

  const OrdenDeLaTienda(this.valor);
  final String valor;
}
