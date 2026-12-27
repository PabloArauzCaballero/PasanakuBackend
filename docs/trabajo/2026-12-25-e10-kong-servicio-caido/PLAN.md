# Plan — Kong va directo a los servicios con una sola copia (E10)

- Fecha: 2026-12-25 · Repos: PasanakuBackend · Predecesor: ninguno. Pedido por la orquestadora (condición 58 de TEST)
- Resultado observable: con el almacén de fotos o el núcleo caídos, la tienda sigue abriendo. Después de un despliegue, el servicio vuelve a atender en segundos.
- Kill-test: `bash despliegue/kong/probar_caida.sh`

## Hechos (Kong 3.9.1 real, configuración de TEST)
- En TEST y en producción hay una sola copia de cada servicio: no hay a quién balancear.
- El balanceador vuelve a mirar los nombres cada 30 s, fijo en el código de Kong; el nombre directo se resuelve cada 5 s.

## Alcance
- IN: `scripts/generar_gateway.py`, sus pruebas, los tres `kong*.yml` generados, un ensayo repetible, ADR-060.
- OUT: `docker-compose.coolify.yml`, la imagen y su guardia, los códigos de error de los servicios, varias copias en TEST.

## H1 — Kong va directo a la única copia
**CA:** Dado un servicio con una sola copia, cuando contesta 503 por algo suyo, entonces el resto de sus pantallas sigue andando; y cuando se cae y vuelve, atiende en menos de 10 s.
**DoD:** ensayo con Kong real y con servicios reales; pruebas del generador.
**Estado:** HECHO

### H1.S1 — Generador, ensayo y prueba real
**CA:** el de H1. **DoD:** el de H1. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ensayo repetible con Kong real | Falla si no se cumple el CA | `probar_caida.sh` | HECHO |
| H1.S1.M2 | Una copia: Kong apunta directo al servicio, sin balanceador ni reintentos | Un 503 no afecta a otros pedidos; vuelve en ≤ 10 s | `probar_caida.sh` → salida 0 | HECHO |
| H1.S1.M3 | Varias copias (`aportes` en desarrollo): se saca por no conectar, colgarse o fallar su control, nunca por un 5xx | Sacar una copia por 503 es imposible; apagarla de verdad la saca | ensayo con dos copias | HECHO |
| H1.S1.M4 | Servicio colgado: el tiempo límite sigue cortando | 504 a los 15 s, y los demás pedidos andan | `probar_caida.sh` | HECHO |
| H1.S1.M5 | Con servicios reales: núcleo apagado, la tienda se lee y comprar da 503 | Leer 200 después de seis 503 | ensayo real | HECHO |
| H1.S1.M6 | ADR-060 y la nota para quien despliega | Dice qué esperar al desplegar | lectura | HECHO |
| H1.S1.M7 | El ensayo cubre 500, 502, 503 y 504 | Ninguno afecta a los demás pedidos | `probar_caida.sh` con las dos configuraciones | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin reintento, un corte de un instante llega a la persona | Un pedido falla | El reintento iba contra la misma copia; la app ya reintenta lo que se puede |
| Un servicio colgado ya no se saca | Cada pedido espera 15 s | Es el tiempo límite de siempre. Kong sigue atendiendo a los demás |
