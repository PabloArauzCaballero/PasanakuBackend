package bo.aportaya.identidad;

import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Lo que comparten las pruebas del freno de ingreso (CU-04 §2a). */
abstract class BaseDelFrenoDeIngreso extends BaseDeClaveOlvidada {

    static final String MALA = "clave-de-otro-1";

    ResultadoDeAutenticacion entrar(String telefono, String clave, String huella, String ip, String codigo) {
        return servicio.execute(t -> ingreso.ejecutar(
                new EntradaAutenticacion(
                        telefono,
                        clave.toCharArray(),
                        huella,
                        "ANDROID",
                        ip,
                        "prueba",
                        UUID.randomUUID().toString(),
                        Optional.ofNullable(codigo),
                        false,
                        Duration.ofHours(8)),
                new PoliticaDeIntentos(5, Duration.ofMinutes(30))));
    }

    /** Lo que ve quien pregunta: codigo, mensaje y si le piden otro factor. */
    static String loQueSeVe(ResultadoDeAutenticacion r) {
        return r.codigo().map(c -> c.valor()).orElse("-") + "|" + r.mensaje() + "|" + r.requiereFactorAdicional() + "|"
                + r.dispositivoConfiable() + "|" + r.exitoso();
    }

    static String red(int i) {
        return "10." + (i / 250) + "." + (i % 250) + ".7";
    }
}
