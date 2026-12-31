/** G2 · participantes y bloqueos. Uso: node g2b_participantes.cjs <CARGO...> */
const { correr, ver, sql, plano, captura, firmar, ir } = require('./comun_pantalla.cjs')
const PERSONA = process.env.PERSONA || 'USR000001'
const PORQUE = 'Revision sintetica del recorrido por cargo, caso de ejemplo 1'
const idDe = (codigo) => sql(`SELECT id FROM identidad.usuario WHERE codigo_publico='${codigo}'`)

/** Busca por codigo, con justificacion, y abre la ficha (deja rastro de lectura). */
async function abrirFicha(page) {
  await ir(page, '/cumplimiento/participantes')
  await page.getByLabel('Código público').fill(PERSONA)
  await page.getByLabel(/Por qué consultas/).fill(PORQUE)
  await page.getByRole('button', { name: 'Buscar', exact: true }).click()
  await page.getByRole('link', { name: `Abrir ficha ${PERSONA}` }).or(page.getByRole('button', { name: `Abrir ficha ${PERSONA}` })).click()
  await page.waitForURL(/\/cumplimiento\/participantes\/.+/)
  const motivo = page.getByLabel(/Por qué|Justificación/).first()
  await motivo.waitFor()
  await motivo.fill(PORQUE)
  await page.getByRole('button', { name: 'Abrir ficha' }).click()
  await page.getByRole('heading', { name: /Cuenta/ }).first().waitFor()
  await page.waitForLoadState('networkidle')
}

async function ficha({ page }, cargo) {
  const contar = () => Number(sql(`SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_afectado_id='${idDe(PERSONA)}'`))
  const antes = contar()
  await abrirFicha(page)
  ver('la ficha se abre en pantalla', (await plano(page.locator('main').last())).includes(PERSONA))
  ver('la lectura queda registrada en la base', contar() > antes, `${antes} -> ${contar()}`)
  await captura(page, `ficha-persona-${cargo}`)
}

async function proponer({ page }, cargo) {
  await abrirFicha(page)
  await page.getByRole('button', { name: 'Proponer medida' }).click()
  const d = page.getByRole('dialog')
  await d.getByRole('radio', { name: 'Fraude con evidencia' }).check()
  await d.getByRole('radio', { name: 'Suspensión temporal' }).check()
  await d.getByRole('textbox', { name: /Motivo/ }).fill('Medida sintetica del recorrido: se observa un patron de ejemplo que hay que revisar.')
  await d.getByRole('textbox', { name: /[Ee]videncia/ }).fill('expediente sintetico de ejemplo 1')
  await d.getByRole('radio', { name: 'Ninguna' }).check()
  await d.getByRole('textbox', { name: /Hechos para la persona/ }).fill('En este ejemplo sintetico vimos un movimiento repetido que queremos que nos expliques.')
  await d.getByRole('button', { name: 'Proponer', exact: true }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const fila = sql(`SELECT table_schema||'.'||table_name FROM information_schema.columns WHERE table_name ILIKE '%medida%cuenta%' AND column_name='usuario_id' LIMIT 1`)
  const estado = sql(`SELECT causal||' '||medida||' '||estado FROM ${fila} WHERE usuario_id='${idDe(PERSONA)}'`)
  ver('la propuesta queda en la base', estado.includes('FRAUDE'), `${fila}: ${estado}`)
  await captura(page, `medida-propuesta-${cargo}`)
}

/** Seguridad aprueba el texto de hechos que la persona va a leer (cuatro ojos sobre la propuesta). */
async function aprobarHechos({ page }, cargo) {
  await abrirFicha(page)
  await page.getByRole('button', { name: 'Textos y aviso' }).first().click()
  await page.getByRole('button', { name: /Aprobar/ }).click()
  const d = page.getByRole('dialog')
  await d.getByRole('button', { name: /Aprobar/ }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const aprobado = page.locator('main').last().getByText(/Aprobad/i).first()
  await aprobado.waitFor()
  ver('el texto queda aprobado en pantalla', true)
  const t = sql(`SELECT table_schema||'.'||table_name FROM information_schema.tables WHERE table_name ILIKE '%texto%medida%' OR table_name ILIKE '%medida%texto%' LIMIT 1`)
  const n = t && sql(`SELECT count(*) FROM ${t} x WHERE to_jsonb(x)::text ILIKE '%APROBADO%'`)
  ver('y en la base', Number(n) >= 1, `${t}: ${n}`)
  await captura(page, `hechos-aprobados-${cargo}`)
}

async function levantar({ page }, cargo) {
  const oficio = sql(`SELECT numero_oficio FROM nucleo_financiero.bloqueo_saldo WHERE numero_oficio LIKE 'SINT-%' AND estado='VIGENTE' LIMIT 1`)
  await ir(page, '/cumplimiento/bloqueos')
  await page.getByRole('button', { name: /Levantar/ }).first().click()
  const d = page.getByRole('dialog')
  await d.getByRole('button', { name: 'Levantar el bloqueo' }).click()
  await d.waitFor({ state: 'hidden' })
  await page.waitForLoadState('networkidle')
  const estado = sql(`SELECT estado FROM nucleo_financiero.bloqueo_saldo WHERE numero_oficio='${oficio}'`)
  ver('el bloqueo queda levantado en la base', estado === 'LEVANTADO', `${oficio}: ${estado}`)
  await captura(page, `bloqueo-levantado-${cargo}`)
}

correr({ RISK_ANALYST: ficha, FRAUD_ANALYST: proponer, RESPONSABLE_SEGURIDAD: aprobarHechos, SUPERVISOR_CUMPLIMIENTO: levantar })
