# Guía de los lotes finales (2026-12-30)

Objetivo: que cada fila pendiente de los planes quede cerrada con una prueba real, o con el paso exacto que falta y de quién depende.
Cada sesión trabaja **solo** su lote. Leé antes `CLAUDE.md`, `AGENTS.md` y `.claude/rules/` (00, 20, 30, 40, 65, 90, 91, 97; 95 si hay pantallas).

## Cómo se trabaja cada fila
1. Buscá si ya está hecho en `dev`. Muchas filas son viejas: el código entró con otro PR y nadie cerró la fila.
2. Si está hecho, corré su DoD y escribí en la columna Estado `HECHO` como primera palabra, con el comando, el resultado y archivo:línea.
   La salida va en la carpeta `evidencia/` de ese plan. Leer el código no alcanza para cerrar.
3. Si falta, implementalo con el patrón que ya existe, con caso correcto, límite e inválido, y después cerralo.
4. Si pide un teléfono, el servidor de TEST o la firma de un especialista, no lo simules como cierre: dejá escrito el paso exacto y quién lo hace.
5. Una fila reemplazada por una decisión posterior va `DESCARTADO`, con la decisión y su fecha. No se borra ninguna fila.

## Reglas
- Rama propia desde `origin/dev`: `claude/cien-<lote>-20261230`. Push después de cada fila cerrada, con `[skip ci]`; el último commit, sin `[skip ci]`.
- Sin PR, sin comentarios en GitHub, sin fusionar, sin forzar, sin tocar `main`, `dev`, `test` ni ramas ajenas. No toques el servidor.
- Tocá solo los planes y servicios de tu lote. En archivos compartidos (menú, roles, catálogos, OpenAPI, restricciones) solo agregá líneas.
  Otros lotes tienen: ERP nuevo, `garantia` y `aportes` (plata y fondo separado), y `tarifas` (IVA). No edites su código.
- Lo que mueve plata, sanciona o borra nace apagado y con dos personas. No enciendas ningún interruptor.
- No inventes tasas, cuentas, plazos legales ni listas. Una decisión de negocio que falte va como pregunta, con tu recomendación.
- Repositorio público: ni datos personales, ni detalles reservados de cumplimiento, ni criterios de controles sobre personas, tampoco en los commits.
- Nunca `skip`, `only`, plazos subidos, reintentos para tapar ni aserciones aflojadas. Java hasta 300 líneas; Dart y Angular hasta 200. Siempre yarn.
- El SQL y los clientes se regeneran (`scripts/regenerar.sh --rapido`), no se editan a mano. Al cerrar: `scripts/verificar_*.py` y el formato en verde.

## Entorno
Docker viene apagado: `nohup dockerd >/tmp/dockerd.log 2>&1 &`. Si Docker Hub limita, usá `mirror.gcr.io/library/<imagen>`. Contenedores con
`--network host`. jOOQ genera desde una base con el esquema al día. Flutter 3.44.8 si tu lote toca la app; los goldens solo se generan en Linux.

