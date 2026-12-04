/// La casa de la pestaña «Tienda» (CORR-C, D1-b).
const rutaDeLaTienda = '/alianzas/tienda';

/// El detalle de una oferta, apilado dentro de la pestaña (la barra sigue a la vista).
String rutaDeLaPublicacion(String publicacionId) =>
    '$rutaDeLaTienda/$publicacionId';
