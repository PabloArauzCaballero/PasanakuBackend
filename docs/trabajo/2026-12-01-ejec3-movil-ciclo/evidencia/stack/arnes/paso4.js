// Paso 4 por la UI real: la organizadora inicia el grupo (>= 75 %) y cada integrante acepta el reglamento N+1 si la app lo pide.
// FASE=org | firma (QUIEN=<celular>). Sin dobles.
const { abrir, ingresar } = require('./arnes');
const fs = require('fs'); const sec = JSON.parse(fs.readFileSync('sec/persona.json'));
const CAP = process.env.CAP, FASE = process.env.FASE, QUIEN = process.env.QUIEN || sec.cel;
const snap = async (p, n) => { await p.waitForTimeout(800); await p.screenshot({ path: `${CAP}/h1x-paso4-${n}-390-light.png` }); };
const dump = async (p) => console.log(await p.locator('body').ariaSnapshot());
(async () => {
  const { b, p, consola } = await abrir({ log: process.env.LOG });
  const clic = async (n) => { const l = p.getByRole('button', { name: n, exact: !(n instanceof RegExp) }); if (await l.count() && await l.last().isEnabled()) { await l.last().click(); await p.waitForTimeout(1500); return true; } return false; };
  const alGrupo = async () => { await clic('Dejar el tutorial'); await clic('Grupos'); await p.waitForTimeout(1500); await clic(new RegExp('Grupo ' + sec.grupo)); await p.waitForTimeout(2500); };
  try {
    await ingresar(p, QUIEN, sec.clave); await alGrupo();
    if (FASE === 'org') {
      await snap(p, '01-detalle-org'); dump(p);
      const ok = await clic('Iniciar el grupo');
      console.log('BOTON Iniciar el grupo:', ok); await p.waitForTimeout(1000);
      await snap(p, '02-confirmar'); await dump(p);
      console.log('CONFIRMAR:', await clic('Sí, iniciar')); await p.waitForTimeout(4000);
      await snap(p, '03-iniciado'); await dump(p);
    }
    const n = QUIEN.slice(-2);
    if (await clic('Leer y firmar la versión nueva')) {
      await p.waitForTimeout(1500); await snap(p, `04-reglamento-n1-${n}`);
      const c = p.getByRole('checkbox', { name: /acepto/i }); if (await c.count()) await c.first().click();
      await p.waitForTimeout(400); await clic(/^(Firmar|Aceptar)/); await p.waitForTimeout(3000);
    }
    await snap(p, `05-estado-${FASE}-${n}`); await dump(p);
  } finally { console.log('CONSOLA', JSON.stringify(consola.filter(c => !/GL Driver/.test(c)))); await b.close(); }
})();
