// Sirve la app Flutter web y reenvia /api al NGINX local (mismo origen: sin CORS). Solo ensayo local.
import http from 'node:http'; import https from 'node:https'; import fs from 'node:fs'; import path from 'node:path';
const RAIZ = process.argv[2], PUERTO = Number(process.argv[3] ?? 4300);
const tipos = {'.html':'text/html','.js':'text/javascript','.json':'application/json','.wasm':'application/wasm','.png':'image/png','.ttf':'font/ttf','.otf':'font/otf','.css':'text/css','.ico':'image/x-icon','.svg':'image/svg+xml'};
const crear = (f) => process.env.TLS_CERT ? https.createServer({cert:fs.readFileSync(process.env.TLS_CERT),key:fs.readFileSync(process.env.TLS_KEY)}, f) : http.createServer(f);
crear((req, res) => {
  if (req.url.startsWith('/api/')) {
    const p = http.request({host:'127.0.0.1', port:80, path:req.url, method:req.method, headers:req.headers}, r => { res.writeHead(r.statusCode, r.headers); r.pipe(res); });
    p.on('error', () => { res.writeHead(502); res.end(); }); req.pipe(p); return;
  }
  let f = path.join(RAIZ, decodeURIComponent(req.url.split('?')[0])); if (!f.startsWith(RAIZ)) { res.writeHead(403); return res.end(); }
  if (!fs.existsSync(f) || fs.statSync(f).isDirectory()) f = path.join(RAIZ, 'index.html');
  res.writeHead(200, {'content-type': tipos[path.extname(f)] ?? 'application/octet-stream'}); fs.createReadStream(f).pipe(res);
}).listen(PUERTO, '127.0.0.1', () => console.log('web en', PUERTO));
