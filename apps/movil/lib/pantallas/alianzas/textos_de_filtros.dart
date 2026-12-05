/// Los textos del buscador, el carrusel y los filtros de la tienda (CU-140).
abstract final class TextosDeFiltros {
  static const buscar = 'Buscar en la tienda';
  static const categorias = 'Categorías';
  static const categoriasFallo =
      'No pudimos traer las categorías. Podés buscar igual o probar de nuevo.';
  static const reintentar = 'Probar de nuevo';
  static const filtros = 'Filtros';
  static String filtrosConCuenta(int n) => n == 0 ? filtros : 'Filtros ($n)';
  static const quitarFiltros = 'Quitar filtros';

  // Hoja
  static const tituloHoja = 'Filtrar y ordenar';
  static const aplicar = 'Ver resultados';
  static const precio = 'Precio en bolivianos';
  static const precioMin = 'Desde';
  static const precioMax = 'Hasta';
  static const precioEjemplo = 'Ej.: 50,00';
  static const precioMalo = 'Escribí un importe, por ejemplo 50 o 50,50.';
  static const precioMuyAlto =
      'El importe puede tener hasta 12 cifras antes de la coma.';
  static const entrega = 'Te llega en';
  static const calificacion = 'Calificación';
  static const orden = 'Ordenar por';
  static const cualquiera = 'Cualquiera';
  static String hastaDias(int d) => d == 1 ? 'Hasta 1 día' : 'Hasta $d días';
  static String desdeEstrellas(int n) => '$n o más estrellas';
  static const recientes = 'Más nuevas';
  static const precioAsc = 'Menor precio';
  static const precioDesc = 'Mayor precio';
  static const mejorCalificados = 'Mejor calificadas';

  // Chips activos
  static String chipPrecio(String? min, String? max) => switch ((min, max)) {
    (final a?, final b?) => 'Bs $a a $b',
    (final a?, null) => 'Desde Bs $a',
    (null, final b?) => 'Hasta Bs $b',
    _ => '',
  };

  // Vacío con filtros (CU-140 3a: la app dice qué filtro quitar)
  static const sinResultadosTitulo = 'No encontramos ofertas con esos filtros';
  static const sinResultadosDetalle =
      'Probá con otra palabra, otra categoría o quitá algún filtro de arriba.';
  static const noDisponibleAccion = 'Ver toda la tienda';
}
