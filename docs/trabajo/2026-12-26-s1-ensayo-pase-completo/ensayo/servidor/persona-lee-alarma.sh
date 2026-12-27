#!/usr/bin/env bash
# SIMULA a la persona de Sistemas que ve la alarma de prueba en la campana y la marca como leida (unos 20 minutos).
AQUI=$(cd "$(dirname "$0")" && pwd); . "$AQUI/comun.sh"
for _ in $(seq 240); do q "update notificaciones.aviso_interno set leido_en=now() where titulo='Alarma: prueba de alarmas' and leido_en is null" >/dev/null 2>&1; sleep 5; done
