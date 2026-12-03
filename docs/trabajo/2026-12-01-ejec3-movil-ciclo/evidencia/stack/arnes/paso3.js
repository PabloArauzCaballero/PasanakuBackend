// Paso 3 por la UI real: la organizadora comparte el enlace, dos participantes sembradas lo abren (/g/:codigo) y piden
// unirse, la organizadora acepta y cada una firma el reglamento. FASE por variable: org-enlace | part | org-aceptar | firma
const { abrir, ingresar, escribir, semantica } = require('./arnes');
// Para leer el código del enlace sin pasar por el log enmascarado.
const fs = require('fs'); const sec = JSON.parse(fs.readFileSync('sec/persona.json'));
const CAP = process.env.CAP, FASE = process.env.FASE, QUIEN = process.env.QUIEN || '';
const snap = async (p, n) => { await p.waitForTimeout(800); await p.screenshot({ path: `${CAP}/h1x-paso3-${n}-390-light.png` }); };
const dump = async (p) => console.log(await p.locator('body').ariaSnapshot());
(async () => {
  const { b, p, consola } = await abrir({ log: process.env.LOG });
  const clic = async (n) => { const l = p.getByRole('button', { name: n, exact: !(n instanceof RegExp) }); if (await l.count() && await l.last().isEnabled()) { await l.last().click(); await p.waitForTimeout(1500); return true; } return false; };
  p.on('response', async r => { if (/enlace-del-grupo$/.test(r.url()) && r.request().method() === 'POST') { try { const j = await r.json(); if (j.codigo) fs.writeFileSync('sec/codigo-grupo.txt', j.codigo); } catch {} } });
  try {
    if (FASE === 'org-enlace') {
      await ingresar(p, sec.cel, sec.clave); await clic('Dejar el tutorial');
      await clic('Grupos'); await p.waitForTimeout(1500);
      await snap(p, '01-mis-grupos');
      await clic(new RegExp('^Grupo ' + sec.grupo)); await p.waitForTimeout(2000);
      await snap(p, '02-detalle-org');
      await clic('Leer y firmar el reglamento'); await p.waitForTimeout(1500);
      await snap(p, '03-reglamento-org');
      await p.getByRole('checkbox', { name: 'Leí y acepto este reglamento' }).click(); await p.waitForTimeout(400);
      await clic('Firmar el reglamento'); await p.waitForTimeout(2500);
      await snap(p, '04-org-firmo');
      await clic('Invitar a alguien a mi grupo'); await p.waitForTimeout(2500);
      await snap(p, '05-invitar'); await dump(p);
    }
    if (FASE === 'org-aceptar') {
      await ingresar(p, sec.cel, sec.clave); await clic('Dejar el tutorial');
      await clic('Grupos'); await p.waitForTimeout(1500);
      await clic(new RegExp('^Grupo ' + sec.grupo)); await p.waitForTimeout(2000);
      await clic('Ver quién pidió unirse'); await p.waitForTimeout(2000);
      await snap(p, '08-solicitudes');
      for (let i = 0; i < 2; i++) { const a = p.getByRole('button', { name: 'Aceptar', exact: true }); if (!(await a.count())) break; await a.first().click(); await p.waitForTimeout(2500); await clic('Aceptar'); await p.waitForTimeout(1500); }
      await snap(p, '09-aceptadas'); await dump(p);
    }
    if (FASE === 'firma') {
      const clave = fs.readFileSync('/tmp/ciclo_central/secretos/clave_dev', 'utf8').trim();
      await ingresar(p, QUIEN, clave); await clic('Dejar el tutorial');
      await clic('Grupos'); await p.waitForTimeout(1500);
      await clic(new RegExp('^Grupo ' + sec.grupo)); await p.waitForTimeout(2500);
      await clic('Leer y firmar el reglamento'); await p.waitForTimeout(1500);
      await p.getByRole('checkbox', { name: 'Leí y acepto este reglamento' }).click(); await p.waitForTimeout(400);
      await clic('Firmar el reglamento'); await p.waitForTimeout(2500);
      await snap(p, '10-firmo-' + QUIEN.slice(-1)); await dump(p);
    }
    if (FASE === 'part') {
      const clave = fs.readFileSync('/tmp/ciclo_central/secretos/clave_dev', 'utf8').trim();
      const codigo = fs.readFileSync('sec/codigo-grupo.txt', 'utf8').trim();
      await ingresar(p, QUIEN, clave); await clic('Dejar el tutorial');
      await p.goto('http://localhost:4200/#/g/' + encodeURIComponent(codigo)); await semantica(p); await p.waitForTimeout(3000);
      await snap(p, '06-enlace-' + QUIEN.slice(-1));
      await clic('Pedir unirme'); await p.waitForTimeout(2500);
      await snap(p, '07-pedido-' + QUIEN.slice(-1)); await dump(p);
    }
  } finally { console.log('CONSOLA', JSON.stringify(consola.filter(c => !/GL Driver/.test(c)))); await b.close(); }
})();
