# Plan para actualizar Kafka y Spring Boot

Condición de producción, no de TEST. **Sin fecha ni responsable: los define el usuario.** No se cambió ninguna versión.
Son dos trabajos separados, y Kafka va primero: es más chico y no depende del otro. Ninguno se mezcla con el pase.

## 1. Kafka del servidor: de 3.7 a 4.2

| | Hoy | Destino |
|---|---|---|
| Servidor | `confluentinc/cp-kafka:7.7.1` | `confluentinc/cp-kafka:8.2.5` |
| Cliente de los servicios | `kafka-clients` 3.9.2 | Sin cambios en este paso. Kafka 4 admite clientes desde 2.1 |

**Por qué esa imagen.** Conserva usuario, carpetas, variables y comandos, así que cambia una línea y los guiones siguen valiendo. Confluent
numera distinto, por eso comprobé el arreglo en el código: de las 557 clases de protocolo que la versión corregida 4.2.2 cambió, las 557 son
idénticas en 8.2.5. OSV no lista avisos para Kafka 4.2.2.

**Por qué en un solo salto.** La guía oficial lo admite desde cualquier versión 3.3 o superior sin ZooKeeper, y la nuestra ya funciona así.

**Estado:** cambio preparado en la rama `claude/d1-pases-20261225-h6`, **sin PR**. Va entre TEST y producción.

**Ensayado**

- Con `apache/kafka:4.2.2` y pocos datos: conserva mensajes y posición de lectura, y se puede volver a 7.7.1.
- Con `cp-kafka:8.2.5`: el control de salud da sano y `kafka_estado.py`, que habla el protocolo a mano, pasa su prueba sin fallos.
- Con los 17 servicios y 370 tópicos: subir, volver y subir otra vez, sin perder mensajes ni posiciones y sin reinicios. Con 8.2.5 se
  republicaron 467 eventos: todos leídos, ninguno en colas de error, y el mayor igual (`evidencia/kafka-17-servicios.txt`).
- PR preparado y **sin abrir**: rama `-h6`, texto en `pr-kafka.md`.

**Pasos en el servidor**

1. Copia del volumen de Kafka, con el servicio detenido.
2. Cambiar la imagen en el archivo que ya está en el servidor. No reemplazarlo por el del repositorio.
3. Levantar solo Kafka y comparar tópicos, mensajes y posición de cada lector.
4. Una semana de uso normal en TEST. **Hasta acá se puede volver** a la imagen anterior.
5. Recién entonces, el paso final (`kafka-features upgrade --release-version 4.2`). **Después no se vuelve**, salvo con la copia.

**Además, sin esperar a la versión:** comprobar en el servidor que el puerto de Kafka no sea alcanzable desde internet.
**Riesgo:** medio. Si se pierde el volumen se pierden avisos entre servicios que todavía no se leyeron, incluidos asientos.

## 2. Spring Boot: de 3.5.16 a 4.x

La línea 3.5 no tiene arreglo publicado, así que hay que cambiar de línea. Hoy existen 4.1.4 y 4.2.1 en Maven Central.
Sugiero **4.1.4**: ya tiene cuatro correcciones y supera el mínimo con el arreglo de Spring Boot (4.1.3). Hay que confirmar que
traiga Spring 7.0.9 o superior, Spring Security 7.1.3 o superior y Kafka 4.2.2 o superior.

| Qué cambia | Alcance | Riesgo |
|---|---|---|
| Spring Framework 7 y Security 7 | Los 17 servicios y `plataforma/` | Alto: autenticación y permisos |
| Jackson 3, con otros nombres de paquete | 148 archivos usan hoy `com.fasterxml` o `javax` | Alto: puede cambiar cómo se escribe un importe o una fecha |
| Cliente de Kafka 4 | Todo lo que publica o lee mensajes | Medio |
| Generador de contratos, ShedLock, Resilience4j | `buildSrc` y catálogo de versiones | Medio: `main` ya se rompió por subir el generador |

**Pasos**

1. Rama propia. Primero `plataforma/` y un servicio sin plata, por ejemplo `auditoria`.
2. Sumar los demás de a uno. `identidad` y `nucleo-financiero`, al final y con revisión de seguridad.
3. Pruebas que no pueden faltar: la suite entera con los roles reales de la base; los importes y fechas de cada contrato, comparados
   byte a byte entre versiones; un servicio viejo y uno nuevo hablándose; y `ensayo/todo.sh`.
4. Quitar las excepciones de `.github/osv-scanner.toml` y `.trivyignore`, y ver el CI en verde sin ellas.

**Vuelta atrás:** solo código, si la rama no cambia el esquema. Conviene que no lo cambie.
**Fecha límite real: 2027-01-24.** Ese día vencen las excepciones y el CI frena todos los PR de Java.

## Lo que necesita definir el usuario

1. Quién hace cada una y para cuándo.
2. Si producción beta, con pagos simulados, puede abrir antes de Spring Boot 4. Sugiero que sí, con Kafka ya actualizado.

Fuentes: guía de actualización de Kafka 4.2 (kafka.apache.org), Maven Central, Docker Hub y `api.osv.dev`, consultadas el 2026-12-25.
