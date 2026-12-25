#!/usr/bin/env python3
"""Grupos de Kafka sin consumidor o con atraso creciente, SIN levantar una JVM.

    python3 kafka_estado.py --broker <ip>:9092 --estado <archivo.json> [--umbral 100] [--corridas 3]
        [--familia conversaciones-tiempo-real-]

Habla el protocolo de Kafka con la biblioteca estandar (ListGroups v0, DescribeGroups v0,
OffsetFetch v2, ListOffsets v1; validos en el 3.7 que trae cp-kafka 7.7.1, NO en 4.x sin revisar).
Solo lee. Sirve para UN broker: es coordinador de todos los grupos y lider de todas las particiones.
Se conecta por IP porque el nombre `kafka` solo resuelve dentro de la red de Docker.

Salida: una linea `ALERTA<tab>tipo<tab>grupo<tab>detalle` por problema. Codigo 0 si pudo revisar,
2 si no pudo hablar con el broker.

`--familia P`: grupos que nacen uno por instancia (P + hostname). Los viejos quedan vacios para
siempre; solo se avisa si NINGUNO de la familia tiene consumidor.
"""

import argparse
import json
import pathlib
import socket
import struct
import sys

PLAZO = 5.0


def texto(valor):
    datos = valor.encode()
    return struct.pack(">h", len(datos)) + datos


def lista(elementos):
    return struct.pack(">i", len(elementos)) + b"".join(elementos)


class Lector:
    def __init__(self, datos):
        self.datos, self.pos = datos, 0

    def _leer(self, formato):
        valor = struct.unpack_from(formato, self.datos, self.pos)[0]
        self.pos += struct.calcsize(formato)
        return valor

    def i16(self):
        return self._leer(">h")

    def i32(self):
        return self._leer(">i")

    def i64(self):
        return self._leer(">q")

    def cadena(self):
        largo = self.i16()
        if largo < 0:
            return None
        valor = self.datos[self.pos : self.pos + largo].decode("utf-8", "replace")
        self.pos += largo
        return valor

    def saltar_bytes(self):
        largo = self.i32()
        self.pos += max(largo, 0)

    def lista(self, elemento):
        return [elemento() for _ in range(max(self.i32(), 0))]


class Broker:
    def __init__(self, direccion):
        host, puerto = direccion.rsplit(":", 1)
        self.conexion = socket.create_connection((host, int(puerto)), PLAZO)
        self.conexion.settimeout(PLAZO)
        self.correlacion = 0

    def _exactos(self, n):
        datos = b""
        while len(datos) < n:
            parte = self.conexion.recv(n - len(datos))
            if not parte:
                raise ConnectionError("el broker cerro la conexion")
            datos += parte
        return datos

    def pedir(self, api, version, cuerpo):
        self.correlacion += 1
        mensaje = struct.pack(">hhi", api, version, self.correlacion) + texto("vigia") + cuerpo
        self.conexion.sendall(struct.pack(">i", len(mensaje)) + mensaje)
        largo = struct.unpack(">i", self._exactos(4))[0]
        lector = Lector(self._exactos(largo))
        if lector.i32() != self.correlacion:
            raise ConnectionError("respuesta que no corresponde al pedido")
        return lector

    def grupos(self):
        r = self.pedir(16, 0, b"")
        _comprobar(r.i16(), "ListGroups")
        return [g for g, tipo in r.lista(lambda: (r.cadena(), r.cadena())) if tipo in ("consumer", "")]

    def describir(self, grupos):
        """{grupo: (estado, miembros)}"""
        if not grupos:
            return {}
        r = self.pedir(15, 0, lista([texto(g) for g in grupos]))

        def miembro():
            r.cadena(), r.cadena(), r.cadena()
            r.saltar_bytes(), r.saltar_bytes()

        def grupo():
            error, nombre, estado = r.i16(), r.cadena(), r.cadena()
            r.cadena(), r.cadena()
            miembros = len(r.lista(miembro))
            _comprobar(error, f"DescribeGroups {nombre}")
            return nombre, (estado, miembros)

        return dict(r.lista(grupo))

    def confirmados(self, grupo):
        """{(topico, particion): offset} de todo lo que el grupo confirmo."""
        r = self.pedir(9, 2, texto(grupo) + struct.pack(">i", -1))
        salida = {}

        def particion(topico):
            numero, offset = r.i32(), r.i64()
            r.cadena()
            _comprobar(r.i16(), "OffsetFetch")
            if offset >= 0:
                salida[(topico, numero)] = offset

        def topico():
            nombre = r.cadena()
            r.lista(lambda: particion(nombre))

        r.lista(topico)
        _comprobar(r.i16(), f"OffsetFetch {grupo}")
        return salida

    def finales(self, particiones):
        """{(topico, particion): ultimo offset}; una particion que ya no existe se omite."""
        if not particiones:
            return {}
        topicos = {}
        for topico, numero in particiones:
            topicos.setdefault(topico, []).append(numero)
        cuerpo = struct.pack(">i", -1) + lista(
            [texto(t) + lista([struct.pack(">iq", n, -1) for n in ns]) for t, ns in topicos.items()]
        )
        r = self.pedir(2, 1, cuerpo)
        salida = {}

        def particion(topico):
            numero, error = r.i32(), r.i16()
            r.i64()
            offset = r.i64()
            if error == 0:
                salida[(topico, numero)] = offset

        def topico():
            nombre = r.cadena()
            r.lista(lambda: particion(nombre))

        r.lista(topico)
        return salida


