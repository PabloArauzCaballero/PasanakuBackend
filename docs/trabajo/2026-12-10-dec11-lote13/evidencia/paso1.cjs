const { abrir, iniciar } = require('./base.cjs');
(async () => {
  const s = await abrir('/tmp/l13shots'); await iniciar(s.p);
  await s.p.getByText('Ya tengo cuenta').first().click({ force: true }); await s.p.waitForTimeout(2500);
  await s.foto('login'); console.log(await s.textos()); console.log(s.red, s.consola);
  await s.b.close();
})();
