// AportaYa (ADR-100): la pasarela no arranca con el panel abierto ni con un secreto que se inventa sola.
const exigidos = { ADMIN_PASSWORD: 16, JWT_SECRET: 32 };
const faltan = Object.entries(exigidos)
  .filter(([nombre, largo]) => (process.env[nombre] ?? '').length < largo)
  .map(([nombre, largo]) => `${nombre} (al menos ${largo} caracteres)`);
if (faltan.length > 0) {
  console.error(`No arranca: falta ${faltan.join(' y ')}.`);
  process.exit(1);
}
await import('./src/index.js');
