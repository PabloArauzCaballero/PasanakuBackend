// La evidencia guardada trae «0.50» en las afinidades que nadie midió (el punto medio de la configuración). Se muestra
// «sin medir»; lo guardado no se toca. Las evidencias anteriores a la marca no la traen: ahí solo se reemplaza el punto
// medio, que es lo único que el servicio pasaba cuando no medía.
const AFINIDAD = /("afinidad(?:Reputacion|Monto|Geografia|Historial)":\s*)"([^"]*)"/g
const MARCA = /"afinidadesSinMedir":\s*"true"/
const NEUTRO = '0.50'

export function evidenciaLegible(evidencia: string): string {
  const ningunaSeMidio = MARCA.test(evidencia)
  return evidencia.replace(AFINIDAD, (todo, campo: string, valor: string) =>
    ningunaSeMidio || valor === NEUTRO ? `${campo}"sin medir"` : todo,
  )
}
