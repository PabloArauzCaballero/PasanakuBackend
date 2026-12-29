/** CU-19 · los textos de «Reembolsos por devolver». */
export const textosPorDevolver = {
  titulo: 'Reembolsos por devolver',
  proposito: 'Reembolsos aprobados cuya plata todavía no llegó a la persona. No la mandes por fuera del sistema: podría volver dos veces.',
  vacio: 'No hay reembolsos por devolver.',
  explicacionVacio: 'Cada reembolso aprobado aparece acá hasta que la plata llegue.',
  denegado: 'Esta lista la ven Tesorería y Auditoría.',
  ayudaBusqueda: 'Busca en la página cargada: pago, reembolso, monto o motivo.',
  espera: (dias: number) => (dias === 0 ? 'Desde hoy' : dias === 1 ? 'Hace 1 día' : `Hace ${dias} días`),
  canales: {
    BILLETERA_MOVIL: 'Saldo',
    QR_INTEROPERABLE: 'QR',
    TRANSFERENCIA_BANCARIA: 'Transferencia',
    TARJETA: 'Tarjeta',
    EFECTIVO_AL_ORGANIZADOR: 'Efectivo',
    FONDO_GARANTIA: 'Fondo de garantía',
    COMPENSACION_INTERNA: 'Compensación',
  } as Readonly<Record<string, string>>,
  motivos: {
    DUPLICADO: 'Pago duplicado',
    MONTO_ERRONEO: 'Monto equivocado',
    NO_RECONOCIDO: 'No lo reconoce',
    SERVICIO_NO_PRESTADO: 'No se prestó el servicio',
    DESCARGO_ACEPTADO: 'Descargo aceptado',
  } as Readonly<Record<string, string>>,
  columnas: { aprobadoEn: 'Aprobado el', monto: 'Monto', canal: 'Se pagó por', motivo: 'Motivo', pagoId: 'Pago', reembolsoId: 'Reembolso' },
}
