const { abrir, ingresar } = require('./arnes');
const fs = require('fs'); const sec = JSON.parse(fs.readFileSync('sec/persona.json'));
const CAP = process.env.CAP;
(async () => {
  const { b, p, consola } = await abrir({ log: process.env.LOG });
  try {
    await ingresar(p, sec.cel, sec.clave);
    await p.screenshot({ path: `${CAP}/h1x-paso1-17-ingreso-inicio-390-light.png` });
    console.log(await p.locator('body').ariaSnapshot());
  } finally { console.log('CONSOLA', JSON.stringify(consola.filter(c => !/GL Driver/.test(c)))); await b.close(); }
})();
