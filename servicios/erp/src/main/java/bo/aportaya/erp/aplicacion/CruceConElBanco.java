package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.CruceDeBanco;
import bo.aportaya.erp.dominio.CruceDeBanco.Candidato;
import bo.aportaya.erp.dominio.ExtractoCargado;
import bo.aportaya.erp.dominio.ExtractoDeBanco;
import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.ExtractosDeEmpresaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cruce del extracto con el mayor de la empresa: se carga el archivo una vez y se consulta la propuesta. */
@Service
public class CruceConElBanco {

    private static final int REINTENTAR_EN_SEGUNDOS = 60;

    private final Datos datos;
    private final ExtractosDeEmpresaRepositorio extractos;
    private final LibroContable libro;
    private final int diasDeTolerancia;
    private final int maximoDeLineas;

    public CruceConElBanco(
            Datos datos,
            ExtractosDeEmpresaRepositorio extractos,
            LibroContable libro,
            @Value("${aportaya.erp.cruce.dias-de-tolerancia}") int diasDeTolerancia,
            @Value("${aportaya.erp.cruce.maximo-de-lineas}") int maximoDeLineas) {
        this.datos = datos;
        this.extractos = extractos;
        this.libro = libro;
        this.diasDeTolerancia = diasDeTolerancia;
        this.maximoDeLineas = maximoDeLineas;
    }

    @Transactional
    public Cargado cargar(String moneda, String contenido, ContextoSesion ctx) {
        var lineas = ExtractoDeBanco.leer(contenido, maximoDeLineas);
        var huella = huella(moneda + "\n"
                + String.join("\n", contenido.replace("\uFEFF", "").strip().split("\\R")));
        var id = datos.conContexto(ctx, dsl -> extractos.cargar(dsl, moneda, huella, lineas, ctx.usuarioId()))
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(106, 9), "Ese archivo ya se habia cargado."));
        return new Cargado(id, lineas.size());
    }

    @Transactional(readOnly = true)
    public List<ExtractoCargado> cargados(ContextoSesion ctx) {
        return datos.conContexto(ctx, extractos::ultimos);
    }

    /** Sin el mayor no se propone nada (falla cerrado): proponer solo con documentos daria por sentado que no hay asientos. */
    @Transactional(readOnly = true)
    public Cruce cruce(UUID extractoId, ContextoSesion ctx) {
        var extracto = datos.conContexto(ctx, dsl -> extractos.uno(dsl, extractoId))
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(106, 11), "Ese extracto no existe."));
        var desde = extracto.desde().minusDays(diasDeTolerancia);
        var hasta = extracto.hasta().plusDays(diasDeTolerancia);
        var banco = libro.bancoPropio(extracto.moneda(), desde, hasta)
                .filter(b -> !b.truncado())
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(106, 10),
                        "No se pudo leer el mayor completo; probá de nuevo o cargá un extracto de menos dias.",
                        REINTENTAR_EN_SEGUNDOS));
        var mayor = banco.movimientos().stream()
                .map(m -> {
                    var ingreso = m.debe().signum() > 0;
                    return new Candidato(
                            "ASIENTO",
                            m.asientoId(),
                            m.fecha(),
                            ingreso ? "INGRESO" : "EGRESO",
                            ingreso ? m.debe() : m.haber(),
                            null);
                })
                .toList();
        var resultado = datos.conContexto(
                ctx,
                dsl -> CruceDeBanco.cruzar(
                        extractos.lineas(dsl, extractoId),
                        mayor,
                        extractos.documentos(dsl, extracto.moneda(), desde, hasta),
                        diasDeTolerancia));
        return new Cruce(extracto, banco.saldoInicial(), banco.saldoFinal(), resultado);
    }

    private static String huella(String texto) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    public record Cargado(UUID extractoId, int lineas) {}

    public record Cruce(
            ExtractoCargado extracto,
            java.math.BigDecimal saldoInicial,
            java.math.BigDecimal saldoFinal,
            CruceDeBanco.Resultado resultado) {}
}
