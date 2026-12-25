/// La casa de la pestaña «Tienda» (CORR-C, D1-b).
const rutaDeLaTienda = '/alianzas/tienda';

/// El detalle de una oferta, apilado dentro de la pestaña (la barra sigue a la vista).
String rutaDeLaPublicacion(String publicacionId) =>
    '$rutaDeLaTienda/$publicacionId';

/// La página de un comercio (CU-140 paso 5).
String rutaDelSocio(String socioId) => '$rutaDeLaTienda/socios/$socioId';

/// «Mis compras» (CU-141), dentro de la pestaña.
const rutaDeMisCompras = '$rutaDeLaTienda/mis-compras';

/// El seguimiento de una compra propia: estado, dónde retirar y cancelar.
String rutaDeMiCompra(String compraId) => '$rutaDeMisCompras/$compraId';

/// Las ofertas guardadas.
const rutaDeGuardados = '$rutaDeLaTienda/guardados';
