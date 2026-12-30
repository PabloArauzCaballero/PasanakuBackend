package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * DOBLE DECLARADO de {@link FuenteDeListas} (regla 65; ambiguedad A2-11 del plan de la Ola 2).
 *
 * <p>No hay todavia tabla de registros de las listas restrictivas: los datasets se importan desde su fuente (regla
 * 97.5.3) en un trabajo que no es de este lote. Hasta entonces este doble entrega registros SINTETICOS de la
 * configuracion ({@code cumplimiento.cribado.doble.*}) y deja su version en {@code versiones_listas}: cualquier cribado
 * hecho contra el doble se reconoce como tal en la base. Los tres niveles del contrato (simulacion-65):
 * <ul>
 *   <li><b>aceptado</b>: una contraparte que no esta en los registros → SIN_COINCIDENCIA;
 *   <li><b>limite</b>: el mismo nombre con otra grafia (acentos, mayusculas, puntos) o con una letra de diferencia, o
 *       el mismo NIT → COINCIDENCIA_POTENCIAL;
 *   <li><b>invalido</b>: {@code disponible = false}, o se consulta al nombre inventado {@code sinRespuesta} →
 *       {@link FuenteDeListas.ListasNoDisponibles}: el cribado falla cerrado y no se registra. El nombre permite probar la
 *       fuente caida en TEST sin volver a desplegar.
 * </ul>
 *
 * <p>NO es un bean por si mismo (R0-H2): lo instala {@link ConfiguracionDeFuenteDeListas} SOLO con
 * {@code cumplimiento.cribado.doble.habilitado=true} (variable {@code CRIBADO_LISTAS_SIMULADAS}). Sin ella la fuente es {@link FuenteDeListasNoConfigurada}, que falla cerrado: un doble nunca da por limpia a una
 * empresa real (regla 65.4.3).
 */
public class FuenteDeListasDoble implements FuenteDeListas {

    private final boolean disponible;
    private final String version;
    private final List<Cotejo.Registro> registros;
    private final NombreNormalizado sinRespuesta;

    public FuenteDeListasDoble(boolean disponible, String version, String registros, String sinRespuesta) {
        this.disponible = disponible;
        this.version = version;
        this.registros = leer(registros);
        this.sinRespuesta = NombreNormalizado.de(sinRespuesta);
    }

    @Override
    public Cotejo.Instantanea vigentes() {
        if (!disponible) {
            throw new ListasNoDisponibles("Las listas restrictivas no estan disponibles (doble declarado apagado)");
        }
        return new Cotejo.Instantanea(registros, version, true);
    }

    @Override
    public Cotejo.Instantanea vigentesPara(NombreNormalizado consultado) {
        if (!sinRespuesta.estaVacio() && sinRespuesta.equals(consultado)) {
            throw new ListasNoDisponibles("Las listas simuladas hacen de fuente caida para este nombre inventado");
        }
        return vigentes();
    }

    static List<Cotejo.Registro> leer(String crudo) {
        List<Cotejo.Registro> lista = new ArrayList<>();
        if (crudo == null || crudo.isBlank()) {
            return lista;
        }
        for (String entrada : crudo.split(";")) {
            if (entrada.isBlank()) {
                continue;
            }
            String[] partes = entrada.split("\\|", -1);
            String documento = partes.length > 1 ? partes[1].trim() : "";
            String nacimiento = partes.length > 2 ? partes[2].trim() : "";
            lista.add(new Cotejo.Registro(
                    NombreNormalizado.de(partes[0]),
                    DocumentoNormalizado.de(documento),
                    nacimiento.isEmpty() ? null : LocalDate.parse(nacimiento)));
        }
        return lista;
    }
}
