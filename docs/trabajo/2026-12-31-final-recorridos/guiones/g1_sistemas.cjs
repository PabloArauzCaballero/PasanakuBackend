/** G1 · accesos y sistemas. Uso: node g1_sistemas.cjs <CARGO...> */
const { correr, ver, sql, plano, captura, firmar, ir } = require('./comun_pantalla.cjs')
const sufijo = () => String(Date.now() % 100000000).padStart(8, '0')

/** Alta de un usuario interno sintetico, firmada con el segundo factor. */
async function alta({ page }, cargo) {
  await ir(page, '/sistemas/usuarios-internos')
  await page.getByRole('button', { name: 'Nuevo usuario interno' }).click()
  const d = page.getByRole('dialog')
  const n = sufijo()
  const correo = `interno.${n}@ejemplo.invalid`
  await d.getByLabel('Nombres').fill('Persona')
  await d.getByLabel('Apellidos').fill(`Sintetica ${n}`)
  await d.getByLabel('Correo institucional').fill(correo)
  await d.getByLabel('Teléfono móvil').fill(`+5917${n.slice(0, 7)}`)
  await d.getByLabel('Fecha de nacimiento').fill('1990-01-01')
  await d.getByLabel('Departamento').selectOption({ index: 1 })
  await d.getByLabel('Cargo').fill('Analista de prueba')
  await d.getByLabel('Rol inicial').selectOption({ label: 'Soporte y atención al cliente (SOPORTE)' })
  await firmar(page, d, cargo, 'Crear usuario', 'Alta sintetica del recorrido por cargo')
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const fila = sql(`SELECT u.estado||' '||coalesce(r.codigo,'-')||' '||coalesce(o.codigo_publico,'-') FROM identidad.usuario u
    LEFT JOIN identidad.asignacion_rol a ON a.usuario_id=u.id LEFT JOIN identidad.rol r ON r.id=a.rol_id
    LEFT JOIN identidad.usuario o ON o.id=a.otorgada_por WHERE u.correo='${correo}'`)
  ver('la cuenta interna queda en la base', fila !== '', `estado/rol/otorgante: ${fila.replace(/\n/g, ' ; ')}`)
  await page.getByText(`Sintetica ${n}`).first().waitFor()
  ver('se ve en el listado', true)
  await captura(page, `alta-${cargo}`)
}

/** Asigna un segundo cargo, desde su ficha, a la ultima cuenta interna sintetica dada de alta. */
async function asignar({ page }, cargo) {
  const [id, nombre] = sql(`SELECT u.id||'|'||u.apellidos FROM identidad.usuario u WHERE u.correo LIKE 'interno.%@ejemplo.invalid'
    AND u.estado='ACTIVO' ORDER BY u.fecha_registro DESC LIMIT 1`).split('|')
  await ir(page, `/sistemas/usuarios-internos/${id}`)
  await page.getByRole('button', { name: 'Asignar rol' }).click()
  const d = page.getByRole('dialog')
  await d.getByLabel('Rol', { exact: true }).selectOption({ label: 'Jefatura de soporte (SOPORTE)' })
  await firmar(page, d, cargo, 'Asignar rol', 'Cargo sintetico asignado en el recorrido')
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const fila = sql(`SELECT string_agg(r.codigo, ',' ORDER BY r.codigo) FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id=a.rol_id
    WHERE a.usuario_id='${id}' AND a.revocada_en IS NULL`)
  ver(`${nombre} queda con el segundo cargo en la base`, fila.includes('SUPPORT_MANAGER'), fila)
  await captura(page, `asignar-${cargo}`)
}

async function incidente({ page }, cargo) {
  await ir(page, '/sistemas/incidentes')
  await page.getByRole('button', { name: /Declarar/ }).first().click()
  const d = page.getByRole('dialog')
  const titulo = `Prueba sintetica de recorrido ${sufijo()}`
  await d.getByLabel('Título').fill(titulo)
  await d.getByRole('radio', { name: /SEV-3/ }).check()
  await d.getByLabel('Sistema afectado').fill('entregas')
  await d.getByLabel('Descripción').fill('Incidente sintetico declarado desde la pantalla en la pila desechable.')
  await d.getByRole('button', { name: 'Declarar incidente' }).click()
  await d.waitFor({ state: 'hidden' })
  await page.getByText(titulo).first().waitFor()
  const fila = sql(`SELECT table_schema||'.'||table_name FROM information_schema.tables WHERE table_name='incidente_operativo'`)
  const estado = sql(`SELECT severidad||' '||estado||' '||sistema_afectado FROM ${fila} WHERE titulo='${titulo}'`)
  ver('el incidente queda en la base', estado.startsWith('SEV3'), estado)
  await captura(page, `incidente-${cargo}`)
}

async function ficha({ page }, cargo) {
  await ir(page, '/tablero/catalogo-de-datos/identidad/rol/ficha')
  const responsable = `Gobierno de datos ${sufijo()}`
  await page.getByRole('textbox', { name: /Responsable/ }).fill(responsable)
  await page.getByRole('button', { name: /Guardar/ }).click()
  const d = page.getByRole('dialog')
  await d.getByRole('button', { name: /Guardar/ }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const t = sql(`SELECT table_schema||'.'||table_name FROM information_schema.columns WHERE column_name='responsable' AND table_name ILIKE '%ficha%' LIMIT 1`)
  const n = t && sql(`SELECT count(*) FROM ${t} WHERE responsable='${responsable}'`)
  ver('la ficha queda en la base', Number(n) === 1, `${t}: ${n}`)
  await captura(page, `ficha-${cargo}`)
}

correr({ SUPER_ADMIN: asignar, INTERNAL_IDENTITY_ADMIN: alta, SYSTEMS_ADMIN: incidente, DATA_GOVERNANCE_MANAGER: ficha })
