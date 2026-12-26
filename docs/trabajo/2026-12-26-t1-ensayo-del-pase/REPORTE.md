> **AVANCE: 3 / 4 — 75 %.** La cuarta se descartó: F1 pidió correr el ensayo sobre el commit final y no sobre 61372503e.

# Reporte — Ensayo del pase del paso 1 a TEST

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h28`
- Peldaño de evidencia: `VERIFIED` en Docker, con los 17 servicios, Kong, Kafka y datos sintéticos. No en el servidor.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Práctica 3e2d52360 → 1ce683ec4 y vuelta | `stack.sh … pase vuelta` | 0 operaciones mal |
| H1.S1.M3 | Se sabe qué le pasa a quien tiene la app de hoy | `app-de-hoy.sh`, `version_test.dart` | el servidor le avisa; comprar se rechaza sin apartar saldo |
| H1.S1.M4 | El que vale: a1cea2507 → 7db59ce4c y vuelta, con los frenos | `pasar.sh`, `vol.sh` | 0 operaciones mal en las dos puntas |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 | DESCARTADO | lo decidió F1 |

## Cómo repetirlo desde cero
Hace falta: 4 núcleos, 16 GB, 20 GB libres de disco, Docker, JDK 21, Python 3. **Nunca en un servidor.** Unos 60 minutos.

```bash
export S=<carpeta fuera del repo>; mkdir -p "$S/pase"
git fetch origin claude/d1-pases-20261225 && git worktree add --detach "$S/d1" FETCH_HEAD      # los guiones y la guía de D1
cp docs/trabajo/2026-12-26-t1-ensayo-del-pase/ensayo/* "$S/"
python3 -m venv "$S/pase/venv" && "$S/pase/venv/bin/pip" install argon2-cffi cryptography pyyaml
bash "$S/compilar.sh" nuevo:<COMMIT-FINAL> viejo:a1cea2507      # 5 a 10 min; si falta disco: docker builder prune -af y repetir
bash "$S/ida.sh"; bash "$S/antes.sh"        # versión vieja con datos y cuentas; frenos de antes y canales
bash "$S/pasar.sh"                          # detener los 17, respaldo, esquema, servicios nuevos, ejercicio y 303
. "$S/funciones.sh"; canales w-nuevo; apagados; cta --comprobar coolify < $P/coolify.b64
$P/venv/bin/python $S/pago.py retiro; $P/venv/bin/python $S/invitar.py
bash "$S/app-de-hoy.sh"                     # pide Flutter en $S/sdk y los clientes Dart generados
bash "$S/vol.sh"                            # vuelta atrás, ejercicio y las dos apps
```
- **De noche** (20:00 a 24:00 de Bolivia) una base recién sembrada con la versión vieja no deja arrancar a cumplimiento: correrlo después.
- La semilla repetida de la 303 necesita el `search_path` de `sembrar.sql`; `ida.sh` no lo pone y esa parte da error: anteponerle el `SET search_path` a cada archivo.
- Los clientes Dart: `gradlew --no-build-cache generarClientes` y después `clientes-dart.sh`. Con la caché, el de identidad salió con el contenido de otro.
- Antes de `pase` hay que cargar en `$S/pase/d3/entorno.env` las variables del paso 1: `TRANSFERENCIA_`, `COMPRA_` y `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR=true`, `CONSUMO_DE_SOCIOS_HABILITADO=true`, `CONSUMO_DE_ASIENTOS_HABILITADO=true`, `APORTAYA_RETENCION_VENCIMIENTO_CRON=-`, `RETIRO_DESEMBOLSO_MODO=prueba`, `CUENTA_LOGICA_BANCO_PROPIO_BOB=1.1.04`, y al azar `PUBLICIDAD_ENTREGA_PEPPER`, `ALARMAS_BD_CLAVE` y `GRAFANA_ADMIN_PASSWORD`. No cargar `CUOTA_EXIGIR_SEGUNDO_FACTOR`.
- Después del pase: `cta alarmas notificaciones`, `cargar_ctas` y `app w-nuevo up -d --no-deps alarmas notificaciones`.
- Los guiones se copiaron de los que corrí, cambiando sólo la carpeta. **Con la carpeta cambiada no se volvieron a correr.**

## Evidencia
```text
ANTES (a1cea2507, con datos)
  11 cuentas con token · tres interruptores apagados · las 17 consultas de la guía corren sin error
  guardadas: SEGUIR · sin la imagen de grupos: PARAR
  impuestos: IVA 4 vigentes, IT 4 vigentes, códigos distintos 0: AVISAR · días cerrados 12|0: SEGUIR
  canales, los 501 de a uno: 536 s · sólo los 92 que faltan, con los 17 andando: 99 s, pico 642 MB, sin reinicios
PASE (04:18 UTC)
  servicios detenidos: 17 · respaldo 407 ms · esquema: listo, 17 s, sin choque
  sanos: 18 de 18 en 101s · el gateway ve a todos a los 112s · desde el cierre: 144s · operaciones mal: 0 · mayor 0.00
  impuestos: IVA 1, IT 1: SEGUIR
DESPUÉS (7db59ce4c)
  13 cuentas con token · clave equivocada: PARAR · resincronizada con alguien con ficha: SEGUIR
  cola trabada: «no baja: aportes, 1» PARAR · otros canales encendido: PARAR, apagado: SEGUIR
  retiros de negocios: 409 AP-CU149-01, sin mover nada
  identidad, 40 ingresos a la vez: 14 cuentas con token, el más lento 4,7 s, pico 693.952 kB, oom=false
  alarmas: la de prueba llega; detenidas 04:35:08, el aviso llega 04:44:14
  compra vencida: apagado sigue apartada; encendido se libera en menos de 90 s
  invitar por número: 201; quien no administra 422 AP-CU69-07; enlace ajeno 422 AP-CU69-05; la invitada entra; repetido 422
APPS, código real contra Kong
  app 2 / servidor 3: desactualizado · app 3 / servidor 3: compatible
  app 3 / servidor 2: desactualizado · app 2 / servidor 2: compatible
  app 2 en el servidor nuevo: saldo y transferir bien; comprar 422 AP-CU13-12, sin apartar saldo
VUELTA (04:44 UTC), con grupos de 2cb096d08
  respaldo restaurado: 4s · sanos: 18 de 18 en 96s · CORTE TOTAL 169s · operaciones mal: 0 · mayor 0.00
```
- Artifact de capturas: ninguno.

## No cubierto
- El servidor, Coolify, los datos reales y **cuánto tarda la construcción allá**.
- Un teléfono: corrió el código de las apps, no se miró el cartel en pantalla.
- La ida salió con `grupos` de a1cea2507. `test` está en 2cb096d08, que según F1 sólo cambia ese servicio y su contrato; con ese `grupos` se hizo la vuelta.
- El commit que se fusiona suma documentos y saca una pieza del panel (F1); servicios, base y despliegue son los mismos.
- El orden manual grupos → aportes → nucleo, y los avisos por WhatsApp o SMS.
- Los guiones de `ensayo/` son copia de los que corrieron, con la carpeta cambiada: así no se volvieron a correr.

## Desvíos del plan
- Se cortó a las 02:43 UTC y se retomó a las 03:56, las dos veces por orden de F1.

## Riesgos residuales
- Si se vuelve atrás, quien ya actualizó la app ve «Hay una versión nueva» aunque tenga la última. Hay que avisarles.
- Lo hecho después del respaldo se pierde al volver atrás.

## Decisiones y ambigüedades
- Ninguna sin confirmar.
