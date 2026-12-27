/// CU-65 · salir de un grupo (`grupos.yaml`, `solicitarRetiro`). Cada texto dice qué pasó y qué
/// puede hacer la persona. El importe no va en el texto: viene del servidor y lo pinta la pantalla.
library;

const cuotaVencidaParaSalir = 'AP-CU65-06';

/// La cuenta cambió entre que la persona la vio y confirmó: se le muestra de nuevo.
const laCuentaCambio = 'AP-CU65-08';
const yaCobroYLeFalta = 'AP-CU65-02';

const Map<String, String> retiroDelGrupo = {
  'AP-CU65-01':
      'Ya no estás activo en este grupo. Si pediste tu retiro antes, ya quedó registrado.',
  yaCobroYLeFalta:
      'Ya cobraste tu turno y el grupo cuenta con lo que te falta aportar: no podés salir hasta completarlo.',
  'AP-CU65-04':
      'Tu turno se está entregando ahora. Esperá a que termine para pedir tu retiro.',
  'AP-CU65-05':
      'Las cuotas de este grupo se están actualizando. Si acabás de pagar una, falta que se acredite. '
      'Probá de nuevo en unos minutos.',
  cuotaVencidaParaSalir:
      'Tenés una cuota vencida en este grupo: pagala para poder salir.',
  laCuentaCambio:
      'La cuenta cambió desde que la viste. No pedimos tu retiro: revisala y volvé a confirmar.',
  'AP-CU65-07':
      'No pudimos revisar tus cuotas, así que no pedimos tu retiro. Probá de nuevo en unos minutos.',
};

final RegExp _montoPositivo = RegExp(r'^\d{1,12}\.\d{2}$');
final RegExp _moneda = RegExp(r'^[A-Z]{3}$');

/// `detalle.monto` y `detalle.moneda` del cuerpo de error, solo si vienen los dos y bien formados:
/// un importe a medias no se muestra ni se completa (regla 91.1.2).
({String monto, String moneda})? importeDelDetalle(Object? detalle) =>
    switch (detalle) {
      {'monto': final String monto, 'moneda': final String moneda}
          when _montoPositivo.hasMatch(monto) && _moneda.hasMatch(moneda) =>
        (monto: monto, moneda: moneda),
      _ => null,
    };
