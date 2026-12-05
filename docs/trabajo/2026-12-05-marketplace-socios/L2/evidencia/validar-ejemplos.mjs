// Replica de packages/simulado/pruebas/ejemplos-contra-esquema.spec.ts (sin vitest: corepack no llega a repo.yarnpkg.com).
import Ajv2020 from 'ajv/dist/2020.js'
import addFormats from 'ajv-formats'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
const [generado, carpeta, ...ops] = process.argv.slice(2)
const doc = JSON.parse(readFileSync(join(generado, 'publicidad.json'), 'utf8'))
const ajv = new Ajv2020({ strict: false, allErrors: true }); addFormats(ajv)
const resolver = (o) => (o && o.$ref ? resolver(o.$ref.split('/').slice(1).reduce((a, k) => a[k], doc)) : o)
let fallas = 0
for (const op of ops) {
  const ej = JSON.parse(readFileSync(join(carpeta, op + '.json'), 'utf8'))
  const operacion = doc.paths[ej.ruta]?.[ej.metodo]
  if (!operacion || operacion.operationId !== op) { console.log(`FAIL ${op}: el contrato no tiene ${ej.metodo} ${ej.ruta}`); fallas++; continue }
  for (const [esc, e] of Object.entries(ej.escenarios)) {
    if (e.estado === 503 || e.estado === 202) { console.log(`  ${op}/${esc} (${e.estado}): lo agrega el simulado, no el contrato (igual que la spec)`); continue }
    const r = resolver(operacion.responses?.[String(e.estado)])
    if (!r) { console.log(`FAIL ${op}/${esc}: el contrato no declara ${e.estado}`); fallas++; continue }
    const esquema = r.content?.['application/json']?.schema
    if (!esquema) { console.log(`  ${op}/${esc} (${e.estado}): sin cuerpo en el contrato`); continue }
    const v = ajv.compile({ ...esquema, components: doc.components })
    const ok = v(e.cuerpo)
    if (!ok) fallas++
    console.log(`${ok ? 'PASS' : 'FAIL'} ${op}/${esc} (${e.estado})${ok ? '' : ': ' + ajv.errorsText(v.errors)}`)
  }
}
console.log(`fallas=${fallas}`); process.exit(fallas ? 1 : 0)
