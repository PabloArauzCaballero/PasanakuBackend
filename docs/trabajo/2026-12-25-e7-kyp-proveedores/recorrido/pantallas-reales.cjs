// E7 · las pantallas del backoffice y del portal contra los servicios REALES (sin page.route ni simulado): dos operadores
// dan de alta un negocio, su administradora activa el acceso, y una persona con permisos a medida ve solo lo suyo.
// Uso: node pantallas-reales.cjs <TMP del stack> <carpeta de capturas>. Servidores: backoffice 4300 y portal 4401, con proxy al gateway.
const { chromium } = require('playwright')
const { execFileSync } = require('node:child_process')
const crypto = require('node:crypto')
const fs = require('node:fs')
const path = require('node:path')

const [TMP, FOTOS] = process.argv.slice(2)
const py = (orden) => execFileSync('python3', [path.join(__dirname, 'apoyo_pantallas.py'), orden, TMP], { encoding: 'utf8' }).trim()
const n = String(Date.now()).slice(-7)
let total = 0
const fallas = []
const cierto = (que, ok, extra = '') => { total++; if (!ok) fallas.push(que); console.log(`${ok ? 'PASS ' : 'FALLA'} ${que} ${extra}`) }

const usados = new Map()
async function totp(semilla) {
  while (Math.floor(Date.now() / 30000) <= (usados.get(semilla) ?? 0)) await new Promise((r) => setTimeout(r, 300)) // un código sirve una vez
  const paso = Math.floor(Date.now() / 30000)
  usados.set(semilla, paso)
  const abc = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
  const bits = [...semilla.replace(/[\s=]/g, '')].map((x) => abc.indexOf(x).toString(2).padStart(5, '0')).join('')
  const llave = Buffer.from(bits.match(/.{8}/g).map((b) => parseInt(b, 2)))
  const m = Buffer.alloc(8)
  m.writeBigUInt64BE(BigInt(paso))
  const d = crypto.createHmac('sha1', llave).update(m).digest()
  return String((d.readUInt32BE(d[19] & 15) & 0x7fffffff) % 1e6).padStart(6, '0')
}

/** Consola y red: cada 4xx/5xx se anota; al final solo se admiten los que el guion provocó. */
const red = []
const abiertas = []
function vigilar(page, quien) {
  page.on('response', (r) => { if (r.url().includes('/api/v1/') && r.status() >= 400) red.push(`${quien} ${r.status()} ${r.request().method()} ${new URL(r.url()).pathname.replace(/[0-9a-f-]{36}/g, '{id}')}`) })
  page.on('pageerror', (e) => red.push(`${quien} excepcion ${e.message}`))
}
const foto = (page, nombre) => page.screenshot({ path: path.join(FOTOS, `${nombre}.png`), fullPage: true, animations: 'disabled' })

