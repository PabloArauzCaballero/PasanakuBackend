> **AVANCE: 7 / 7 — 100 %.**

# Reporte — Cada servicio publica sus envíos fallidos

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-envios-fallidos-20261230` · Sin PR
- Peldaño: `TESTED` (la pantalla, contra dobles de los servicios; nada desplegado).

## Completado
Salidas en [evidencia/salidas.txt](./evidencia/salidas.txt).

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Una consulta en `plataforma` sobre el outbox propio; motivo en frases fijas, sin cuerpo ni texto del error | `EnviosFallidosRepositorioTest`, `CausaDelFalloKafkaRepositorioTest` | PASS |
| H1.S1.M2 | `GET /envios-fallidos/<servicio>` en los 17 | `contractTest`, `ArranqueTest` | PASS |
| H1.S1.M3 | 401, 403 y 400 sin consultar nada | `webTest` | PASS |
| H1.S1.M4 | Contratos (versión menor), Kong, catálogos, Postman, ejemplos del simulado y clientes | verificadores y generadores | sin deriva |
| H1.S1.M5 | La pantalla pregunta a cada servicio; cargando, vacío, error, parcial y «ver más» | `envios-fallidos.spec.ts`, Playwright | PASS |
| H1.S1.M6 | Matriz web por servicio | `webTest`, `verificar_pruebas_web.py` | PASS |
| H1.S1.M7 | Con su rol `svc_*` cada servicio lee lo suyo y el outbox de otro da 42501 | `EnviosFallidosRepositorioTest` de cada servicio | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/salidas.txt`. Las capturas no están en el repositorio: se generan con la prueba de Playwright (se miraron dos, escritorio claro y móvil oscuro).

## No cubierto
- Nada probado desplegado ni a través de Kong en marcha.
- El «servicio caído» se probó con un doble en la pantalla, no apagando un contenedor.
- Los clientes de Dart no se compilaron (la app no llama a esta operación).

## Desvíos del plan
- Se sumaron M6 y M7 porque los verificadores los exigen.

## Riesgos residuales
- La pantalla hace 17 pedidos al abrirse.
- Un servicio nuevo tiene que sumarse a la lista de la pantalla (`dominio/envios-fallidos.ts`).

## Decisiones y ambigüedades
- La lista nombra solo los avisos declarados visibles; los demás salen como «aviso reservado» con un motivo único.
- Ruta `/envios-fallidos/<servicio>`, permiso `TABLERO_SISTEMAS_VER` (el de la cola muerta). A confirmar en la revisión.
- La marca de página es el evento del último recibido; una marca que no existe devuelve página vacía.
- El orden entre servicios se arma en la pantalla con lo recibido; con «ver más» pueden entrar filas anteriores a otras ya visibles.