## Lotes
| Lote | Planes (`docs/trabajo/…`) | Qué hay |
|---|---|---|
| `roles` | `2026-12-25-e13-roles-segregacion`, `2026-12-27-cierre-roles`, `2026-12-25-e17-acceso-personas`, `2026-12-27-cierre-e17`, `2026-12-25-e12-autenticador`, `2026-12-25-e13-aviso-superusuarios` | Permisos, excepciones, correo verificado, freno al ingreso, accesos sin uso |
| `negocios` | `2026-12-25-e1-negocio-frenado`, `2026-12-25-e1-retiros-de-negocio-despachados`, `2026-12-27-freno-de-un-negocio`, `2026-12-27-cierre-vinculos`, `2026-12-25-e7-vinculos-con-un-negocio`, `2026-12-25-e18-cribado-personas` | Retiros de un negocio frenado, liberar una sola devolución con dos personas, declaración de no tener relación (vale un año o hasta que cambien los representantes) |
| `compras` | `2026-12-28-octava-rescate`, `2026-12-25-e4-app-marketplace`, `2026-12-25-e5-soporte`, `2026-12-25-e7-kyp-proveedores` | Reclamo de quien compra (servidor y app), «mis reclamos», asistente del negocio |
| `avisos` | `2026-12-25-e12q-…`, `e12j-…`, `e12f-…`, `e12w-…`, `e12zb-…`, `e10-errores-latencia`, `e11-avisos-con-lo-justo`, `e6-observabilidad-proveedores`, `e5-titularidad-sin-comprobar`, `e18-uif-eventos`, `2026-12-27-cierre-links`, `2026-12-27-avisos-erp-y-huella`, `2026-12-12-l7-…` | Avisos a personas, colas muertas, titularidad sin comprobar |
| `plata-hecha` | `2026-12-25-e11-cerrar-una-restitucion`, `e11-libro-asientos`, `e11-reparto-del-cierre`, `e11-retencion-en-reclamo`, `e11-retiro-con-cuota-vencida`, `e11-turno-devuelto`, `e15-contabilidad-extracto`, `e1-dinero-servidor`, `e1-corrida-4-dinero`, `e4-corrida-5`, `e12x-corrida-6`, `a1-auditoria`; `2026-12-26-e1-…` (tres), `e13-ultima-union-para-test`; `2026-12-27-cierre-dinero`, `arreglos-dinero-2`, `tanda-seis`; `2026-12-28-reversos-octava`, `cribado-apagado`, `s1-octava-derechos`; `2026-12-10-dec7-corr-h3`, `dec6-corr-h3b`; `2026-10-24-recarga-simulada-hexagonal` | Casi todo ya está en `dev`: comprobar con pruebas y cerrar |
| `recorridos` | `2026-10-08-endurecimiento-integral` (H14 y H17), `2026-12-09-dec4-endurecimiento`, `2026-12-27-cierre-recorridos`, `2026-12-25-t2-integracion`, `2026-12-25-e4-cuenta-suspendida`, `2026-12-26-s4-dinero-app`, `2026-12-27-g3-mora`, `2026-12-13-cierre-backoffice`, `2026-12-24-pase-test`, `2026-12-16-ci-verde-para-mergear`, `2026-12-12-l8-…`, `2026-12-25-e16-motor-tableros`, `2026-10-21-rediseno-bancario`, `2026-12-25-s5-kong-intermitente` y sus tres filas gemelas (`2026-12-02-kong-…`, `dec3-cierres`, `dec3-correcciones-c`) | Pila completa en Docker y pantallas de verdad |

## Decisiones del dueño que ya rigen (no volver a preguntar)
- Pagar la cuota con saldo y comprar entre personas no piden código; comprar a un negocio y transferir, sí.
- La cuota por QR devuelta vuelve al saldo. La orden de cobro de la cuota ya no lleva comisión por QR.
- «Qué grupos afecta» un cambio de parámetro: los que todavía no arrancaron y usan la misma moneda.
- Reclamo de compra: Soporte o Reclamos investiga y Tesorería aprueba. Pedidos de autoridades vencidos: solo la cantidad y solo Cumplimiento.
- Cuenta suspendida: la cuota vence sin recargo. Una persona por cargo en producción; en TEST se permiten varios.
- El administrador general ve todo y da accesos, sin mover plata, tarifas, datos ocultos ni claves.
- Asesor legal, impuestos, proveedores y capital quedan para después del piloto: esas filas se dejan como están.

## Al terminar
Escribí `docs/trabajo/2026-12-30-cien-por-ciento/<lote>/PLAN.md` y `REPORTE.md` (primera línea `> **AVANCE: HECHO / total — %.**`) con la lista de filas
cerradas, las que quedan y por qué, y las preguntas. Verificá con `python3 .claude/hooks/plan_status.py` que el estado se lea bien.