def _comprobar(error, que):
    if error:
        raise ConnectionError(f"{que}: error {error} del broker")


def recoger(broker):
    """{grupo: {estado, miembros, atraso, particiones}} para todo grupo conocido."""
    descripcion = broker.describir(broker.grupos())
    salida = {}
    for grupo, (estado, miembros) in descripcion.items():
        confirmados = broker.confirmados(grupo)
        finales = broker.finales(list(confirmados))
        atraso = sum(max(finales[p] - o, 0) for p, o in confirmados.items() if p in finales)
        salida[grupo] = {"estado": estado, "miembros": miembros, "atraso": atraso, "particiones": len(confirmados)}
    return salida


def evaluar(grupos, anterior, umbral, corridas, familias):
    """(alertas, estado nuevo). Atraso creciente = sube `corridas` revisiones seguidas y supera `umbral`."""
    alertas, nuevo = [], {}
    familia_de = {g: next((f for f in familias if g.startswith(f)), None) for g in grupos}
    vivas = {familia_de[g] for g, d in grupos.items() if d["miembros"] > 0}
    avisadas = set()
    for grupo, d in sorted(grupos.items()):
        previo = anterior.get(grupo, {})
        familia = familia_de[grupo]
        creciendo = previo.get("creciendo", 0) + 1 if d["atraso"] > previo.get("atraso", d["atraso"]) else 0
        nuevo[grupo] = {"atraso": d["atraso"], "creciendo": creciendo}
        rebalanceando = d["estado"] in ("PreparingRebalance", "CompletingRebalance")
        if d["miembros"] == 0 and not rebalanceando:
            if familia is None:
                alertas.append(("sin_consumidor", grupo, f"estado {d['estado']}, atraso {d['atraso']}"))
            elif familia not in vivas and familia not in avisadas:
                avisadas.add(familia)
                alertas.append(("sin_consumidor", familia + "*", "ningun grupo de la familia tiene consumidor"))
            continue
        if creciendo >= corridas and d["atraso"] >= umbral:
            alertas.append(("atraso", grupo, f"atraso {d['atraso']} creciendo {creciendo} revisiones seguidas"))
    return alertas, nuevo


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--broker", required=True)
    p.add_argument("--estado", type=pathlib.Path, required=True)
    p.add_argument("--umbral", type=int, default=100)
    p.add_argument("--corridas", type=int, default=3)
    p.add_argument("--familia", action="append", default=[])
    p.add_argument("--detalle", action="store_true", help="imprime tambien todos los grupos")
    a = p.parse_args()
    try:
        grupos = recoger(Broker(a.broker))
    except (OSError, struct.error) as e:
        print(f"kafka_estado: no se pudo revisar {a.broker}: {e}", file=sys.stderr)
        return 2
    try:
        anterior = json.loads(a.estado.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        anterior = {}
    alertas, nuevo = evaluar(grupos, anterior, a.umbral, a.corridas, a.familia)
    a.estado.write_text(json.dumps(nuevo), encoding="utf-8")
    if a.detalle:
        for grupo, d in sorted(grupos.items()):
            print(f"GRUPO\t{grupo}\t{d['estado']}\tmiembros={d['miembros']}\tatraso={d['atraso']}")
    for tipo, grupo, detalle in alertas:
        print(f"ALERTA\t{tipo}\t{grupo}\t{detalle}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
