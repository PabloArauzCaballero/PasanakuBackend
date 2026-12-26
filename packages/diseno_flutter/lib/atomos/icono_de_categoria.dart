import 'package:flutter/widgets.dart';
import 'package:lucide_icons_flutter/lucide_icons.dart';

import 'tinte.dart';

/// Los códigos de `categoria_comercial` (semilla 27, CU-140) y su ícono, del mismo set que
/// `IconosDeMarca`.
const iconosPorCategoria = <String, IconData>{
  'ALMACEN': LucideIcons.shoppingBasket,
  'TECNOLOGIA': LucideIcons.laptop,
  'HOGAR': LucideIcons.sofa,
  'SALUD_FARMACIA': LucideIcons.pill,
  'BELLEZA_CUIDADO': LucideIcons.scissors,
  'MODA_CALZADO': LucideIcons.shirt,
  'EDUCACION_LIBRERIA': LucideIcons.graduationCap,
  'BEBES_NINOS': LucideIcons.baby,
  'MASCOTAS': LucideIcons.pawPrint,
  'DEPORTES': LucideIcons.dumbbell,
  'FERRETERIA_CONSTRUCCION': LucideIcons.hammer,
  'RESTAURANTES_COMIDA': LucideIcons.utensils,
  'MOVILIDAD_REPUESTOS': LucideIcons.car,
  'SERVICIOS': LucideIcons.conciergeBell,
};

/// El de una categoría que la app no conoce.
const iconoDeCategoriaDesconocida = LucideIcons.tag;

/// El ícono de una categoría de la tienda, por su **código** (la clave pública y estable de
/// la API). El backoffice puede crear categorías nuevas: un código que la app no conoce cae
/// en uno neutro, nunca en el de otra categoría.
IconData iconoDeCategoria(String codigo) =>
    iconosPorCategoria[codigo.trim().toUpperCase()] ??
    iconoDeCategoriaDesconocida;

const _tintes = <String, Tinte>{
  'ALMACEN': Tinte.miel,
  'TECNOLOGIA': Tinte.cielo,
  'HOGAR': Tinte.marca,
  'SALUD_FARMACIA': Tinte.uva,
  'BELLEZA_CUIDADO': Tinte.miel,
  'MODA_CALZADO': Tinte.cielo,
  'EDUCACION_LIBRERIA': Tinte.marca,
  'BEBES_NINOS': Tinte.uva,
  'MASCOTAS': Tinte.miel,
  'DEPORTES': Tinte.cielo,
  'FERRETERIA_CONSTRUCCION': Tinte.marca,
  'RESTAURANTES_COMIDA': Tinte.uva,
  'MOVILIDAD_REPUESTOS': Tinte.miel,
  'SERVICIOS': Tinte.cielo,
};

/// El tono suave de una categoría. Son cuatro para catorce, así que se repiten: en el orden de
/// la semilla dos vecinas nunca comparten tono, y lo que identifica es el ícono y el nombre.
Tinte tinteDeCategoria(String codigo) =>
    _tintes[codigo.trim().toUpperCase()] ?? Tinte.marca;
