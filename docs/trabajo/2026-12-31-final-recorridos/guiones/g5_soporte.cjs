/** G5 · soporte y operaciones. Uso: node g5_soporte.cjs <CARGO...> */
const { correr, ver, sql, plano, captura, ir } = require('./comun_pantalla.cjs')
const principal = (page) => page.locator('main').last()
const n = () => Date.now() % 100000

/** Toma el ticket sin tomar de arriba y le contesta a la persona. */
async function ticket({ page }, cargo) {
  await ir(page, '/soporte/tickets')
  await page.getByRole('link', { name: /Consulta sintetica/ }).first().click()
  await page.waitForURL(/\/soporte\/tickets\/.+/)
  const id = page.url().split('/').pop()
  await page.getByRole('button', { name: 'Tomar ticket' }).click()
  await page.getByRole('textbox', { name: 'Tu respuesta a la persona' }).fill(`Respuesta sintetica del recorrido ${cargo}.`)
  await page.getByRole('button', { name: 'Enviar a la persona' }).click()
  await principal(page).getByText(`Respuesta sintetica del recorrido ${cargo}.`).first().waitFor()
  await page.waitForLoadState('networkidle')
  const tabla = sql(`SELECT table_schema||'.'||table_name FROM information_schema.tables WHERE table_name='ticket_atencion' LIMIT 1`)
  const estado = sql(`SELECT codigo||' '||estado FROM ${tabla} WHERE id='${id}'`)
  ver('el ticket queda tomado y respondido en la base', /EN_ATENCION|ESPERANDO/.test(estado), estado)
  await captura(page, `ticket-${cargo}`)
}

/** Crea una respuesta del equipo y despues le guarda un cambio. */
async function respuesta({ page }, cargo) {
  const titulo = `Saludo sintetico ${n()}`
  await ir(page, '/soporte/respuestas')
  await page.getByRole('button', { name: /Nueva|Crear/ }).first().click()
  let d = page.getByRole('dialog')
  await d.getByRole('textbox', { name: /Título|Nombre/ }).fill(titulo)
  await d.getByRole('textbox', { name: /Texto|Respuesta|Mensaje/ }).fill('Hola, gracias por escribirnos. Texto sintetico.')
  await d.getByRole('button', { name: /Guardar/ }).click()
  await d.waitFor({ state: 'hidden' })
  await page.getByText(titulo).first().waitFor()
  await page.getByRole('button', { name: new RegExp(`(Cambiar|Editar).*${titulo}`) }).click()
  d = page.getByRole('dialog')
  await d.getByRole('textbox', { name: /Texto|Respuesta|Mensaje/ }).fill('Hola, gracias por escribirnos. Texto sintetico CAMBIADO.')
  await d.getByRole('button', { name: /Guardar/ }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const tabla = sql(`SELECT table_schema||'.'||table_name FROM information_schema.columns WHERE table_name ILIKE '%respuesta%' AND column_name='titulo' AND table_schema='conversaciones' LIMIT 1`)
  const fila = sql(`SELECT to_jsonb(t)::text FROM ${tabla} t WHERE titulo='${titulo}'`)
  ver('el cambio queda en la base', fila.includes('CAMBIADO'), tabla)
  await captura(page, `respuesta-${cargo}`)
}

/** Toma la tarea de un reclamo recien ingresado y lo responde. */
async function reclamo({ page }, cargo) {
  const codigo = sql(`SELECT codigo FROM cumplimiento.reclamo_cliente WHERE codigo<>'REC-DEMO-0001' AND estado='INGRESADO' ORDER BY codigo LIMIT 1`)
  await ir(page, '/operacion/reclamos')
  await page.getByRole('button', { name: `Responder el reclamo ${codigo}` }).click()
  const d = page.getByRole('dialog')
  await d.getByRole('radio').first().check()
  await d.locator('#respuesta-reclamo').fill('Respuesta sintetica: revisamos el caso de ejemplo y te contamos el resultado en este mensaje.')
  await d.getByRole('button', { name: new RegExp(codigo) }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const estado = sql(`SELECT estado FROM cumplimiento.reclamo_cliente WHERE codigo='${codigo}'`)
  ver(`${codigo} queda respondido en la base`, /RESPONDIDO|CERRADO/.test(estado), estado)
  await captura(page, `reclamo-${cargo}`)
}

/** Resuelve la solicitud de ingreso que el organizador dejo vencer. */
async function admision({ page }, cargo) {
  const id = sql(`SELECT id FROM grupos.solicitud_ingreso WHERE mensaje='Solicitud sintetica del recorrido' AND estado='PENDIENTE' LIMIT 1`)
  await ir(page, '/operacion/solicitudes-escaladas')
  await page.getByRole('link', { name: new RegExp(`Abrir solicitud ${id}`) }).click()
  await page.waitForURL(/\/admisiones\/.+/)
  await page.getByRole('radio', { name: /Rechaz/ }).check()
  await page.getByRole('textbox', { name: /otivo/ }).fill('Decision sintetica del recorrido: el grupo de ejemplo no admite mas cupos.')
  await page.locator('main form button[type="submit"]').last().click()
  const d = page.getByRole('dialog')
  if (await d.isVisible().catch(() => false)) await d.getByRole('button').last().click()
  await page.waitForLoadState('networkidle')
  await principal(page).getByText(/rechazad|confirmad|registrad/i).first().waitFor()
  const estado = sql(`SELECT estado||' revisada='||(revisada_por IS NOT NULL) FROM grupos.solicitud_ingreso WHERE id='${id}'`)
  ver('la solicitud queda resuelta en la base', /RECHAZADA/.test(estado), estado)
  await captura(page, `admision-${cargo}`)
}

correr({ SOPORTE: ticket, SUPPORT_AGENT: ticket, SUPPORT_MANAGER: respuesta, PUNTO_RECLAMO: reclamo, OPERATIONS_ANALYST: reclamo, OPERATIONS_MANAGER: admision })
