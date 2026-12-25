# Plan para actualizar Kafka y Spring Boot

Condición de producción, no de TEST. **Sin fecha ni responsable: los define el usuario.** No se cambió ninguna versión.
Son dos trabajos separados, y Kafka va primero: es más chico y no depende del otro. Ninguno se mezcla con el pase.

## 1. Kafka del servidor: de 3.7 a 4.2.2

| | Hoy | Destino |
|---|---|---|
| Servidor | `confluentinc/cp-kafka:7.7.1` | `apache/kafka:4.2.2`, imagen oficial con los dos arreglos |
| Cliente de los servicios | `kafka-clients` 3.9.2 | Sin cambios en este paso. Kafka 4 admite clientes desde 2.1 |

**Por qué se puede en un solo salto:** la guía oficial admite pasar a 4.2 desde cualquier versión 3.3 o superior sin ZooKeeper, y la
nuestra ya funciona así.

**Ensayado en Docker** con un tópico, 10 mensajes y un lector por la mitad:

- 4.2.2 arrancó con los datos de 7.7.1 y conservó los 10 mensajes y la posición del lector (4 leídos, 6 por leer).
- Se pudo volver a 7.7.1 sobre los mismos datos, porque no se corrió el paso final.

**Pasos**

1. Copia del volumen de Kafka, con el servicio detenido.
2. Cambiar la imagen. Revisar carpeta de datos, usuario y variables: las dos imágenes no son iguales. Los guiones llaman
   `kafka-topics`; en la imagen de Apache es `/opt/kafka/bin/kafka-topics.sh`. Afecta a `crear-topicos.sh` y a la guía.
3. Arrancar, y comparar cantidad de tópicos, mensajes y atraso de cada lector.
4. Una semana de uso normal en TEST. **Hasta acá se puede volver.**
5. Recién entonces, el paso final (`kafka-features.sh upgrade --release-version 4.2`). **Después no se vuelve**, salvo con la copia.

**Falta ensayar:** los 369 tópicos con los 17 servicios, el tópico de revocaciones, `kafka_estado.py` y el vigía.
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
