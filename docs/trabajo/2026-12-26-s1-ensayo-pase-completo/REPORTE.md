> **AVANCE: 23 / 23 — 100,0 %.**

# Reporte — Ensayo del pase completo a TEST, ida y vuelta

> **Cierre del 27/12, 02:20 de Bolivia: SEGUIR.** Guiones definitivos `605dfe849` (guiones `45ece9bdf`), código `4d162bbba`: cadena del servidor hasta `abrir` y vuelta atrás. Las secciones de más abajo anteriores a «Cadena definitiva» son historia y quedan superadas por ella.

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s1-ensayo-pase-completo-20261226`
- Peldaño: `VERIFIED` en esta máquina, con datos sintéticos y el banco simulado. El servidor de TEST no se tocó.
- Todo se levantó junto, no por grupos: 17 servicios, Kong, Kafka, Redis, MinIO y PostgreSQL, en 4 núcleos y 16 GB.

## Lo que frena el pase
En el código, nada. **En los guiones del servidor, uno sigue abierto:** después de `desplegar`, las etapas `comprobar`, `confirmar`, `abrir` y también `volver` dan siempre PARAR. `pase.sh` (línea 40) confunde el servicio `alarmas`, que usa la imagen `aportaya/esquema:test` y está siempre arriba, con un cambio de base en curso. Avisado a S2 con el arreglo de una línea. Salida: [servidor-alarmas-frena-todo.txt](./evidencia/servidor-alarmas-frena-todo.txt).

Ya corregidos por S2: `desplegar` daba PARAR aunque saliera bien ([salida](./evidencia/servidor-desplegar-parar-falso.txt); con `bdd403577` da [SEGUIR](./evidencia/servidor-desplegar.txt)), y `volver`, que era así:

**En los guiones del servidor, uno:** `pase.sh volver` (guía de `ffac38806`, línea 2484, y sigue igual en `6a5c1dfa0`) no se detiene si el respaldo no se puede restaurar.

| Respaldo | Qué dice | Con qué queda la base en uso |
|---|---|---|
| Sano | SEGUIR | Lo del respaldo, completo |
| Cortado | PARAR | Una tabla de 20.001 filas quedó en 0 |
| Ausente | PARAR | Vacía, sin tablas |

La base buena no se borra: queda como `pasanaku_pase_<hora>`. Avisado a S2 con una corrección de una línea, probada. Para reproducirlo: `ensayo/probar-volver.sh`; salida en [volver-con-respaldo-malo.txt](./evidencia/volver-con-respaldo-malo.txt).

**Y falta una corrida completa de la CI**, que la coordinadora lanza con el commit final. La de `2dd060be4` (52002916631) quedó cancelada: faltaron los dos trabajos de iOS. `preparar` la exige en verde y da PARAR.

## Lo que conviene saber antes de empezar
1. **Crear los canales de Kafka antes de cerrar TEST.** Tardó 398 s de a 3, en esta máquina y con una construcción corriendo a la vez. El guion revisa todos, también los que ya existen. Si se corta, se vuelve a correr y sigue.
2. **La única variable que suma la segunda tanda es `PUBLICIDAD_PUBLICOS_POR_COMPRAS`.** No se carga: vale `false`. El resto es la lista del paso 1 de la guía; sin `PUBLICIDAD_ENTREGA_PEPPER`, `publicidad` no arranca.
3. **Mirar las colas de error de Kafka antes de empezar.** Volver atrás restaura la base, no Kafka: lo que ya estaba en una cola de error sigue ahí.
4. **Volver atrás borra lo cargado después del respaldo**, como dice la guía. En el ensayo se fueron las 3 compras y las 13 personas creadas después.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las dos versiones compiladas: 17 servicios, esquema y Kong | `compilar.sh` | PASS · [compilacion.txt](./evidencia/compilacion.txt) |
| H1.S1.M2 | Variables: 78 nombres nuevos desde `2cb096d08`; 1 nuevo desde el paso 1 | comparar los `${…}` del compose | PASS |
| H1.S1.M3 | Cambio de base dos veces: 0 filas perdidas, 0 columnas borradas, la segunda no cambia nada, 0 deriva sobre 13.195 objetos | `datos.sh 2cb096d08 2dd060be4` | PASS · [base-dos-veces.txt](./evidencia/base-dos-veces.txt) |
| H1.S1.M4 | Versión vieja con datos: 18 de 18 sanos y 12 cuentas de servicio | `ida.sh` | PASS · [version-vieja.txt](./evidencia/version-vieja.txt) |
| H1.S1.M5 | `guardadas`: SEGUIR con todas y PARAR si falta una. Canales: PARAR con 61 faltantes y SEGUIR con los 503 | `antes.sh`, `canales.sh` | PASS · [antes-del-pase.txt](./evidencia/antes-del-pase.txt) |
| H1.S2.M1 | La ida: 18 de 18 sanos, 0 operaciones mal, mayor en 0. Corte de 175 s, sin contar la construcción | `pasar.sh` | PASS · [la-ida.txt](./evidencia/la-ida.txt) |
| H1.S2.M2 | Después: canales, interruptores, impuestos y gateway en SEGUIR; 13 cuentas con token | `despues.sh` | PASS · [despues-del-pase.txt](./evidencia/despues-del-pase.txt) |
| H1.S2.M3 | Compra a un negocio, con código de entrega y cobro | `compra.py` | 0 mal · [recorridos-nuevos.txt](./evidencia/recorridos-nuevos.txt) |
| H1.S2.M4 | Bandeja: se ve, se marca leída, otra persona recibe 404 | `avisos2.py` | 0 mal · misma evidencia |
| H1.S2.M5 | Entrega pagada con fecha y monto; la vieja queda corregida | `entrega.py` | 0 mal · misma evidencia |
| H1.S2.M6 | Ticket vencido: un solo aviso; lo ve soporte y no tesorería | `avisos.py`, `avisos2.py`, `avisos3.py` | 0 mal · misma evidencia |
| H1.S2.M7 | Invitar por número, aceptar y anular; el enlace anulado no sirve | `avisos.py`, `invitar.py` de T1 | 0 mal · misma evidencia y [despues-del-pase.txt](./evidencia/despues-del-pase.txt) |
| H1.S2.M8 | Versión de contrato: el servidor pasa de `2` a `3`. La app vieja trae `2` y la nueva `3` | `GET /version` y la constante de cada app | PASS, ver «No cubierto» |
| H1.S3.M1 | La vuelta: 18 de 18 sanos en 179 s, 0 operaciones mal, un pago de 500 Bs después | `volver.sh` | PASS · [la-vuelta.txt](./evidencia/la-vuelta.txt) |
| H1.S3.M2 | Las 17 imágenes con el Dockerfile real: 19 min en total | `construir-real.sh` | PASS · [imagenes-reales.txt](./evidencia/imagenes-reales.txt) |
| H1.S3.M3 | Un solo guion repite todo, desde una carpeta vacía: 27 min, 0 líneas `MAL` | `repetir.sh 2cb096d08 33248b721` | PASS · [guion-unico.txt](./evidencia/guion-unico.txt) |
| H1.S4.M1 | Montaje con forma de servidor; `pase.sh` corre tal cual | `servidor/armar.sh`, `pase.sh ver` | PASS |
| H1.S4.M3 | Reabrir, operar y volver a cerrar: el segundo respaldo trae las 45 personas, no las 43 de antes. `desplegar` sin volver a cerrar da PARAR | `pase.sh reabrir`, `pase.sh cerrar` | PASS · [servidor-reabrir.txt](./evidencia/servidor-reabrir.txt) |
| H1.S4.M5 | Respaldo cortado: PARAR, la base en uso no cambia y TEST sigue abierto | `volver-con-fallas.sh` | PASS con el arreglo de «alarmas» en mi copia · [salida](./evidencia/servidor-volver-con-fallas.txt) |
| H1.S4.M6 | Respaldo ausente: igual | `volver-con-fallas.sh` | PASS, misma aclaración y misma salida |

### La corrección de las entregas pagadas (304)
```text
con la version vieja:   ENTREGADA | tiene fecha f | monto entregado 0.00   | orden ACREDITADA 300.00
durante el pase:        Condicion 304: 1 entregas pagadas completadas y 0 sin un pago confirmado que copiar
despues del pase:       ENTREGADA | tiene fecha t | monto entregado 300.00 | misma fecha que la orden
pagada con la nueva:    ENTREGADA | tiene fecha t | monto entregado 300.00 | misma fecha que la orden
```

### Dinero (regla 91.6)
- **Asientos** del turno pagado con la versión nueva, debe y haber:
```text
3 x PAGO     2.1.01 debe 100.00 | 2.1.02 haber 100.00
1 x ENTREGA  2.1.02 debe 300.00 | 1.1.01 haber 300.00
```
- **Repetir la misma operación:** cuota, compra y transferencia con la misma clave no movieron plata dos veces.
- **Cuadre:** el mayor quedó en debe 18295.00 y haber 18295.00, con 0 asientos descuadrados y suma global 0.00.
- **Reversa:** no se ejercitó. **Redondeo:** no intervino; todos los importes eran exactos.

### Seguridad (regla 90.6)
Probado contra Kong: sin segundo factor no se compra ni se transfiere y no se aparta saldo; una confirmación no sirve para otra operación; otra persona no saca el código de entrega ni marca un aviso ajeno; quien compró no cobra por el negocio; quien no administra el grupo no invita ni anula; el retiro de un negocio sigue apagado (409).

## Qué fue simulado
| Pieza | En el ensayo |
|---|---|
| Banco que paga la entrega | `AchInterbancariaSimulada`, el simulador del propio producto: contesta solo, en unos 30 segundos. Acá siempre aceptó el pago |
| Correos y avisos al teléfono | Proveedor local: no salió ninguno |
| Personas, saldos, grupos y turnos | Sintéticos. El saldo inicial, el sorteo, la cuenta de destino verificada y el vencimiento del ticket se cargaron por SQL |
| Archivos | MinIO de Bitnami, en lugar de la imagen que usa el servidor |
| Servicios, Kong, Kafka, PgBouncer y PostgreSQL | **Reales**, con los pedidos entrando por Kong |

## En qué no se parece al servidor de TEST
- **Memoria:** 16 GB en total, con un tope de 512 MB por servicio y 256 MB de Java. Con otros topes, el arranque y los tiempos cambian.
- **Disco:** la base es chica, el respaldo ocupa 5 MB. Los 0,5 s del respaldo y los 23 s del cambio de base van a ser más con los datos de TEST.
- **Procesador:** 4 núcleos, sin Coolify ni usuarios al lado.
- **Despliegue:** acá se levantó con Docker Compose y guiones, no con Coolify. No hay dominio, certificado ni red pública.
- **Imágenes:** los servicios del ensayo llevan los mismos programas, compilados con Gradle fuera de Docker. Las del Dockerfile real se construyeron para medir el tiempo, no se arrancaron.

## Tiempos en esta máquina
No es el servidor de TEST: sirven para comparar, no para prometer.

| Tramo | Tiempo |
|---|---|
| Compilar los 17 juntos con Gradle, sin Docker | 2 min 31 s |
| Las 17 imágenes con el Dockerfile real, de a una | 19 min: la primera 3 min 33 s, las demás de 42 a 82 s. Sin las webs ni la app |
| Canales de Kafka, de a 3 | 6 min 38 s |
| Respaldo · cambio de base | 0,5 s · 23 s, con una base chica |
| Arrancar los 17 y que el gateway los vea | 2 min 19 s |
| Corte de la ida · de la vuelta | 2 min 55 s · 2 min 59 s |

## A medias

Ninguna.

## Pendiente

Ninguno.

## Cómo repetirlo
```bash
S=<carpeta vacía fuera del repo> bash ensayo/repetir.sh <sha-de-test> <sha-de-dev> [VARIABLE=valor ...]
```
Hace todo: prepara, compila, base dos veces, ida, recorridos, vuelta y limpieza. Al final lista las líneas `MAL`. No arranca de 20:00 a 24:00 de Bolivia (condición 303). No conoce los recorridos que agregue la tercera tanda.

## Evidencia
Salidas en [`evidencia/`](./evidencia/) y guiones propios en [`ensayo/`](./ensayo/). El resto son los guiones de T1 y D1, sin cambios salvo los de «Desvíos».
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- **Las apps en un teléfono o un navegador.** Flutter no está en esta máquina: se comparó la versión de contrato, no se vio el cartel en pantalla.
- **Las webs** (backoffice, sitio y portal) y la app web: ni construidas ni abiertas.
- **El banco, el QR y los correos reales.** Todo contra simuladores.
- **Coolify y el guion del servidor** (`reconstruir-si-cambio.sh`), y el volumen real de TEST.
- **Grafana público**, que va aparte y no se publica en este pase.
- **Reversas**, la compra que vence sin entregarse y la recuperación de una entrega detenida.

## Desvíos del plan
- La entrega automática se encendió un rato en cada versión para poder pagar un turno, y se apagó. El pase corrió con ella apagada, como manda la guía.
- El sorteo, las cuentas de destino verificadas y el saldo inicial se sembraron por SQL. El vencimiento del ticket también se adelantó por SQL. El resto pasó por Kong.
- Corté la creación de canales de a uno, que era lenta, y la retomé de a 3. No hay un tiempo completo de a uno.
- El guion de T1 que repite la semilla de impuestos necesitó el `search_path`.
- Para construir con el Dockerfile real se cambió solo la imagen base, por una igual con el certificado y el proxy de esta máquina.

- En el montaje de servidor van simulados Coolify, `systemctl`, la publicación de la app y la construcción de imágenes, y el reloj de Bolivia va 9 horas atrás. `preparar` no puede dar SEGUIR con datos sintéticos: su estado se anotó a mano para seguir con `cerrar`.

- Al correr `comprobar`, un bloque de la guía consultó el entorno real, porque trae su dirección fija. Fueron lecturas públicas sin sesión; no se escribió nada. El montaje ahora contesta eso localmente y rechaza las demás direcciones de afuera, salvo la API pública de GitHub.

## Riesgos residuales
- Dos mensajes quedaron en colas de error con la versión **vieja**: `transparencia` corría sin su cuenta de servicio en este ensayo. Con la nueva no cayó ninguno más.
- Si cambia el commit final, vale lo ensayado menos lo que toque la diferencia.

## Decisiones y ambigüedades
- Ninguna abierta. Encender la entrega automática en TEST sigue siendo decisión de la orquestadora y del usuario (paso 8-D).


## Segunda pasada (27/12), guiones `489fa6b9b`, código `33248b721`

| Etapa | Resultado | Salida |
|---|---|---|
| preparar | 4 PARAR: CI completa pendiente, fichas sin cargar y datos sintéticos. El 3-B dio SEGUIR (537 tablas; 18 s y 17 s) | — |
| cerrar | SEGUIR, 12 s. Antes frenó bien por disco (38 GB de 40) | [salida](./evidencia/servidor2-cerrar.txt) |
| desplegar | SEGUIR, 214 s, sin construir imágenes | [salida](./evidencia/servidor2-desplegar.txt) |
| comprobar | 13 de 14; el otro PARAR era de restos en Kafka del montaje, y `reprocesar` lo resolvió | [salida](./evidencia/servidor2-comprobar.txt) |
| confirmar | 2 PARAR, iguales en el respaldo de antes del pase (datos sintéticos) | [salida](./evidencia/servidor2-confirmar.txt) |
| abrir | SEGUIR | [salida](./evidencia/servidor2-abrir.txt) |
| volver, con el vigía | Ausente y cortado: PARAR sin tocar la base. Sano: SEGUIR en 198 s | [salida](./evidencia/servidor2-volver.txt) |

Comparación de `volver` contra el respaldo (537 tablas, funciones, secuencias y restricciones): las restricciones son las mismas (cambia cómo se imprimen), hay actividad posterior de los servicios, y las semillas de la versión vieja agregan 2 impuestos y 1 umbral por correr en un día distinto.

Hecho a mano o simulado en esta pasada: estados de `preparar`, `canales`, `comprobar` y `confirmar` anotados a mano; fichas de 3 administradores sintéticos; la persona que lee la alarma; el paso 7-B; la marca de pase en curso repuesta para probar `volver` después de `abrir`.

## Cadena definitiva (27/12), guiones `45ece9bdf`, código `4d162bbba`

Instalados como en el paso 1 de la hoja, sin copia arreglada. Salidas en `evidencia/final-*.txt`.

| Etapa | Resultado | Tiempo |
|---|---|---|
| preparar | 3 PARAR: CI sin corrida; libro y fondos de garantía (datos sintéticos). Piezas, colas y «Qué cargar» SEGUIR; 3-B 22 s + 22 s | 399 s |
| canales / cerrar | SEGUIR | 12 s / 13 s |
| desplegar | SEGUIR, sin PARAR falso por reinicios ni detenidos | 170 s (construir imágenes: 19 min) |
| comprobar | SEGUIR; 1 AVISAR: la línea de precalentamiento de `grupos` no estaba todavía | 383 s |
| redespliegue / confirmar | SEGUIR; las 22 filas de dinero viejas salen AVISAR | 105 s / 176 s |
| abrir | SEGUIR | 1 s |
| volver, con el vigía andando | respaldo ausente y cortado: PARAR sin tocar la base; sano: SEGUIR | 185 s |

- **Fila de dinero nueva** (guiones `36baec7d9`, `evidencia/servidor3-confirmar-fila-nueva.txt`): con la misma cantidad de filas, una cuota con otra diferencia hizo que `confirmar` dijera PARAR, y fue su único PARAR; repuesta, SEGUIR. El archivo de la consulta y ese bloque no cambiaron después.
- **Defecto encontrado y corregido por la orquestadora:** `reinicios()` pedía `{{.Id}}` a `docker inspect` y perdía los contenedores sin control de salud (daba PARAR falso en «Topes»).
- **Volver:** 537 tablas; difieren solo tablas de eventos, candados de tareas y actividad de ingreso posteriores al respaldo. El vigía no reinició nada; avisó 12 veces `sin_consumidor`.
- **Ida y vuelta de la app:** corrida con `15ecc5a55`. `4d162bbba` no cambia ningún archivo fuera de `docs/`, así que no se repitió.

**Hecho a mano, por ser el montaje:** `preparar` anotado como SEGUIR; alarma leída y paso 7-B simulados; `CRIBADO_DOBLE_DISPONIBLE` y `CRIBADO_LISTAS_SIMULADAS` cargadas.

**No cubierto:** `cuentas` y `correo` en esta corrida; el CI; Coolify real, el servidor de TEST y sus datos; construir imágenes dentro de `desplegar`.

