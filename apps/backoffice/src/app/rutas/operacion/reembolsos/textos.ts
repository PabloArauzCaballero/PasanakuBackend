/** CU-19 · los textos de «Reembolsos por devolver». */
export const textosPorDevolver = {
  titulo: 'Reembolsos por devolver',
  proposito: 'Reembolsos aprobados de cuotas que no se pagaron con saldo. La plata todavía no volvió a la persona. No la mandes por fuera del sistema: podría volver dos veces.',
  vacio: 'No hay reembolsos por devolver.',
  explicacionVacio: 'Cuando se apruebe el reembolso de una cuota pagada por QR, aparece acá hasta que la plata vuelva.',
  denegado: 'Esta lista la ven Tesorería y Auditoría.',
  ayudaBusqueda: 'Busca en la página cargada: pago, reembolso, monto o motivo.',
  espera: (dias: number) => (dias === 0 ? 'Desde hoy' : dias === 1 ? 'Hace 1 día' : `Hace ${dias} días`),
  canales: {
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
  } as Readonly<Record<string, string>>,
  columnas: { aprobadoEn: 'Aprobado el', espera: 'Espera', monto: 'Monto', canal: 'Se pagó por', motivo: 'Motivo', pagoId: 'Pago', reembolsoId: 'Reembolso' },
}
