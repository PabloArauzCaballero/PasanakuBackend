const plural = (n: number, uno: string, varios: string) => `${n} ${n === 1 ? uno : varios}`

/** Activar un proveedor de pago, correr un trabajo de inversiones a mano y cambiar al administrador de un grupo. */
export const textosDeActos = {
  si: 'Sí',
  no: 'No',
  tipos: { BANCO: 'Banco', BILLETERA: 'Billetera', PASARELA: 'Pasarela' },
  proveedor: {
    cambio: (prioridad: number) => ({ antes: 'Apagado: no recibe ningún cobro.', despues: `Encendido: recibe cobros, con prioridad ${prioridad}.` }),
    codigo: 'Código',
    direccion: 'Dirección del servicio',
    comision: 'Comisión sobre el importe',
    porcentaje: (p: string) => `${p.replace('.', ',')} %`,
    fija: 'Comisión fija',
    avisa: 'Avisa cuando se paga',
    consulta: 'Permite consultar un pago',
  },
  corrida: {
    dia: 'Día del interés',
    DEVENGAR: {
      titulo: 'Calcular el interés de un día',
      cambio: (n: number) => ({ antes: 'No se calculó nada con este pedido.', despues: `Se registra el interés de ese día en ${plural(n, 'inversión', 'inversiones')}. La que ya lo tiene queda igual.` }),
    },
    REINTENTAR_INSTRUCCIONES: {
      titulo: 'Reintentar movimientos de inversiones',
      cambio: (n: number) => ({ antes: `Hoy hay ${plural(n, 'movimiento', 'movimientos')} sin registrar.`, despues: `Se vuelve a intentar con ${plural(n, 'movimiento', 'movimientos')}. Cada uno se registra una sola vez.` }),
    },
  },
  sustitucion: {
    cambio: { antes: 'Administra la persona que sale.', despues: 'Administra la persona que entra. La que sale sigue en el grupo, con sus cupos y sus deudas.' },
    vence: 'Vence',
    sale: 'Sale de la administración',
    entra: 'Entra a la administración',
    grupo: 'Grupo',
  },
} as const
