#!/usr/bin/env python3
"""Receta de EJEC-3 para la nube SIN construir imágenes: corre los jars ya compilados
(`./gradlew :servicios:<s>:bootJar`) en `eclipse-temurin:21-jre`, con el MISMO entorno que
declara despliegue/compose/servicios.yml (generado por scripts/generar_compose.py).

No toca despliegue/: escribe un override a stdout.
  python3 override_jars.py identidad grupos ... > /tmp/override.yml
  docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml \
     -f /tmp/override.yml --profile todo up -d --no-build <servicios> gateway nginx
Diferencias con el despliegue real (declaradas): imagen JRE genérica en vez de la del
Dockerfile (sin capas ni librerías nativas de /app/nativo), sistema de archivos escribible,
healthcheck por /dev/tcp en vez de wget, heap acotado a 384m por servicio.
"""
import os
import sys

# Carpeta con <servicio>-cuenta-servicio-test.env (aprovisionar_cuentas_servicio_test.sh con
# SECRETOS_DIR). Sus valores van a `environment` porque servicios.yml los declara vacíos y
# `environment` le gana a `env_file`. El override resultante contiene secretos SINTÉTICOS:
# escribirlo fuera del repo.
SECRETOS = os.environ.get("SECRETOS_DIR", "")

RAIZ = "/home/user/PasanakuBackend"
servicios = sys.argv[1:]
print("services:")
for s in servicios + ["gateway"]:
    jar = (f"{RAIZ}/plataforma/gateway/build/libs/gateway-1.0.0.jar" if s == "gateway"
           else f"{RAIZ}/servicios/{s}/build/libs/{s}-1.0.0.jar")
    print(f"""  {s}:
    image: eclipse-temurin:21-jre
    read_only: false
    volumes:
      - {jar}:/app/app.jar:ro
    entrypoint: ["java", "-Xmx384m", "-XX:+UseSerialGC", "-Djava.security.egd=file:/dev/urandom", "-jar", "/app/app.jar"]
    healthcheck:
      test: ["CMD-SHELL", "bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf \\"GET /actuator/health/readiness HTTP/1.0\\\\r\\\\n\\\\r\\\\n\\" >&3 && grep -q \\"200\\" <&3' || exit 1"]
      interval: 10s
      timeout: 5s
      retries: 40
      start_period: 60s""")
    archivo = os.path.join(SECRETOS, f"{s}-cuenta-servicio-test.env")
    if SECRETOS and os.path.exists(archivo):
        print("    environment:")
        for linea in open(archivo):
            linea = linea.strip()
            if linea and not linea.startswith("#") and "=" in linea:
                k, v = linea.split("=", 1)
                print(f"      {k}: {v.strip().strip(chr(34))!r}".replace("'", '"'))
