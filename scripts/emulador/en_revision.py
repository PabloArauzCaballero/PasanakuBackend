#!/usr/bin/env python3
"""Deja la recarga que está esperando como cobrada y sin acreditar, SOLO en la base desechable de la pila local.
El proveedor de prueba no sabe cobrar sin acreditar: este registro hace de ese cobro."""
import subprocess, sys

SQL = ("INSERT INTO nucleo_financiero.recarga_sin_acreditar (id, orden_recarga_id, cuenta_billetera_id, "
       "transaccion_proveedor, monto, moneda, motivo, estado, pagada_en, recibida_en) "
       "SELECT gen_random_uuid(), id, cuenta_billetera_id, 'sintetica-' || left(id::text, 8), monto_bruto, moneda, "
       "'LIMITE_SUPERADO', 'PENDIENTE', now(), now() FROM nucleo_financiero.orden_recarga "
       "WHERE estado = 'PENDIENTE' ORDER BY solicitada_en DESC LIMIT 1 RETURNING monto")
PG = ["docker", "exec", "-i", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-X", "-q", "-tA",
      "-v", "ON_ERROR_STOP=1"]
r = subprocess.run(PG + ["-c", SQL], capture_output=True, text=True)
print("PREPARAR|EN-REVISION|" + (r.stdout.strip() or "ninguna orden esperando: " + r.stderr.strip()))
sys.exit(0 if r.returncode == 0 and r.stdout.strip() else 1)
