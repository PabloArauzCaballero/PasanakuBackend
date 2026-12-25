import type { NombreDeIcono } from '@aportaya/ui/icono/icono'
import type { Vista } from './roles'

export type EntradaDeMenu = { vista: Vista; ruta: string; texto: string; icono: NombreDeIcono }
export type GrupoDeMenu = { titulo: string; entradas: readonly EntradaDeMenu[] }

/**
 * El menú lateral del portal: grupos fijos, cada pantalla con su ícono, nada se pliega y no hay «Inicio» (pedido de
 * Pablo). La vista de llegada es Analítica y sentimiento, que abre con el resumen del negocio (ambigüedad A1 del plan).
 */
export const MENU: readonly GrupoDeMenu[] = [
  {
    titulo: 'Negocio',
    entradas: [
      { vista: 'analitica', ruta: '/analitica', texto: 'Analítica y sentimiento', icono: 'grafico' },
      { vista: 'ventas', ruta: '/ventas', texto: 'Ventas', icono: 'recibo' },
    ],
  },
  {
    titulo: 'Catálogo',
    entradas: [
      { vista: 'productos', ruta: '/productos', texto: 'Productos', icono: 'paquete' },
      { vista: 'importar', ruta: '/importar', texto: 'Importar catálogo', icono: 'archivoCsv' },
    ],
  },
  {
    titulo: 'Dinero',
    entradas: [
      { vista: 'billetera', ruta: '/billetera', texto: 'Billetera', icono: 'billetera' },
      { vista: 'retirar', ruta: '/retirar', texto: 'Retirar', icono: 'retiro' },
    ],
  },
  {
    titulo: 'Clientes',
    entradas: [
      { vista: 'resenas', ruta: '/resenas', texto: 'Reseñas', icono: 'estrella' },
      { vista: 'sugerencias', ruta: '/sugerencias', texto: 'Sugerencias', icono: 'bombilla' },
      { vista: 'chats', ruta: '/chats', texto: 'Chats con clientes', icono: 'mensaje' },
    ],
  },
  {
    titulo: 'Cuenta',
    entradas: [
      { vista: 'perfil', ruta: '/perfil', texto: 'Perfil del negocio', icono: 'etiqueta' },
      { vista: 'sucursales', ruta: '/sucursales', texto: 'Sucursales', icono: 'ubicacion' },
      { vista: 'usuarios', ruta: '/usuarios', texto: 'Usuarios', icono: 'grupo' },
    ],
  },
]
