import { createServer } from 'node:http';
import type { AddressInfo } from 'node:net';
import { describe, expect, it } from 'vitest';
import { CABECERAS_DE_SEGURIDAD, PLAZO_DEL_GATEWAY_MS, cabecerasParaElGateway, guardadoDe } from './seguridad-del-servidor';

describe('F1.L6.M08 · cabeceras de seguridad del SSR', () => {
  it('correcto: trae CSP con frame-ancestors none, HSTS, nosniff y Referrer-Policy', () => {
    expect(CABECERAS_DE_SEGURIDAD['Content-Security-Policy']).toContain("frame-ancestors 'none'");
    expect(CABECERAS_DE_SEGURIDAD['Content-Security-Policy']).toContain("default-src 'self'");
    expect(CABECERAS_DE_SEGURIDAD['Strict-Transport-Security']).toMatch(/max-age=\d+/);
    expect(CABECERAS_DE_SEGURIDAD['X-Content-Type-Options']).toBe('nosniff');
    expect(CABECERAS_DE_SEGURIDAD['Referrer-Policy']).toBe('strict-origin-when-cross-origin');
  });
  it('límite: la CSP no abre orígenes externos ni objetos', () => {
    const csp = CABECERAS_DE_SEGURIDAD['Content-Security-Policy'];
    expect(csp).not.toMatch(/https?:|\*/);
    expect(csp).toContain("object-src 'none'");
  });
});

describe('F1.L6.M08 · el proxy /api reenvía por lista blanca', () => {
  it('correcto: pasa las cabeceras permitidas', () => {
    const h = cabecerasParaElGateway({ accept: 'application/json', authorization: 'Bearer x', 'idempotency-key': 'k' });
    expect(h.get('accept')).toBe('application/json');
    expect(h.get('authorization')).toBe('Bearer x');
    expect(h.get('idempotency-key')).toBe('k');
  });
  it('límite: descarta host, conexión y cabeceras ajenas, y une las repetidas', () => {
    const h = cabecerasParaElGateway({ host: 'sitio', connection: 'keep-alive', 'x-forwarded-host': 'evil', 'x-interno': '1', accept: ['a', 'b'] });
    expect([...h.keys()]).toEqual(['accept']);
    expect(h.get('accept')).toBe('a, b');
  });
  it('inválido: valores indefinidos se ignoran', () => {
    expect([...cabecerasParaElGateway({ accept: undefined }).keys()]).toEqual([]);
  });
});

describe('F1.L6.M08 · un gateway colgado corta por timeout', () => {
  it('AbortSignal.timeout aborta un fetch contra un servidor que nunca responde', async () => {
    expect(PLAZO_DEL_GATEWAY_MS).toBeGreaterThan(0);
    const colgado = createServer(() => {
      /* nunca responde */
    });
    await new Promise<void>((ok) => colgado.listen(0, '127.0.0.1', ok));
    const { port } = colgado.address() as AddressInfo;
    try {
      // eslint-disable-next-line no-restricted-globals
      await expect(fetch(`http://127.0.0.1:${port}/`, { signal: AbortSignal.timeout(100) })).rejects.toMatchObject({ name: 'TimeoutError' });
    } finally {
      colgado.closeAllConnections();
      colgado.close();
    }
  });
});

describe('qué guarda el navegador de cada archivo del sitio', () => {
  it.each(['/x/browser/main-Q6VCL2V7.js', '/x/browser/chunk-_jlkjtWZ.js', '/x/browser/styles-V4IP55M2.css', '/x/browser/media/bricolage-600-AB12CD34.woff2'])(
    'con huella, un año: %s',
    (ruta) => expect(guardadoDe(ruta)).toBe('public, max-age=31536000, immutable'),
  );
  it.each(['/x/browser/robots.txt', '/x/browser/index.html', '/x/browser/descargar/index.html', '/x/browser/favicon.ico', '/x/browser/marca-simbolos.svg', '/x/browser/chunk-corto.js'])(
    'sin huella, se pregunta siempre: %s',
    (ruta) => expect(guardadoDe(ruta)).toBe('no-cache'),
  );
});
