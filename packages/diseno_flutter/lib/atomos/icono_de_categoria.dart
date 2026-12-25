import 'package:flutter/widgets.dart';
import 'package:lucide_icons_flutter/lucide_icons.dart';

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
