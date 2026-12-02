/// Las opciones cerradas del formulario de «Organizar un grupo»: lo que la persona elige
/// entre tarjetas, con el nombre que se le muestra. Las claves son los valores del contrato.
library;

const periodicidades = {
  'SEMANAL': (nombre: 'Semanal', alAno: '52 turnos al año'),
  'QUINCENAL': (nombre: 'Quincenal', alAno: '24 al año'),
  'MENSUAL': (nombre: 'Mensual', alAno: '12 al año'),
  'BIMENSUAL': (nombre: 'Bimensual', alAno: '6 al año'),
};

// El orden de cobro no se elige al crear (grupos 2.0.0, ADR-059): lo fija el servidor
// con la calificación de cada integrante al iniciar el grupo (CU-137).
