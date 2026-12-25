// Paso 2 por la UI real: la persona del paso 1 se habilita como organizadora y crea el grupo.
const { abrir, ingresar, escribir } = require('./arnes');
const fs = require('fs'); const sec = JSON.parse(fs.readFileSync('sec/persona.json'));
const CAP = process.env.CAP, HASTA = +(process.env.HASTA || 99);
const snap = async (p, n) => { await p.waitForTimeout(800); await p.screenshot({ path: `${CAP}/h1x-paso2-${n}-390-light.png` }); };
const dump = async (p) => console.log(await p.locator('body').ariaSnapshot());
(async () => {
  const { b, p, consola } = await abrir({ log: process.env.LOG });
  const clic = async (n, o = {}) => { const l = p.getByRole('button', { name: n, exact: !(n instanceof RegExp) }); if (await l.count() && await l.last().isEnabled()) { await l.last().click(); await p.waitForTimeout(1500); return true; } return false; };
  try {
    if (process.env.ADAPTADOR_GRUPOS_2 === '1') {
      // DOBLE DECLARADO (regla 65): adaptador de contrato grupos 2.0.0 -> 1.0.0. En 2.0.0 `modalidadTurnos` es opcional y el
      // servidor lo IGNORA; el servidor integrado (1.0.0, EJEC-11 sin integrar) lo exige. Solo se agrega ese campo; el resto
      // del pedido y toda la respuesta son del servidor real.
      await p.route('**/api/v1/grupos', async (route) => {
        const r = route.request();
        if (r.method() !== 'POST') return route.continue();
        const cuerpo = JSON.parse(r.postData() || '{}');
        if (!('modalidadTurnos' in cuerpo)) { cuerpo.modalidadTurnos = 'SORTEO_ALEATORIO'; console.log('ADAPTADOR: agrego modalidadTurnos (ignorado en 2.0.0)'); }
        return route.continue({ postData: JSON.stringify(cuerpo) });
      });
    }
    await ingresar(p, sec.cel, sec.clave);
    await clic('Dejar el tutorial');
    await clic('Crear un grupo'); await p.waitForTimeout(1500);
    await snap(p, '01-crear'); if (HASTA <= 1) { await dump(p); return; }
    if (await p.getByRole('checkbox', { name: 'Leí el contrato de organizador y lo acepto' }).count()) {
      await p.getByRole('checkbox', { name: 'Leí el contrato de organizador y lo acepto' }).click(); await p.waitForTimeout(400);
      await clic('Aceptar y organizar'); await p.waitForTimeout(3000);
    }
    await snap(p, '02-formulario'); if (HASTA <= 2) { await dump(p); return; }
    await escribir(p, 'Nombre del grupo', sec.grupo);
    await escribir(p, 'Monto de cada aporte', '100');
    await clic('Semanal, 52 turnos al año');
    await clic(/^Cuántas personas/);
    { const bq = p.getByRole('textbox', { name: /Buscar en cuántas personas/ }); await bq.focus(); await p.keyboard.type('4', { delay: 80 }); await p.waitForTimeout(700); }
    // Las cajas de semántica de esta hoja quedan desfasadas tras filtrar (4 personas: semántica y=505, dibujo y≈193):
    // se toca donde se DIBUJA la primera opción filtrada, comprobado con la captura del arnés.
    await p.mouse.click(120, 193); await p.waitForTimeout(1500);
    await p.waitForTimeout(1200);
    await snap(p, '03-formulario-lleno'); if (HASTA <= 3) { await dump(p); return; }
    await clic('Crear grupo');
    for (let k = 0; k < 30; k++) { if (!(await p.getByRole('button', { name: 'Crear grupo', exact: true }).count())) break; await p.waitForTimeout(1000); }
    await p.waitForTimeout(3000);
    await snap(p, '04-grupo-creado'); if (HASTA <= 4) { await dump(p); return; }
  } finally { console.log('CONSOLA', JSON.stringify(consola.filter(c => !/GL Driver/.test(c)))); await b.close(); }
})();
