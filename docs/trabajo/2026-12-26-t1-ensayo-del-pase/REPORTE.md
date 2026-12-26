> **AVANCE: 1 / 4 — 25 %.**

# Reporte — Ensayo del pase del paso 1 a TEST

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h28`
- Peldaño de evidencia: `VERIFIED` en Docker para el ensayo de práctica; `RUNS` (sólo compilado) para el del paso 1. **El ensayo que vale no se hizo.**

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Práctica 3e2d52360 → 1ce683ec4 → 3e2d52360 | `stack.sh … pase vuelta` | 0 operaciones mal; corte 146 s; vuelta 167 s |

## A medias
### H1.S1.M2 — a1cea2507 → 61372503e
- Qué anda: las dos versiones compilan y las 38 imágenes se arman.
- Qué no anda: nada conocido.
- Qué falta exactamente: levantar la versión vieja, los frenos, el pase, la vuelta y sus tiempos.
- Dónde quedó: cortado antes de levantar, por orden de F1. No queda nada útil en la máquina: se repite desde cero.
### H1.S1.M3 — La app de hoy contra el servidor nuevo
- Qué anda: la prueba está escrita (`ensayo/app_vieja_test.dart.txt`). **No se compiló ni se corrió ni una vez.**
- Qué no anda: leído en el código, la app de a1cea2507 no avisa que hay una versión nueva, porque las dos comparan "2"; y no manda el código al comprar, que el servidor nuevo exige.
- Qué falta exactamente: corregir los nombres de paquete (`aportaya_movil`, `aportaya_cliente_nucleofinanciero`), correrla contra los dos servidores, y repetirla cuando el contrato suba a "3". Y la vuelta atrás: app en "3" contra servidor en "2". Por el código, cualquier diferencia se muestra como «desactualizado», así que la app nueva pediría actualizar aunque ya lo esté.
- Dónde quedó: en esta rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | el commit final de la corrida chica, que lo pasa F1 |

En el que vale, además (pedido de D1): el paso 6 con los servicios detenidos; los canales de a uno, con su tiempo; la resincronización con alguien que tenga ficha en `usuario_interno`; el rojo de una cola trabada; y `REEMBOLSO_DE_OTROS_CANALES_HABILITADO` en `true`, que tiene que dar `PARAR`.

## Cómo repetirlo desde cero
Hace falta: 4 núcleos, 16 GB, 20 GB libres de disco, Docker, JDK 21, Python 3. **Nunca en un servidor.** Unos 60 minutos.

```bash
export S=<carpeta fuera del repo>; mkdir -p "$S/pase"
git fetch origin claude/d1-pases-20261225 && git worktree add --detach "$S/d1" FETCH_HEAD      # los guiones y la guía de D1
cp docs/trabajo/2026-12-26-t1-ensayo-del-pase/ensayo/* "$S/"
python3 -m venv "$S/pase/venv" && "$S/pase/venv/bin/pip" install argon2-cffi cryptography pyyaml
bash "$S/compilar.sh" nuevo:<COMMIT-FINAL> viejo:a1cea2507      # 5 a 10 min; si falta disco: docker builder prune -af y repetir
bash "$S/ida.sh"                    # versión vieja con datos, cuentas de servicio y canales de a uno
. "$S/funciones.sh"
apagados; n=$(sin_publicar | awk -F'|' '{s+=$2} END {print s}'); echo "pendientes $n"      # frenos de antes
app w-viejo stop -t 30 $(ls $P/w-viejo/servicios)       # paso 6 de la guía: detener los 17 antes de cambiar la base
stk w-viejo w-nuevo pase            # respaldo, esquema, servicios nuevos, ejercicio
canales w-nuevo; apagados; cta --comprobar coolify < $P/coolify.b64      # frenos de después
$P/venv/bin/python $S/pago.py retiro; $P/venv/bin/python $S/pago.py pago 1
stk w-viejo w-nuevo vuelta          # vuelta atrás y ejercicio
```
- **De noche** (20:00 a 24:00 de Bolivia) una base recién sembrada no deja arrancar a cumplimiento. `ida.sh` pone la base en hora de La Paz.
- Antes de `pase` hay que cargar en `$S/pase/d3/entorno.env` las variables del paso 1: `TRANSFERENCIA_`, `COMPRA_` y `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR=true`, `CONSUMO_DE_SOCIOS_HABILITADO=true`, `CONSUMO_DE_ASIENTOS_HABILITADO=true`, `APORTAYA_RETENCION_VENCIMIENTO_CRON=-`, `RETIRO_DESEMBOLSO_MODO=prueba`, `CUENTA_LOGICA_BANCO_PROPIO_BOB=1.1.04`, y al azar `PUBLICIDAD_ENTREGA_PEPPER`, `ALARMAS_BD_CLAVE` y `GRAFANA_ADMIN_PASSWORD`. No cargar `CUOTA_EXIGIR_SEGUNDO_FACTOR`.
- Después del pase: `cta alarmas notificaciones`, `cargar_ctas` y `app w-nuevo up -d --no-deps alarmas notificaciones`.
- Los guiones se copiaron de los que corrí, cambiando sólo la carpeta. **Con la carpeta cambiada no se volvieron a correr.**

## Evidencia
```text
práctica (3e2d52360 → 1ce683ec4 → 3e2d52360), 26/12
  pase:   respaldo 567 ms · 18 de 18 sanos en 100s · el gateway ve a todos a los 111s · CORTE TOTAL 146s · operaciones mal: 0
  vuelta: respaldo restaurado 4s · 18 de 18 en 89s · CORTE TOTAL 167s · operaciones mal: 0
  esquema 19 a 24 s · canales 229 s de a tres, pico de Kafka 725 MB
  esquema con los servicios en marcha: 1 «deadlock detected» en 11 corridas; la base quedó como estaba
  ingresos.py, identidad con 1.024 MB: 40 a la vez, todas las cuentas de servicio con token; pico 710.068 kB; oom=false
  cuentas: 13 con token; clave equivocada: PARAR · canales: PARAR si falta uno · alarmas: la de prueba y la de silencio llegan
  retiros de negocios apagados: 409 AP-CU149-01, sin mover nada
  pago de cuota con saldo, mezclando aportes y nucleo de 3e2d52360 y fc3963287: un solo débito, mayor en 0.00
contratos a1cea2507 → 61372503e: ninguna operación quitada; piden algo nuevo tres del backoffice
```
- Artifact de capturas: ninguno.

## No cubierto
- El servidor, Coolify, los datos reales y el tiempo de construir las imágenes allá.
- El paso 1 en ejecución. La app de hoy en ejecución. El orden manual grupos → aportes → nucleo.

## Desvíos del plan
- Se cortó por el límite de la cuenta (F1, 02:43 UTC).

## Riesgos residuales
- Antes de detener los servicios (paso 6), comprobar que cada imagen vieja tenga su etiqueta por commit: el guion etiqueta sólo lo que está **corriendo**. Sin ella, la vuelta atrás obliga a reconstruir:
  `for s in $(ls repo/servicios); do docker image inspect aportaya/$s:sha-$(cut -c1-12 ultimo-construido) >/dev/null 2>&1 || echo "falta $s"; done`. Leído en `imagenes.sh`; no se probó.

## Decisiones y ambigüedades
- Ninguna sin confirmar.

## Lo demás que quedó subido
| Rama | PR | Estado |
|---|---|---|
| `-h25` | #1193 | conforme de R4, sujeto a CI |
| `-h27` | #1201 | condición 299, conforme de R4, sujeto a CI |
| `-h26` | #1195 | PRODUCCIÓN, en pausa, sin revisar |
| `-h20` | #1154 | PRODUCCIÓN, en pausa; su reporte dice qué falta |
| `-h13` | sin PR | el inventario de dependencias sale aunque falle el escaneo de secretos |
