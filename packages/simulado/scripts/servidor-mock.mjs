/* global Response */
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

import { serve } from '@hono/node-server'
import { createMockServer } from '@scalar/mock-server'
import YAML from 'yaml'

import { guardiaDeEvidencia } from './guardias.mjs'
import { literalesPrimero } from './orden-de-rutas.mjs'

const origen = fileURLToPath(new URL('../generado/prism/todos.yaml', import.meta.url))
const documento = YAML.parse(readFileSync(origen, 'utf8'))
documento.paths = literalesPrimero(documento.paths)
const app = await createMockServer({ document: documento, origin: origen, logger: false })

/** Antes del mock: lo que el servicio real rechazaría (p. ej. un código crudo en lugar de la evidencia) se rechaza igual. */
async function conGuardias(peticion) {
  if (['POST', 'PUT', 'PATCH'].includes(peticion.method)) {
    let cuerpo
    try {
      cuerpo = await peticion.clone().json()
    } catch {
      cuerpo = undefined
    }
    const rechazo = guardiaDeEvidencia(peticion.method, new URL(peticion.url).pathname, cuerpo)
    if (rechazo) {
      return new Response(JSON.stringify(rechazo.cuerpo), {
        status: rechazo.estado,
        headers: { 'content-type': 'application/json' },
      })
    }
  }
  return app.fetch(peticion)
}

serve({ fetch: conGuardias, hostname: '0.0.0.0', port: 4010 }, ({ port }) => {
  console.log(`Simulado OpenAPI escuchando en el puerto ${port}`)
})
