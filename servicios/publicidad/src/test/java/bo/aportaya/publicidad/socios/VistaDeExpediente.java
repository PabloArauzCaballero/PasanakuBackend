package bo.aportaya.publicidad.socios;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio.Cuenta;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** La ficha SINTETICA que devuelven los dobles de las pruebas web del expediente. */
final class VistaDeExpediente {

    private VistaDeExpediente() {}

    static ExpedientesDeSocio.Vista vista() {
        var ahora = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);
        return new ExpedientesDeSocio.Vista(
                new Ficha(
                        ExpedienteDeSocioWebTest.SOCIO,
                        "Comercio de prueba",
                        "1234567",
                        "SEPREC-1",
                        "Calle de prueba 1",
                        "POSTULADO",
                        null,
                        UUID.randomUUID(),
                        "BORRADOR",
                        null,
                        null,
                        false,
                        null,
                        Sesiones.USUARIO,
                        null,
                        ahora,
                        3,
                        "Comercio",
                        "contacto@ejemplo.bo",
                        null),
                List.of(),
                Optional.of(Cuenta.leida("****4321", "PENDIENTE")),
                List.of("DOCUMENTO_NIT", "CRIBADO"),
                true,
                true,
                Optional.empty(),
                Optional.empty(),
                List.of(new BeneficiarioFinal(
                        UUID.randomUUID(),
                        "Persona Duena",
                        "1234567",
                        BeneficiarioFinal.Criterio.PARTICIPACION,
                        new java.math.BigDecimal("60.00"),
                        false,
                        null)),
                "20",
                Optional.empty(),
                "DOCUMENTOS",
                true,
                List.of());
    }
}
