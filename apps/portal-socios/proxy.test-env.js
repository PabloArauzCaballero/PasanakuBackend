/**
 * Proxy de `ng serve` para el E2E contra TEST (`playwright.test-env.config.ts`). A diferencia de `proxy.e2e.json`
 * (simulado local), el destino sale de la variable `PORTAL_API_TEST`: el origen del gateway de TEST, por ejemplo
 * `https://api.aportaya.161.97.85.216.sslip.io`. Ahí viaja de verdad cada pedido del portal, con TLS verificado
 * (`secure: true`); el navegador solo ve su propio origen, así no hay CORS y el token nunca sale de memoria.
 * No acepta un destino local ni con ruta: es solo para TEST. No imprime nada (ni el destino).
 */
const destino = (process.env.PORTAL_API_TEST ?? '').trim().replace(/\/+$/, '')
if (!/^https:\/\/[A-Za-z0-9.-]+(:\d+)?$/.test(destino)) {
  throw new Error('PORTAL_API_TEST falta o no es un origen https sin ruta (ver despliegue/TEST.md, «E2E del portal del socio»).')
}

module.exports = {
  '/api/v1': {
    target: destino,
    secure: true,
    changeOrigin: true,
    // El refresco de sesión viaja en una cookie HttpOnly del dominio del API: se reescribe al origen del navegador.
    cookieDomainRewrite: '',
  },
}
