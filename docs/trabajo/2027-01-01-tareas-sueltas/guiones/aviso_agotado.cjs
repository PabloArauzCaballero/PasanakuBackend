/** e13 H3.S1.M3 · la campana del backoffice contra el servicio real. Uso: node aviso_agotado.cjs <antes|alta|despues> */
const comun = require('../../2026-12-31-final-recorridos/guiones/comun_pantalla.cjs')
const { sql, firmar, ir, sesion } = comun
const ver = (...dato) => {
  if (!comun.ver(...dato)) process.exitCode = 1
}
const { chromium } = require('playwright')
const TITULO = /aviso de seguridad sin salir/
const foto = (page, nombre) => page.screenshot({ path: `${process.env.CAPTURAS}/${nombre}.png` })

async function campana(page) {
  await page.getByRole('button', { name: /^Avisos del sistema/ }).click()
  const panel = page.getByRole('region', { name: 'Avisos del sistema' })
  await panel.getByRole('status').waitFor({ state: 'detached' })
  await page.waitForLoadState('networkidle')
  return panel
}

const pasos = {
  async antes(navegador) {
    const { page } = await sesion(navegador, 'SYSTEMS_ADMIN')
    const panel = await campana(page)
    ver('antes de la falla la campana no tiene la alarma', (await panel.getByText(TITULO).count()) === 0)
    await foto(page, 'antes-escritorio')
  },
  async alta(navegador) {
    const { page } = await sesion(navegador, 'INTERNAL_IDENTITY_ADMIN')
    await ir(page, '/sistemas/usuarios-internos')
    await page.getByRole('button', { name: 'Nuevo usuario interno' }).click()
    const d = page.getByRole('dialog')
    const n = String(Date.now() % 100000000).padStart(8, '0')
    await d.getByLabel('Nombres').fill('Persona')
    await d.getByLabel('Apellidos').fill(`Sintetica ${n}`)
    await d.getByLabel('Correo institucional').fill(`interno.${n}@ejemplo.invalid`)
    await d.getByLabel('Teléfono móvil').fill(`+5917${n.slice(0, 7)}`)
    await d.getByLabel('Fecha de nacimiento').fill('1990-01-01')
    await d.getByLabel('Departamento').selectOption({ index: 1 })
    await d.getByLabel('Cargo').fill('Analista de prueba')
    await d.getByLabel('Rol inicial').selectOption({ label: 'Soporte y atención al cliente (SOPORTE)' })
    await firmar(page, d, 'INTERNAL_IDENTITY_ADMIN', 'Crear usuario', 'Alta sintetica para disparar el aviso de acceso')
    await d.waitFor({ state: 'hidden' })
    ver('el alta desde la pantalla queda hecha', sql(`SELECT count(*) FROM identidad.usuario WHERE correo='interno.${n}@ejemplo.invalid'`) === '1')
    const panel = await campana(page)
    ver('quien no es de Sistemas no recibe la alarma', (await panel.getByText(TITULO).count()) === 0)
  },
  async despues(navegador) {
    for (const [ancho, nombre] of [[1280, 'escritorio'], [834, 'tablet'], [390, 'movil']]) {
      const { page, malas, consola } = await sesion(navegador, 'SYSTEMS_ADMIN', ancho)
      const panel = await campana(page)
      const aviso = panel.getByRole('listitem').filter({ hasText: TITULO })
      ver(`${nombre}: la alarma del aviso agotado se ve en la campana`, (await aviso.count()) === 1)
      console.log(`      texto en pantalla: ${(await aviso.innerText()).replace(/\s+/g, ' ')}`)
      await aviso.scrollIntoViewIfNeeded()
      await foto(page, `despues-${nombre}`)
      await page.emulateMedia({ colorScheme: 'dark' })
      await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
      // El cambio de tema tiene transiciones: se espera a que terminen antes de capturar.
      await page.waitForFunction(() => document.getAnimations().every((a) => a.playState !== 'running'))
      await foto(page, `despues-${nombre}-oscuro`)
      if (ancho === 1280) {
        await aviso.getByRole('button', { name: 'Ver detalle' }).click()
        await page.waitForURL('**/sistemas/proveedores')
        await page.waitForLoadState('networkidle')
        ver('«Ver detalle» lleva a Sistemas › Proveedores', true)
      }
      console.log(`      respuestas con error: ${malas.join(' | ') || 'ninguna'} · consola: ${consola.length}`)
    }
  },
}

;(async () => {
  const navegador = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  const antes = []
  await pasos[process.argv[2]](navegador).catch((e) => antes.push(e))
  await navegador.close()
  if (antes.length) throw antes[0]
})()
