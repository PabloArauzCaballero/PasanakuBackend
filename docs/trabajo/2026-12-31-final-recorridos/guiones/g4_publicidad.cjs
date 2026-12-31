/** G4 · publicidad. Uso: node g4_publicidad.cjs <CARGO...> */
const { correr, ver, sql, plano, captura, ir } = require('./comun_pantalla.cjs')

/** Da de alta como anunciante a la persona sintetica que creo un grupo (KYC aprobado). */
async function anunciante({ page }, cargo) {
  const usuario = sql(`SELECT id FROM identidad.usuario WHERE codigo_publico='USR000001'`)
  const nombre = `Anunciante sintetico ${Date.now() % 100000}`
  await ir(page, '/publicidad/anunciantes')
  await page.getByRole('button', { name: 'Dar de alta anunciante' }).click()
  const d = page.getByRole('dialog')
  await d.getByRole('combobox', { name: /Tipo de anunciante/ }).selectOption('ORGANIZADOR')
  await d.getByRole('textbox').first().fill(sql(`SELECT id FROM identidad.usuario WHERE codigo_publico='USR000004'`))
  await d.getByRole('textbox', { name: /Razón social/ }).fill(nombre)
  await d.getByRole('button', { name: 'Guardar' }).click()
  await d.getByText(/Esa persona no puede ser anunciante/).waitFor()
  ver('quien no creo un grupo: se rechaza y dice por que, sin perder lo escrito', (await d.getByRole('textbox', { name: /Razón social/ }).inputValue()) === nombre)
  await captura(page, `anunciante-rechazado-${cargo}`)
  await d.getByRole('textbox').first().fill(usuario)
  await d.getByRole('button', { name: 'Guardar' }).click()
  await d.waitFor({ state: 'hidden' })
  await page.getByText(nombre).first().waitFor()
  const fila = sql(`SELECT a.estado||' cuentas='||(SELECT count(*) FROM publicidad.cuenta_publicitaria c WHERE c.anunciante_id=a.id) FROM publicidad.anunciante a WHERE a.razon_social_facturacion='${nombre}'`)
  ver('el anunciante y su cuenta quedan en la base', /cuentas=1/.test(fila), fila)
  await captura(page, `anunciante-${cargo}`)
}

async function aprobar({ page }, cargo) {
  const [id, nombre] = sql(`SELECT id||'|'||nombre FROM publicidad.campana_publicitaria WHERE estado='EN_REVISION' LIMIT 1`).split('|')
  await ir(page, `/publicidad/campanas/${id}/aprobacion`)
  await page.getByRole('button', { name: 'Aprobar' }).first().click()
  const d = page.getByRole('dialog')
  await d.getByRole('button', { name: 'Aprobar' }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const estado = sql(`SELECT estado FROM publicidad.campana_publicitaria WHERE id='${id}'`)
  ver(`la campaña «${nombre}» deja de estar en revision`, estado !== 'EN_REVISION', estado)
  await captura(page, `campana-${cargo}`)
}

async function moderar({ page }, cargo) {
  const id = sql(`SELECT id FROM publicidad.pieza_creativa WHERE titulo='Jarra de demostración' LIMIT 1`)
  await ir(page, '/publicidad/moderacion')
  await page.getByRole('button', { name: 'Aprobar pieza Jarra de demostración' }).click()
  const d = page.getByRole('dialog')
  await d.getByRole('button', { name: 'Aprobar pieza' }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const estado = sql(`SELECT estado_moderacion FROM publicidad.pieza_creativa WHERE id='${id}'`)
  ver('la pieza queda aprobada en la base', estado === 'APROBADA', estado)
  await captura(page, `pieza-${cargo}`)
}

correr({ OPERADOR_PUBLICIDAD: anunciante, APROBADOR_PUBLICIDAD: aprobar, MODERADOR_CONTENIDO: moderar })
