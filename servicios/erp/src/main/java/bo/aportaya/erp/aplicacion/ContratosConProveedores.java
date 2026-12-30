package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.AltaDeContrato;
import bo.aportaya.erp.dominio.ContratoRegistrado;
import bo.aportaya.erp.dominio.VigenciaDeContrato;
import bo.aportaya.erp.infraestructura.ContratosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Contratos con proveedores y su aviso de vencimiento (en pantalla; no envia notificaciones). */
@Service
public class ContratosConProveedores {

    private final Datos datos;
    private final ContratosRepositorio contratos;
    private final Reloj reloj;
    private final int diasDeAviso;
    private final int maximoDeLaLista;

    public ContratosConProveedores(
            Datos datos,
            ContratosRepositorio contratos,
            Reloj reloj,
            @Value("${aportaya.erp.contratos.dias-de-aviso}") int diasDeAviso,
            @Value("${aportaya.erp.contratos.maximo-de-la-lista}") int maximoDeLaLista) {
        this.datos = datos;
        this.contratos = contratos;
        this.reloj = reloj;
        this.diasDeAviso = diasDeAviso;
        this.maximoDeLaLista = maximoDeLaLista;
    }

    @Transactional(readOnly = true)
    public Lista lista(ContextoSesion ctx) {
        var hoy = LocalDate.ofInstant(reloj.ahora(), ZoneId.of("America/La_Paz"));
        var filas = datos.conContexto(ctx, dsl -> contratos.todos(dsl, maximoDeLaLista + 1));
        var items = filas.stream()
                .limit(maximoDeLaLista)
                .map(c -> new ConVigencia(
                        c,
                        VigenciaDeContrato.de(c.datos().inicio(), c.datos().fin(), c.reemplazado(), hoy, diasDeAviso),
                        (int) ChronoUnit.DAYS.between(hoy, c.datos().fin())))
                .toList();
        return new Lista(diasDeAviso, items, filas.size() > maximoDeLaLista);
    }

    @Transactional
    public UUID registrar(AltaDeContrato alta, ContextoSesion ctx) {
        if (alta.numero().isBlank() || alta.objeto().isBlank() || alta.fin().isBefore(alta.inicio())) {
            throw noAdmitido("Lleva numero, objeto y una fecha de fin igual o posterior a la de inicio.");
        }
        if ((alta.monto() == null) != (alta.moneda() == null)
                || (alta.monto() != null
                        && (alta.monto().signum() <= 0
                                || alta.monto().scale() > 2
                                || alta.monto().precision() - alta.monto().scale() > 12))) {
            throw noAdmitido("El monto es opcional; si va, es mayor que cero y con su moneda.");
        }
        try {
            return datos.conContexto(ctx, dsl -> {
                if (!contratos.esProveedor(dsl, alta.terceroId())) {
                    throw noAdmitido("Ese tercero no existe o no es un proveedor.");
                }
                return contratos.registrar(dsl, alta, ctx.usuarioId());
            });
        } catch (org.jooq.exception.DataAccessException | org.springframework.dao.DataAccessException e) {
            String texto = String.valueOf(e.getMessage());
            if (texto.contains("uq_contrato")) {
                throw new ErrorDeNegocio(
                        CodigoError.de(102, 18),
                        "Ese proveedor ya tiene un contrato con ese numero, o el anterior ya fue reemplazado.");
            }
            if (texto.contains("R-CTB-64")) {
                throw noAdmitido("Solo se reemplaza un contrato del mismo proveedor.");
            }
            throw e;
        }
    }

    private static ErrorDeNegocio noAdmitido(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(102, 17), motivo);
    }

    public record ConVigencia(ContratoRegistrado contrato, VigenciaDeContrato situacion, int diasParaVencer) {}

    public record Lista(int diasDeAviso, List<ConVigencia> items, boolean truncado) {}
}
