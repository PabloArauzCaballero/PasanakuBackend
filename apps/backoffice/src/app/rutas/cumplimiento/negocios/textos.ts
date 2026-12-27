/** CU-143 · los negocios vistos por Cumplimiento: textos de la lista y de la ficha (sin datos de personas). */
export const textosNegocios = {
  titulo: 'Negocios',
  proposito: 'Los negocios que piden vender en AportaYa. Acá abrís sus documentos y ves el control en listas. Cargar y decidir el alta es de Publicidad.',
  tabla: 'Expedientes de negocios',
  vacio: 'Todavía no hay negocios cargados.',
  explicacionVacio: 'Cuando Publicidad abra el alta de un negocio, aparece acá. No hace falta hacer nada.',
  ayudaBusqueda: 'Buscá por razón social o estado.',
  mas: (n: number) => `Cargar ${n} más`,
  volver: 'Volver a los negocios',
  cargando: 'Cargando el negocio',
  propositoDeLaFicha: 'Cada documento se abre con un motivo, y queda registrado quién lo abrió y para qué.',
  sinPermiso: 'Los documentos de los negocios los abre Cumplimiento. Pedí el permiso a quien administra los accesos.',
  noExiste: 'Ese negocio no existe.',
  explicacionNoExiste: 'Volvé a la lista y elegí otro.',
}
