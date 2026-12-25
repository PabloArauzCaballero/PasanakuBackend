import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import 'zona_de_busqueda.dart';

export 'zona_de_busqueda.dart';

/// Lo que el buscador espera después de la última tecla antes de pedir (CU-140 §Interfaz).
/// Es una regla del producto (no pedir en cada letra), no una animación: vive acá.
const esperaDelBuscador = Duration(milliseconds: 300);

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

/// Un precio de filtro como lo pide el contrato: cadena decimal con dos cifras (`^\d+\.\d{2}$`).
final _formaDelPrecio = RegExp(r'^\d+\.\d{2}$');

/// Cifras enteras que admite un precio de filtro: DECIMAL(14,2) deja 12 antes de la coma (regla
/// 91.1.1). Un número más largo no es un importe que la tienda pueda tener (veredicto R0-618 H1;
/// el tope en el contrato queda para L1, A-R0-1).
const cifrasEnterasDelPrecio = 12;

final _precioEscrito = RegExp(
  r'^(\d{1,3}(?:\.\d{3}){1,3}|\d{1,12})(?:,(\d{1,2}))?$',
);

/// Lo que la persona escribe en el campo de precio («50», «50,5», «1.250,00») llevado a la
/// forma del contrato («50.00», «50.50», «1250.00»), o `null` si no es un importe o pasa de
/// [cifrasEnterasDelPrecio] cifras enteras. Nunca pasa por `double` ni por `int.parse`: se
/// trabaja con las cifras como texto (un `int.parse` de 20 cifras lanza; en web pierde precisión).
String? precioDelContrato(String escrito) {
  final limpio = escrito.trim().replaceAll(' ', '');
  if (limpio.isEmpty) return null;
  final m = _precioEscrito.firstMatch(limpio);
  if (m == null) return null;
  final enteros = m
      .group(1)!
      .replaceAll('.', '')
      .replaceFirst(RegExp(r'^0+(?=\d)'), '');
  final centavos = (m.group(2) ?? '').padRight(2, '0');
  final normal = '$enteros.$centavos';
  return _formaDelPrecio.hasMatch(normal) ? normal : null;
}

/// `true` si lo escrito tiene forma de importe pero más cifras enteras de las que admite la
/// tienda: la hoja lo explica en el campo con un texto propio en vez del genérico.
bool precioPasaDelTope(String escrito) {
  final limpio = escrito.trim().replaceAll(' ', '');
  final m = RegExp(r'^([\d.]+)(?:,\d{1,2})?$').firstMatch(limpio);
  if (m == null) return false;
  final cifras = m
      .group(1)!
      .replaceAll('.', '')
      .replaceFirst(RegExp(r'^0+'), '');
  return cifras.length > cifrasEnterasDelPrecio;
}

/// El precio del contrato en centavos, para comparar mínimo y máximo sin `double`. Es
/// `BigInt` a propósito: con `int`, 17 cifras × 100 desborda a negativo en silencio y un rango
/// inválido pasa como válido (veredicto R0-618 H2). No depende del tope de [precioDelContrato].
BigInt centavosDe(String precio) {
  final partes = precio.split('.');
  return BigInt.parse(partes[0]) * BigInt.from(100) + BigInt.parse(partes[1]);
}

/// Los filtros de la tienda (CU-140). Inmutables: cambiar uno crea otros y vuelve a pedir la
/// primera página. `precioMin`/`precioMax` ya están en la forma del contrato.
class FiltrosDeLaTienda {
  const FiltrosDeLaTienda({
    this.q = '',
    this.categoria,
    this.precioMin,
    this.precioMax,
    this.entregaMaxDias,
    this.calificacionMin,
    this.zona,
    this._orden = OrdenDeLaTienda.recientes,
  });

  final String q;
  final String? categoria;
  final String? precioMin;
  final String? precioMax;
  final int? entregaMaxDias;
  final int? calificacionMin;
  final ZonaDeBusqueda? zona;
  final OrdenDeLaTienda _orden;

