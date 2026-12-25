package bo.aportaya.plataforma.pruebas.seguridad;

import bo.aportaya.plataforma.pruebas.seguridad.PoliticaDeAcceso.ControlCompensatorio;
import java.util.LinkedHashMap;
import java.util.Map;

/** Las de recuperar la cuenta con revision de identidad (CU-09 §4b), aparte para que {@link PoliticaDeAcceso} se lea. */
final class RutasPublicasDeRecuperacion {

    private RutasPublicasDeRecuperacion() {}

    static Map<String, ControlCompensatorio> junto(Map<String, ControlCompensatorio> otras) {
        Map<String, ControlCompensatorio> todas = new LinkedHashMap<>(otras);
        todas.putAll(Map.ofEntries(
                Map.entry(
                        "pedirRecuperacionAsistida",
                        new ControlCompensatorio(
                                "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/CU09RecuperarConAyuda.java",
                                "pedidos\\.pedidosDelDiaA\\(",
                                "CU-09 §4b: quien perdio el telefono no tiene sesion; solo guarda un pedido, con tope por correo, y no toca la cuenta")),
                Map.entry(
                        "confirmarCorreoDeRecuperacion",
                        new ControlCompensatorio(
                                "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/CU09RecuperarConAyuda.java",
                                "pedidos\\.contarFallo\\(",
                                "CU-09 §4b: la credencial es el codigo del correo nuevo, con tope de intentos")),
                Map.entry(
                        "subirFotoDeRecuperacion",
                        new ControlCompensatorio(
                                "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/CU09RecuperarConAyuda.java",
                                "suyo\\(pedidos\\.ver\\(",
                                "CU-09 §4b: exige la credencial del pedido")),
                Map.entry(
                        "enviarRecuperacionAsistida",
                        new ControlCompensatorio(
                                "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/CU09RecuperarConAyuda.java",
                                "suyo\\(pedidos\\.paraActualizar\\(",
                                "CU-09 §4b: exige la credencial del pedido")),
                Map.entry(
                        "pedirCodigoDeRecuperacionAsistida",
                        new ControlCompensatorio(
                                "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/RecuperacionAsistidaRepositorio.java",
                                "espera_hasta <= ",
                                "CU-09 §4b: exige la credencial, las dos firmas del equipo y la espera cumplida"))));
        return Map.copyOf(todas);
    }
}
