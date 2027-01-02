"""Lo comun de los guiones de la matriz: pila local desechable, cuentas y plata sinteticas. Nunca un entorno compartido."""
import pathlib, sys, threading, uuid

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[2] / "2026-12-31-final-recorridos/guiones"))
from comun import c, ver, cierto, fin, preparar, clave_para, factor, evidencia  # noqa: E402,F401

PARTICIPANTES = {"USR000002": "+59171000002", "USR000003": "+59171000003"}


def persona(prep, codigo):
    """Sesion de una persona sembrada, con la contrasena de desarrollo."""
    clave_para(prep, codigo)
    return c.ingresar(PARTICIPANTES[codigo], prep["clave"], prep["huella"], etiqueta=codigo)[0]


def billetera(codigo):
    return c.uno("SELECT id FROM nucleo_financiero.cuenta_billetera WHERE usuario_id=(SELECT id FROM identidad.usuario "
                 f"WHERE codigo_publico='{codigo}') AND estado='ACTIVA' ORDER BY id LIMIT 1")


def a_la_vez(*actos):
    """Lanza los pedidos juntos y devuelve las respuestas en el mismo orden."""
    salida, freno = [None] * len(actos), threading.Barrier(len(actos))

    def corre(i):
        freno.wait()
        salida[i] = actos[i]()

    hilos = [threading.Thread(target=corre, args=(i,)) for i in range(len(actos))]
    [h.start() for h in hilos]
    [h.join() for h in hilos]
    return salida


def nueva():
    return str(uuid.uuid4())
