# Los 13 avisos que llegarían a producción

Solo informe. No se tocó ninguna excepción ni versión. Comprobado el 2026-12-25 contra `api.osv.dev`, `.github/osv-scanner.toml`
y `.github/.trivyignore` de `dev`.

**En resumen:** son 13 pares de paquete y aviso, de 11 avisos distintos. Los 11 tienen excepción vigente, que **vence el 2027-01-24**.
En nuestros servicios no encontré forma de explotar los críticos desde afuera. El riesgo que nadie cubre está en el **servidor de
Kafka**, no en los servicios.

## Críticos

| Aviso | Dónde | Qué necesita para explotarse | ¿Lo usamos? | Versión corregida |
|---|---|---|---|---|
| CVE-2026-111115 y CVE-2026-111108 | `kafka-clients` 3.9.2 | Que quien envía mensajes de Kafka sea malicioso | Los servicios solo hablan con nuestro broker, en la red interna. Ver «Broker» | 4.2.2 o 4.3.2 |
| CVE-2026-59414 (dos paquetes) | Spring Boot 3.5.16 | Usar `EndpointRequest` o `PathRequest` | No: 0 usos | 4.0.10 o 4.1.3; en 3.5, sin arreglo publicado |
| CVE-2026-59313 | `spring-webmvc` 6.2.19 | SSE con el framework funcional | No: 0 usos | 7.0.9 |
| CVE-2026-47890 | `spring-webmvc` 6.2.19 | SSE con fragmentos de vistas | No: 0 usos | 7.0.9 |
| CVE-2026-47884 | `spring-webmvc` 6.2.19 | `XsltView` | No: 0 usos | 7.0.9 |

Son 7 filas de OSV y 6 avisos distintos. «0 usos» es una búsqueda en `src/main` de `servicios/` y `plataforma/`; un control de CI
(`SpringSinSuperficieVulnerableBarridoTest`) falla si aparecen.

## Altos y medios

| Aviso | Nivel | ¿Lo usamos? |
|---|---|---|
| CVE-2026-59282, ligado de datos | Alto | No: 0 usos de `@ModelAttribute`, `DataBinder` o `BeanWrapper` |
| CVE-2026-47889, cookies en Jetty | Alto | No: ningún lockfile trae Jetty ni WebFlux |
| CVE-2026-59276, comparación de tiempo no constante (dos paquetes) | Medio | Sin confirmar: la excepción misma dice que no se pudo leer la lista completa de componentes |
| CVE-2026-59273, `ELRequestMatcher` | Medio | No: 0 usos |
| CVE-2026-59281, `EscapedErrors` | Medio | No: 0 usos |

## Broker de Kafka: abierto y sin excepción

`despliegue/host/infra-compose.yml` levanta `confluentinc/cp-kafka:7.7.1`, que trae Kafka 3.7. Ahí los dos avisos de Kafka sí
aplican de lleno: afectan al servidor, **antes de autenticar**, y el nuestro escucha sin autenticación (`PLAINTEXT`).

- **Qué podría pasar:** cualquier contenedor comprometido de la red interna puede dejarlo sin memoria. Se frenan los avisos entre
  servicios, incluidos los asientos de las entregas. No permite leer ni cambiar plata.
- **Desde internet no se llega:** el archivo no publica el puerto. No pude comprobarlo en el servidor.
- **OSV-Scanner y Trivy no lo ven**, porque miran nuestras dependencias e imágenes, no las de la infraestructura.
- **Salida:** pasar a una imagen con Kafka 4.2.2 o 4.3.2, ensayándolo aparte. No conviene mezclarlo con este pase.

## Sugerencia

- **TEST:** no frena.
- **Producción beta, con pagos simulados:** aceptable si el usuario conoce el riesgo del broker y hay fecha para actualizarlo.
- **Dinero real:** antes, Spring Boot 4 y Kafka 4.2.2 o superior. El 2027-01-24 vence todo y el CI vuelve a frenar.
