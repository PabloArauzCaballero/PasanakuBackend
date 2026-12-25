// Proxy de mismo origen (desvio ya declarado en H0.S1.M7: CORS del gateway sin Idempotency-Key).
// Sirve build/web y reenvia /api/* a NGINX (127.0.0.1:80), la entrada publica real.
const http = require('http'), fs = require('fs'), path = require('path');
const RAIZ = process.argv[2], PUERTO = 4200;
const tipos = {'.html':'text/html','.js':'application/javascript','.mjs':'application/javascript','.json':'application/json','.wasm':'application/wasm','.png':'image/png','.svg':'image/svg+xml','.ttf':'font/ttf','.otf':'font/otf','.woff2':'font/woff2','.css':'text/css','.ico':'image/x-icon','.frag':'text/plain','.bin':'application/octet-stream'};
http.createServer((req, res) => {
  if (req.url.startsWith('/api/')) {
    const p = http.request({host:'127.0.0.1', port:80, path:req.url, method:req.method, headers:{...req.headers, host:'localhost'}}, r => { res.writeHead(r.statusCode, r.headers); r.pipe(res); });
    p.on('error', e => { res.writeHead(502); res.end(String(e)); });
    req.pipe(p); return;
  }
  let f = path.join(RAIZ, decodeURIComponent(req.url.split('?')[0]));
  if (!f.startsWith(RAIZ) || !fs.existsSync(f) || fs.statSync(f).isDirectory()) f = path.join(RAIZ, 'index.html');
  res.writeHead(200, {'content-type': tipos[path.extname(f)] || 'application/octet-stream'});
  fs.createReadStream(f).pipe(res);
}).listen(PUERTO, '127.0.0.1', () => console.log('proxy en', PUERTO));
