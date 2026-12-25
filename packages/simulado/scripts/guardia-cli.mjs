/**
 * Las guardias del simulado como comando: lee `{ metodo, ruta, cuerpo }` por la entrada estándar y escribe el rechazo
 * (`{ estado, cuerpo }`) o `null`. Lo usa la prueba de contrato de la app móvil (Dart) para ejercitar EXACTAMENTE el
 * mismo código que corre el simulado, sin copiarlo.
 */
import { guardiaDeEvidencia } from './guardias.mjs'

let texto = ''
for await (const trozo of process.stdin) texto += trozo
const { metodo, ruta, cuerpo } = JSON.parse(texto)
process.stdout.write(JSON.stringify(guardiaDeEvidencia(metodo, ruta, cuerpo)))
