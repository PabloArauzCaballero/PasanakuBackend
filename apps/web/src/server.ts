import {
  AngularNodeAppEngine,
  createNodeRequestHandler,
  isMainModule,
  writeResponseToNodeResponse,
} from '@angular/ssr/node';
import express from 'express';
import { join } from 'node:path';
import { CABECERAS_DE_SEGURIDAD, PLAZO_DEL_GATEWAY_MS, cabecerasParaElGateway, guardadoDe } from './seguridad-del-servidor';

const browserDistFolder = join(import.meta.dirname, '../browser');

const app = express();
const angularApp = new AngularNodeAppEngine();

// Cabeceras de seguridad en TODA respuesta (HTML, estáticos y el proxy /api): SEG-002.
app.use((_req, res, next) => {
  for (const [nombre, valor] of Object.entries(CABECERAS_DE_SEGURIDAD)) res.setHeader(nombre, valor);
  next();
});

/**
 * Example Express Rest API endpoints can be defined here.
 * Uncomment and define endpoints as necessary.
 *
 * Example:
 * ```ts
 * app.get('/api/{*splat}', (req, res) => {
 *   // Handle API request
 * });
 * ```
 */

/**
 * Serve static files from /browser
 */
app.use(
  express.static(browserDistFolder, {
    // La duración sale del nombre del archivo (`guardadoDe`), no es una sola para todos.
    setHeaders: (res, ruta) => res.setHeader('Cache-Control', guardadoDe(ruta)),
    index: false,
    redirect: false,
  }),
);

/**
 * Handle all other requests by rendering the Angular application.
 */
/**
 * En un entorno desplegado la API sale por el MISMO origen que el sitio.
 *
 * Sin esto el codigo del navegador no tiene a quien llamar: `gatewayPorDefecto()`
 * lee `<meta name="aportaya-gateway">`, y si falta cae a http://localhost:4010 —el
 * Prism de desarrollo—, que en el navegador de un visitante es su propia maquina.
 *
 * Solo se enciende con APORTAYA_GATEWAY_INTERNO (p. ej. http://gateway:8080): en
 * desarrollo no existe y el sitio se comporta como siempre.
 */
const gatewayInterno = process.env['APORTAYA_GATEWAY_INTERNO'];

if (gatewayInterno) {
  app.use('/api', async (req, res, next) => {
    try {
      const cabeceras = cabecerasParaElGateway(req.headers, req.socket.remoteAddress);
      const conCuerpo = req.method !== 'GET' && req.method !== 'HEAD';
      // `fetch` y no HttpClient: esto no es una vista sino el servidor Node reenviando la
      // petición al gateway. La regla existe para que ningún componente haga red.
      // eslint-disable-next-line no-restricted-globals
      const respuesta = await fetch(gatewayInterno + req.originalUrl, {
        method: req.method,
        headers: cabeceras,
        body: conCuerpo ? (req as unknown as ReadableStream) : undefined,
        // Obligatorio en Node al mandar un cuerpo en flujo.
        ...(conCuerpo ? { duplex: 'half' } : {}),
        redirect: 'manual',
        // Un gateway colgado corta acá (504) en vez de colgar la petición del visitante.
        signal: AbortSignal.timeout(PLAZO_DEL_GATEWAY_MS),
      } as RequestInit);
      // Las cabeceras de una respuesta de `fetch` son INMUTABLES: borrarlas ahí lanza
      // `TypeError: immutable` y el reenvío entero se cae —el servidor quedaba sin poder
      // consultar la API y la página se renderizaba en su esqueleto—. Se copian y se
      // ajusta la copia. Se quitan compresión y tamaño: `fetch` ya descomprimió el
      // cuerpo, y reenviarlas haría que el navegador intente descomprimir texto plano.
      const deVuelta = new Headers(respuesta.headers);
      deVuelta.delete('content-encoding');
      deVuelta.delete('content-length');
      await writeResponseToNodeResponse(
        new Response(respuesta.body, { status: respuesta.status, headers: deVuelta }),
        res,
      );
    } catch (error) {
      if (error instanceof Error && (error.name === 'TimeoutError' || error.name === 'AbortError') && !res.headersSent) {
        res.status(504).json({ codigo: 'GATEWAY_TIMEOUT' });
        return;
      }
      next(error);
    }
  });
}

/**
 * Las etiquetas que el servidor agrega a cada página HTML, según el entorno:
 *   · `aportaya-gateway` — a dónde llama el código del navegador (con APORTAYA_GATEWAY_INTERNO);
 *   · `aportaya-app`     — dónde abrir la app en el navegador (con APORTAYA_URL_APP).
 * Por entorno y no en el código: son direcciones de un despliegue, no del producto.
 */
const urlDeLaApp = process.env['APORTAYA_URL_APP'];
const METAS = [
  gatewayInterno ? '<meta name="aportaya-gateway" content="/api/v1">' : '',
  urlDeLaApp && /^https?:\/\/[\w.-]+(:\d+)?\/?$/.test(urlDeLaApp)
    ? `<meta name="aportaya-app" content="${urlDeLaApp}">`
    : '',
].join('');

app.use((req, res, next) => {
  angularApp
    .handle(req)
    .then(async (response) => {
      if (!response) return next();
      if (!METAS || !response.headers.get('content-type')?.includes('text/html')) {
        return writeResponseToNodeResponse(response, res);
      }
      const html = (await response.text()).replace('</head>', `${METAS}</head>`);
      const cabeceras = new Headers(response.headers);
      cabeceras.delete('content-length');
      return writeResponseToNodeResponse(
        new Response(html, { status: response.status, headers: cabeceras }),
        res,
      );
    })
    .catch(next);
});

/**
 * Start the server if this module is the main entry point, or it is ran via PM2.
 * The server listens on the port defined by the `PORT` environment variable, or defaults to 4000.
 */
if (isMainModule(import.meta.url) || process.env['pm_id']) {
  const port = process.env['PORT'] || 4000;
  app.listen(port, (error) => {
    if (error) {
      throw error;
    }

    console.log(`Node Express server listening on http://localhost:${port}`);
  });
}

/**
 * Request handler used by the Angular CLI (for dev-server and during build) or Firebase Cloud Functions.
 */
export const reqHandler = createNodeRequestHandler(app);