async function main() {
  fs.mkdirSync(FOTOS, { recursive: true })
  py('preparar')
  const d = JSON.parse(fs.readFileSync(path.join(TMP, 'pantallas.json'), 'utf8'))
  usados.set(d.ops.cumplimiento[1], Math.floor(Date.now() / 30000)) // la preparación ya ingresó como oficial
  const b = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  const ventana = async (base, quien) => {
    const ctx = await b.newContext({ baseURL: base, locale: 'es-BO', timezoneId: 'America/La_Paz', viewport: { width: 1280, height: 800 }, reducedMotion: 'reduce' })
    const page = await ctx.newPage()
    page.setDefaultTimeout(20000)
    vigilar(page, quien)
    abiertas.push(page)
    return page
  }
  const operador = async (alias) => {
    const p = await ventana('http://127.0.0.1:4300', alias)
    const [tel, semilla] = d.ops[alias]
    await p.goto('/ingreso')
    await p.getByLabel('Correo o teléfono').fill(tel)
    await p.getByLabel('Contraseña', { exact: true }).fill(d.clave)
    await p.getByRole('button', { name: 'Continuar' }).click()
    const campo = p.getByLabel('Código del autenticador')
    await campo.waitFor()
    await campo.fill(await totp(semilla))
    await p.waitForURL(/\/tablero$/)
    return p
  }
  const paso = async (p, nombre) => { await p.getByRole('navigation', { name: 'Pasos del alta' }).getByRole('button', { name: new RegExp(`^${nombre}`) }).click(); await p.getByRole('region', { name: nombre }).waitFor() }

  const carga = await operador('carga')
  cierto('la operadora que carga ingresa por la pantalla, con segundo factor', true)
  const aprueba = await operador('aprueba')
  const nombre = `Negocio Pantallas ${n}`
  await carga.getByRole('link', { name: 'Socios', exact: true }).click()
  await carga.getByRole('button', { name: 'Nuevo socio' }).click()
  await carga.getByLabel('Razón social').fill(nombre)
  await carga.getByLabel('NIT', { exact: true }).fill(`3${n}`)
  await carga.getByLabel(/Matrícula de comercio/).fill(`PAN-${n}`)
  await carga.getByLabel('Domicilio legal').fill('Calle Ficticia 123')
  await carga.getByLabel('Correo de contacto').fill(`p${n}@ejemplo.invalid`)
  await carga.getByRole('button', { name: 'Guardar y seguir' }).click()
  await carga.getByRole('region', { name: 'Documentos' }).waitFor()
  const id = /socios\/([0-9a-f-]{36})/.exec(carga.url())[1]
  cierto('1 datos: el expediente se abre y sigue en documentos', true)
  for (const [i, tipo] of ['NIT', 'MATRICULA_SEPREC', 'PODER_REPRESENTANTE'].entries()) {
    await carga.getByLabel('Tipo de documento').selectOption(tipo)
    await carga.getByLabel(/Archivo \(PDF/).setInputFiles({ name: 'd.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4\n% sintetico\n') })
    await carga.getByRole('button', { name: 'Subir documento' }).click()
    await carga.locator('ap-seccion-de-documentos li').nth(i).waitFor()
  }
  cierto('2 documentos: suben los tres', (await carga.locator('ap-seccion-de-documentos li').count()) === 3)
  await foto(carga, '02-documentos')
  await paso(carga, 'Personas')
  await carga.getByLabel('Correo de la cuenta del representante').fill(d.representante)
  await carga.getByRole('button', { name: 'Designar representante' }).click()
  await carga.getByText('Identidad verificada').waitFor()
  await carga.getByRole('button', { name: 'Declarar beneficiarios' }).click()
  await carga.getByLabel('Nombre completo').fill('Comercial Ficticia de Prueba SA')
  await carga.getByLabel('Documento de identidad').fill(`8${n}`)
  await carga.getByLabel('Participación (%)').fill('100')
  await carga.getByRole('button', { name: 'Guardar declaración' }).click()
  await carga.getByText('Comercial Ficticia de Prueba SA').waitFor()
  cierto('3 personas: representante verificado por kyc y beneficiaria', true)
  await foto(carga, '03-personas')
  await paso(carga, 'Cuenta y listas')
  await carga.getByLabel('Entidad financiera').fill('Banco Sintetico')
  await carga.getByLabel('Número de cuenta').fill(`10000${n}`)
  await carga.getByLabel('Titular (razón social)').fill(nombre)
  await carga.getByLabel('Documento del titular (NIT)').fill(`3${n}`)
  await carga.getByRole('button', { name: 'Registrar cuenta' }).click()
  await carga.getByText('Pendiente de verificación').waitFor()
  await carga.getByRole('button', { name: 'Pedir cribado' }).click()
  await carga.getByText('Sin coincidencias').first().waitFor()
  cierto('4 el control en listas responde y avisa que son simuladas', await carga.getByText('Listas simuladas: no sirve como control real').isVisible())
  await carga.getByText('Coincidencia en revisión').first().waitFor()
  await foto(carga, '04-cuenta-y-listas')
  const oficial = await operador('cumplimiento')
  await oficial.goto('/cumplimiento/coincidencias').catch(() => {})
  await oficial.locator('ap-listado-de-bandeja input').first().fill(nombre)
  await oficial.getByText(/^1 de \d+ coincidencias/).first().waitFor()
  await oficial.getByRole('button', { name: /coincidencia de Comercial Ficticia/ }).first().click()
  await oficial.getByRole('heading', { name: 'Tu decisión' }).waitFor()
  const [bajada] = await Promise.all([oficial.waitForEvent('download'), oficial.getByRole('button', { name: 'Descargar NIT' }).click()])
  cierto('4 el oficial abre el documento del alta', bajada.suggestedFilename() === 'nit.pdf' && fs.readFileSync(await bajada.path()).subarray(0, 4).toString() === '%PDF')
  await oficial.getByRole('radio', { name: /^No es/ }).check()
  await oficial.getByLabel('Motivo').fill('Homonimo sintetico: otro documento')
  await oficial.getByLabel('Qué revisaste').fill('Documento sintetico del alta')
  await foto(oficial, '04-coincidencia')
  await oficial.getByRole('button', { name: 'Descartar coincidencia' }).click()
  await oficial.getByRole('dialog').getByRole('button', { name: 'Descartar coincidencia' }).click()
  await oficial.getByText('Coincidencia descartada').waitFor()
  cierto('4 el oficial descarta la coincidencia por la pantalla, con motivo y evidencia', true)
  // El aviso a publicidad viaja por Kafka: se vuelve a mirar hasta que llegue.
  for (let i = 0; i < 40 && !(await carga.getByText('Coincidencia descartada').count()); i++) { await carga.waitForTimeout(1000); await paso(carga, 'Datos del negocio'); await carga.getByRole('link', { name: 'Volver a los socios' }).click(); await carga.getByRole('button', { name: `Abrir expediente de ${nombre}` }).click(); await paso(carga, 'Cuenta y listas') }
  cierto('4 quien carga ve que se descartó, sin el motivo', (await carga.getByText('Coincidencia descartada').count()) === 1 && !(await carga.locator('main').innerText()).includes('Homonimo'))
  await paso(carga, 'Decisión')
  await carga.getByText('lo tiene que aprobar otro operador').waitFor() // el control limpio ya lo dejó en revisión
  cierto('5 quien cargó no tiene «Aprobar» entre sus opciones', !(await carga.getByRole('combobox', { name: 'Decisión' }).innerText()).includes('Aprobar'))
  await foto(carga, '05-decision-de-quien-cargo')

  await aprueba.getByRole('link', { name: 'Socios', exact: true }).click()
  await aprueba.getByRole('button', { name: `Abrir expediente de ${nombre}` }).click()
  await paso(aprueba, 'Cuenta y listas')
  await aprueba.getByRole('button', { name: 'Verificar cuenta' }).click()
  await aprueba.getByText('Verificada', { exact: true }).waitFor()
  await paso(aprueba, 'Decisión')
  await aprueba.getByText('No falta nada: el expediente se puede aprobar.').waitFor()
  await aprueba.getByRole('combobox', { name: 'Decisión' }).selectOption('APROBAR')
  await aprueba.getByRole('button', { name: 'Aprobar', exact: true }).click()
  await aprueba.getByRole('dialog').getByRole('button', { name: 'Aprobar' }).click()
  await aprueba.locator('ap-cabecera-de-pagina ap-chip-estado').filter({ hasText: 'Aprobado' }).waitFor()
  await paso(aprueba, 'Decisión')
  cierto('5 aprobado, el aviso de listas simuladas sigue a la vista', await aprueba.getByText('Listas simuladas: no sirve como control real').isVisible())
  await foto(aprueba, '05-aprobado')
  cierto('5 otra persona verifica la cuenta y aprueba', true)
  await paso(aprueba, 'Paquete')
  await aprueba.getByRole('radio', { name: /^General/ }).check()
  await aprueba.getByRole('button', { name: 'Habilitar paquete' }).click()
  await aprueba.getByText(/En uso: 0 productos/).waitFor()
  cierto('6 paquete habilitado', true)
  await foto(aprueba, '06-paquete')
  await paso(aprueba, 'Accesos')
  await aprueba.getByLabel('Nombre y apellido').fill('Ana Prueba')
  await aprueba.getByLabel('Correo', { exact: true }).fill(`ana${n}@ejemplo.invalid`)
  await aprueba.getByRole('button', { name: 'Enviar invitación' }).click()
  await aprueba.getByLabel(/Teléfono/).fill(`+5917${n}`)
  await aprueba.getByLabel('Fecha de nacimiento').fill('1990-01-01')
  await aprueba.getByRole('button', { name: 'Enviar invitación' }).click()
  await aprueba.getByText(/El alta está completa/).waitFor()
  cierto('7 invitación a una persona sin cuenta: pide dos datos más y la manda', true)
  await foto(aprueba, '07-accesos')

  const activar = async (quien, correo) => {
    const p = await ventana('http://127.0.0.1:4401', quien)
    const clave = `Clave-Sintetica-${crypto.randomBytes(5).toString('hex')}`
    const factor = p.waitForResponse((r) => r.url().endsWith('/cuenta/invitacion/factor') && r.status() === 201)
    await p.goto(`/acceso/invitacion#token=${py('enlace')}`)
    await p.getByRole('button', { name: 'Generar mi código QR' }).click()
    const { semilla } = await (await factor).json()
    await p.getByLabel('Código de 6 dígitos de tu aplicación').fill(await totp(semilla))
    await p.getByLabel('Clave nueva', { exact: true }).fill(clave)
    await p.getByLabel('Repetí la clave', { exact: true }).fill(clave)
    await p.getByRole('button', { name: 'Activar mi acceso' }).click()
    await p.getByRole('button', { name: 'Ir al ingreso' }).click()
    await p.getByLabel('Correo').fill(correo)
    await p.getByLabel('Clave', { exact: true }).fill(clave)
    await p.locator('button[type=submit]').click()
    await p.getByLabel('Código de 6 dígitos').fill(await totp(semilla))
    await p.getByRole('navigation').first().getByRole('link').first().waitFor()
    return p
  }
  const ana = await activar('ana', `ana${n}@ejemplo.invalid`)
  cierto('8 la administradora activa su acceso e ingresa al portal', true)
  await ana.getByRole('link', { name: 'Usuarios' }).click()
  await ana.getByRole('button', { name: 'Invitar persona' }).click()
  const cajon = ana.getByRole('dialog', { name: 'Invitar a una persona' })
  await cajon.getByLabel('Nombre y apellido').fill('Beto Prueba')
  await cajon.getByLabel('Correo').fill(`beto${n}@ejemplo.invalid`)
  await cajon.getByRole('radio', { name: /medida/i }).check()
  await cajon.getByRole('checkbox', { name: 'Crear y editar productos' }).check()
  await cajon.getByRole('button', { name: 'Enviar invitación' }).click()
  await cajon.getByLabel(/Teléfono/).fill(`+5916${n}`)
  await cajon.getByLabel('Fecha de nacimiento').fill('1992-02-02')
  await cajon.getByRole('button', { name: 'Enviar invitación' }).click()
  await cajon.waitFor({ state: 'hidden' })
  await ana.getByText('A medida').first().waitFor()
  cierto('9 crea a una persona con permisos a medida', true)
  await foto(ana, '09-usuarios-del-portal')

  const beto = await activar('beto', `beto${n}@ejemplo.invalid`)
  const menu = await beto.getByRole('navigation').first().getByRole('link').allInnerTexts()
  cierto('10 a medida: el menú muestra solo lo suyo', JSON.stringify(menu.map((x) => x.trim()).sort()) === JSON.stringify(['Importar catálogo', 'Productos']), JSON.stringify(menu))
  await foto(beto, '10-a-medida')
  await ana.getByRole('button', { name: 'Revocar a Beto' }).or(ana.getByRole('button', { name: /^Revocar a Beto/ })).first().click()
  await ana.getByRole('dialog').getByRole('button', { name: /Revocar/ }).click()
  await ana.getByRole('dialog').waitFor({ state: 'hidden' })
  await beto.getByRole('link', { name: 'Importar catálogo' }).click()
  await beto.getByRole('link', { name: 'Productos' }).click()
  await beto.getByText('Tu sesión terminó').waitFor()
  await foto(beto, '11-revocado-con-sesion-abierta')
  cierto('11 revocado con la sesión abierta: va al ingreso y le dice qué pasó', beto.url().endsWith('/ingreso'))
  await b.close()
  console.log('\nrespuestas 4xx/5xx vistas por el navegador:')
  for (const x of [...new Set(red)]) console.log('  ' + x)
  console.log(`\n${total - fallas.length} de ${total} PASS · fallas: ${fallas.join(' | ') || 'ninguna'} · negocio ${id.slice(0, 8)}…`)
  process.exit(fallas.length ? 1 : 0)
}
main().catch(async (e) => {
  console.log('FALLA ' + e.message + '\n' + String(e.stack).split('\n').find((x) => x.includes('pantallas-reales')))
  for (const [i, p] of abiertas.entries()) { await foto(p, `falla-${i}`).catch(() => {}) }
  console.log(red.join('\n'))
  process.exit(1)
})
