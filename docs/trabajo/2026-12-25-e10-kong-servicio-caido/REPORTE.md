> **AVANCE: 7 / 7 — 100 %.**

# Reporte — Kong va directo a los servicios con una sola copia (E10)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md)
- Peldaño: `VERIFIED` en local, con Kong y servicios reales. Nada probado en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Hay un ensayo repetible con Kong real | `probar_caida.sh` | PASS |
| H1.S1.M2 | Con una copia, Kong va directo al servicio | `probar_caida.sh` | PASS: 200 tras los 503; vuelve en menos de 2,5 s |
| H1.S1.M3 | Con dos copias, un 503 no saca a ninguna y una caída real no hace fallar ningún pedido | `probar_caida.sh kong.yml` | PASS: 0 de 20 y 0 de 40 |
| H1.S1.M4 | Un servicio colgado corta a los 15 s y los demás pedidos siguen | `probar_caida.sh` | PASS |
| H1.S1.M5 | Núcleo apagado: comprar da 503 y la tienda se lee entera; al volver, el saldo contesta en 0,9 s | servicios reales | PASS |
| H1.S1.M6 | ADR-060 corregido y nota en `despliegue/TEST.md` | lectura | PASS |
| H1.S1.M7 | Una respuesta de error del servicio (500, 502, 503 o 504) no afecta a sus demás pedidos, con una y con dos copias | `probar_caida.sh` y servicios reales | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [kong.txt](./evidencia/kong.txt). Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- TEST. El almacén de fotos caído de verdad: la ruta de fotos todavía no está en `dev`; se probó con 503 provocados.
- Las otras rutas que contestan 503 por una dependencia. El arreglo no distingue cuál es: Kong ya no mira ese estado.
- Kong con carga alta y un servicio colgado a la vez.

## Desvíos del plan
- La guardia de arranque de Kong no cambió. Su prueba suponía que siempre hay balanceador; ahora lo agrega para probar los mismos ataques.

## Riesgos residuales
- **Con más de una copia, si una acaba de volver y se va la otra, hay hasta un minuto de corte.** Es de Kong y no se configura. Hoy
  no pasa en TEST ni en producción, que tienen una sola. Quien ponga dos tiene que esperar un minuto entre una y otra.
- Mientras un servicio está caído, cada pedido espera 3 s y da 504 con «revisá si ya quedó registrada», aunque no haya llegado. Es
  un aviso de más, no de menos.
- Kong ya no reintenta contra la única copia: un corte de un instante llega a la persona como error.

## Decisiones y ambigüedades
- Se sacó el balanceador en vez de aflojarlo: con una sola copia no aporta nada, y la demora al volver es del balanceador.
