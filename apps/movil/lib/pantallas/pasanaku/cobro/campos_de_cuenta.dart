/// Campos del formulario de cuenta destino y qué rechazo de CU-18 señala cada uno.
library;

/// Los campos del formulario que un rechazo del servidor puede señalar.
enum CampoDeCuenta { banco, numero, titular, documento, moneda }

/// Qué campo señala cada rechazo de CU-18. El que no señala uno va arriba del botón.
CampoDeCuenta? campoDelRechazo(String codigo) => switch (codigo) {
  'AP-CU18-01' => CampoDeCuenta.titular,
  'AP-CU18-03' || 'AP-CU18-04' || 'AP-CU18-19' => CampoDeCuenta.numero,
  'AP-CU18-05' => CampoDeCuenta.moneda,
  _ => null,
};
