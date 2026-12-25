package bo.aportaya.identidad.socios;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.puertos.CorreoDeCuenta;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** El doble del correo: guarda lo que se habria enviado (seguro entre hilos para la prueba concurrente). */
final class CorreoEnMemoria implements CorreoDeCuenta {
    final List<String> enlaces = Collections.synchronizedList(new ArrayList<>());
    final List<String> destinos = Collections.synchronizedList(new ArrayList<>());
    /** R0-H4 · por que canal salio cada correo: «SOCIO» (portal de socios) u «OPERADOR:<alcance>» (backoffice). */
    final List<String> canales = Collections.synchronizedList(new ArrayList<>());

    /** E7 · a quien ya entraba con su clave se le avisa, sin enlace de credencial. */
    final List<String> avisos = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void enviarInvitacion(String destino, String enlace, AlcanceDeCuenta alcance, Duration vigencia) {
        destinos.add(destino);
        enlaces.add(enlace);
        canales.add("OPERADOR:" + alcance);
    }

    @Override
    public void enviarInvitacionDeSocio(String destino, String enlace, Duration vigencia) {
        destinos.add(destino);
        enlaces.add(enlace);
        canales.add("SOCIO");
    }

    @Override
    public void enviarAvisoDeSocio(String destino, String urlDelPortal) {
        avisos.add(destino + " " + urlDelPortal);
    }

    String ultimoToken() {
        String enlace = enlaces.get(enlaces.size() - 1);
        return enlace.substring(enlace.indexOf("#token=") + "#token=".length());
    }
}
