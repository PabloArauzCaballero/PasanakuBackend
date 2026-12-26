// Doble de un servicio de la casa para probar_caida.sh: contesta 200 a todo, salvo lo que diga la consulta.
//   ?estado=503   ese estado, como un 503 «de negocio» (una dependencia SUYA no contesta)
//   ?demora=20000 tarda esos milisegundos
import { generateKeyPairSync } from "node:crypto";
import { createServer } from "node:http";

const clave = { ...generateKeyPairSync("rsa", { modulusLength: 2048 }).publicKey.export({ format: "jwk" }), kid: "ensayo", use: "sig", alg: "RS256" };

createServer((pedido, respuesta) => {
  const url = new URL(pedido.url, "http://doble");
  const estado = url.pathname.startsWith("/actuator/") ? 200 : Number(url.searchParams.get("estado") ?? 200);
  const cuerpo = url.pathname.endsWith("jwks.json") ? { keys: [clave] } : { quien: "doble", estado };
  setTimeout(() => {
    respuesta.writeHead(estado, { "content-type": "application/json" });
    respuesta.end(JSON.stringify(cuerpo));
  }, Number(url.searchParams.get("demora") ?? 0));
}).listen(8080, "0.0.0.0");