  /// Sin zona no hay «más cerca»: vuelve al orden de siempre.
  OrdenDeLaTienda get orden =>
      zona == null && _orden == OrdenDeLaTienda.cercania
      ? OrdenDeLaTienda.recientes
      : _orden;

  /// El texto que viaja: sin espacios a los lados y solo si tiene 2 letras o más (con una
  /// sola el servidor respondería AP-CU140-04; la app ni lo manda).
  String? get qParaEnviar {
    final limpio = q.trim();
    return limpio.length >= 2 ? limpio : null;
  }

  /// Cuántos filtros de la hoja están puestos (sin contar búsqueda ni categoría). El rango
  /// de precio es UNO aunque tenga mínimo y máximo.
  int get enLaHoja => [
    precioMin ?? precioMax,
    entregaMaxDias,
    calificacionMin,
    if (orden != OrdenDeLaTienda.recientes) orden,
  ].where((f) => f != null).length;

  bool get hayAlguno =>
      qParaEnviar != null || categoria != null || zona != null || enLaHoja > 0;

  FiltrosDeLaTienda con({
    String? q,
    String? Function()? categoria,
    String? Function()? precioMin,
    String? Function()? precioMax,
    int? Function()? entregaMaxDias,
    int? Function()? calificacionMin,
    ZonaDeBusqueda? Function()? zona,
    OrdenDeLaTienda? orden,
  }) => FiltrosDeLaTienda(
    q: q ?? this.q,
    categoria: categoria == null ? this.categoria : categoria(),
    precioMin: precioMin == null ? this.precioMin : precioMin(),
    precioMax: precioMax == null ? this.precioMax : precioMax(),
    entregaMaxDias: entregaMaxDias == null
        ? this.entregaMaxDias
        : entregaMaxDias(),
    calificacionMin: calificacionMin == null
        ? this.calificacionMin
        : calificacionMin(),
    zona: zona == null ? this.zona : zona(),
    orden: orden ?? this.orden,
  );

  /// Los mismos filtros sin búsqueda ni hoja: lo que ofrece el vacío para «quitar filtros».
  FiltrosDeLaTienda get sinFiltros => const FiltrosDeLaTienda();

  @override
  bool operator ==(Object other) =>
      other is FiltrosDeLaTienda &&
      other.qParaEnviar == qParaEnviar &&
      other.categoria == categoria &&
      other.precioMin == precioMin &&
      other.precioMax == precioMax &&
      other.entregaMaxDias == entregaMaxDias &&
      other.calificacionMin == calificacionMin &&
      other.zona == zona &&
      other.orden == orden;

  @override
  int get hashCode => Object.hash(
    qParaEnviar,
    categoria,
    precioMin,
    precioMax,
    entregaMaxDias,
    calificacionMin,
    zona,
    orden,
  );
}

/// Por qué un rango de precio no se puede pedir, o `null` si se puede (AP-CU140-02 del lado
/// de la app: no se manda lo que el servidor va a rechazar).
String? problemaDelRango(String? minimo, String? maximo) {
  if (minimo == null || maximo == null) return null;
  return centavosDe(minimo) > centavosDe(maximo)
      ? 'El mínimo no puede ser mayor que el máximo.'
      : null;
}

/// Los filtros vigentes de la tienda. Se reinician con la sesión.
class FiltrosActuales extends Notifier<FiltrosDeLaTienda> {
  @override
  FiltrosDeLaTienda build() {
    ref.watch(generacionDeSesionProvider);
    return const FiltrosDeLaTienda();
  }

  void poner(FiltrosDeLaTienda nuevos) {
    if (nuevos != state) state = nuevos;
  }
}

final filtrosDeLaTiendaProvider =
    NotifierProvider<FiltrosActuales, FiltrosDeLaTienda>(FiltrosActuales.new);
