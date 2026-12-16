package com.atlas.atlas_backend.notification;

import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.funcion.Funcion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class EmailService {

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    @Lazy
    private EmailService self;

    @Async
    public void sendProvisionalPassword(String to, String provisionalPassword) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject("Tu contraseña provisoria");
        message.setText("Hola,\n\nTu nueva contraseña provisoria es: " + provisionalPassword +
                "\n\nPor favor ingrese a la página y cambiela en 24 hs.\n\nSaludos cordiales,\nAtlas");
        mailSender.send(message);
    }

    @Async
    public void sendWelcomeAdminGlobal(String to, String provisionalPassword) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject("Bienvenido a Atlas - Administrador Global");
        message.setText("Hola,\n\nHas sido registrado como Administrador Global en el sistema Atlas.\n\n" +
                "Tu contraseña provisoria es: " + provisionalPassword +
                "\n\nPor favor, ingresa al sistema y cambia tu contraseña (tienes 24 horas antes de que expire).\n\nSaludos cordiales,\nAtlas");
        mailSender.send(message);
    }

    @Async
    public void sendWelcomeAdminUnidad(String to, String provisionalPassword) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject("Bienvenido a Atlas - Administrador de Unidad");
        message.setText("Hola,\n\nHas sido registrado como Administrador de Unidad en el sistema Atlas.\n\n" +
                "Tu contraseña provisoria es: " + provisionalPassword +
                "\n\nPor favor, ingresa al sistema y cambia tu contraseña (tienes 24 horas antes de que expire).\n\nSaludos cordiales,\nAtlas");
        mailSender.send(message);
    }

    @Async
    public void sendWelcomeAuditor(String to, String provisionalPassword) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject("Bienvenido a Atlas - Auditor");
        message.setText("Hola,\n\nHas sido registrado como Auditor en el sistema Atlas.\n\n" +
                "Tu contraseña provisoria es: " + provisionalPassword +
                "\n\nPor favor, ingresa al sistema y cambia tu contraseña (tienes 24 horas antes de que expire).\n\nSaludos cordiales,\nAtlas");
        mailSender.send(message);
    }

    @Async
    public void sendWelcomeDocente(String to, String provisionalPassword) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject("Bienvenido a Atlas - Docente");
        message.setText("Hola,\n\nHas sido registrado como Docente en el sistema Atlas.\n\n" +
                "Tu contraseña provisoria es: " + provisionalPassword +
                "\n\nPor favor, ingresa al sistema y cambia tu contraseña (tienes 24 horas antes de que expire).\n\nSaludos cordiales,\nAtlas");
        mailSender.send(message);
    }

    @Async
    public void sendDesignacionNotification(String to, String resolucion, LocalDate fechaInicio, LocalDate fechaFin) {
        if (to == null || to.isBlank()) {
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(to);
            message.setSubject("Atlas - Notificación de Designación Aprobada");
            String vigenciaFin = (fechaFin != null) ? fechaFin.toString() : "Sin fecha de finalización definida";
            message.setText("Hola,\n\nSe ha registrado y aprobado tu designación docente en el sistema Atlas.\n\n" +
                    "Número de Resolución: " + resolucion + "\n" +
                    "Fecha de Inicio: " + fechaInicio + "\n" +
                    "Fecha de Finalización: " + vigenciaFin + "\n\n" +
                    "Tu estado en el sistema ahora se encuentra Activo.\n\nSaludos cordiales,\nAtlas");
            mailSender.send(message);
        } catch (Exception e) {
            System.err.println("Error al enviar notificación de designación a " + to + ": " + e.getMessage());
        }
    }

    public void sendDesignacionCompletaNotification(String to, String resolucion, LocalDate fechaInicio,
            LocalDate fechaFin, Cargo cargo, List<Funcion> funciones) {
        if (to == null || to.isBlank()) {
            return;
        }
        String subject = "Atlas - Confirmación de Designación y Funciones Asignadas";
        String vigenciaFin = (fechaFin != null) ? fechaFin.toString() : "Sin fecha de finalización definida";
        StringBuilder body = new StringBuilder();
        body.append("Hola,\n\nSe ha completado y aprobado tu designación docente en el sistema Atlas.\n\n")
                .append("Número de Resolución: ").append(resolucion).append("\n")
                .append("Fecha de Inicio: ").append(fechaInicio).append("\n")
                .append("Fecha de Finalización: ").append(vigenciaFin).append("\n");

        if (cargo != null) {
            body.append("Cargo Código: ").append(cargo.getCodigo()).append("\n");
            if (cargo.getUnidad() != null) {
                body.append("Unidad Académica: ").append(cargo.getUnidad().getUnidadNombre()).append("\n");
            }
            if (cargo.getDedicacion() != null) {
                body.append("Dedicación: ").append(cargo.getDedicacion().getDedicacionNombre())
                        .append(" (").append(cargo.getDedicacion().getDedicacionHoras()).append(" hs)\n");
            }
            body.append("Horas Ocupadas: ").append(cargo.getHorasOcupadas()).append(" hs\n");
        }

        if (funciones != null && !funciones.isEmpty()) {
            body.append("\nFunciones asignadas:\n");
            for (Funcion funcion : funciones) {
                String materiaNombre = funcion.getMateria() != null ? funcion.getMateria().getNombre() : "-";
                body.append("- ").append(funcion.getNombre())
                        .append(" [").append(funcion.getTipo()).append("]")
                        .append(" - Materia: ").append(materiaNombre)
                        .append(" (").append(funcion.getHoras()).append(" hs)\n");
            }
        }

        body.append("\nTu estado en el sistema ahora se encuentra Activo.\n\nSaludos cordiales,\nAtlas");

        if (self != null) {
            self.sendPlainEmailAsync(to, subject, body.toString());
        } else {
            sendPlainEmailAsync(to, subject, body.toString());
        }
    }

    public void sendSolicitudLicenciaNotification(
            String to,
            String docenteNombreCompleto,
            String motivoNombre,
            LocalDate fechaInicio,
            LocalDate fechaFinEstim,
            Integer cantidadDias,
            String unidadNombre) {
        if (to == null || to.isBlank()) {
            return;
        }
        String subject = "Atlas - Nueva Solicitud de Licencia Pendiente";
        StringBuilder body = new StringBuilder();
        body.append("Hola,\n\nSe ha registrado una nueva solicitud de licencia pendiente de revisión en el sistema Atlas.\n\n")
                .append("Docente: ").append(docenteNombreCompleto != null ? docenteNombreCompleto : "-").append("\n");
        if (unidadNombre != null && !unidadNombre.isBlank()) {
            body.append("Unidad Académica: ").append(unidadNombre).append("\n");
        }
        body.append("Motivo: ").append(motivoNombre != null ? motivoNombre : "-").append("\n")
                .append("Fecha de Inicio: ").append(fechaInicio != null ? fechaInicio : "-").append("\n")
                .append("Fecha de Finalización Estimada: ").append(fechaFinEstim != null ? fechaFinEstim : "-").append("\n")
                .append("Cantidad de Días: ").append(cantidadDias != null ? cantidadDias : "-").append("\n\n")
                .append("Por favor, ingrese al sistema para revisar y aprobar o rechazar la solicitud.\n\nSaludos cordiales,\nAtlas");

        if (self != null) {
            self.sendPlainEmailAsync(to, subject, body.toString());
        } else {
            sendPlainEmailAsync(to, subject, body.toString());
        }
    }

    public void sendLicenciaAprobadaNotification(
            String to,
            String docenteNombreCompleto,
            String nroResolucion,
            String motivoNombre,
            LocalDate fechaInicio,
            LocalDate fechaFin,
            boolean aplicadaInmediatamente) {
        if (to == null || to.isBlank()) {
            return;
        }
        String subject = "Atlas - Solicitud de Licencia Aprobada";
        StringBuilder body = new StringBuilder();
        body.append("Hola")
                .append(docenteNombreCompleto != null && !docenteNombreCompleto.isBlank() ? " " + docenteNombreCompleto : "")
                .append(",\n\nTu solicitud de licencia ha sido aprobada en el sistema Atlas.\n\n")
                .append("Número de Resolución: ").append(nroResolucion != null ? nroResolucion : "-").append("\n")
                .append("Motivo: ").append(motivoNombre != null ? motivoNombre : "-").append("\n")
                .append("Fecha de Inicio: ").append(fechaInicio != null ? fechaInicio : "-").append("\n")
                .append("Fecha de Finalización: ").append(fechaFin != null ? fechaFin : "-").append("\n\n");
        if (aplicadaInmediatamente) {
            body.append("Tu estado en el sistema ha sido actualizado automáticamente a 'Licencia'.\n\n");
        } else {
            body.append("Tu estado en el sistema pasará automáticamente a 'Licencia' a partir de la fecha de inicio indicada.\n\n");
        }
        body.append("Ya podés consultar e imprimir tu comprobante de licencia desde el sistema.\n\nSaludos cordiales,\nAtlas");

        if (self != null) {
            self.sendPlainEmailAsync(to, subject, body.toString());
        } else {
            sendPlainEmailAsync(to, subject, body.toString());
        }
    }

    public void sendLicenciaRechazadaNotification(
            String to,
            String docenteNombreCompleto,
            String motivoNombre,
            LocalDate fechaInicio,
            LocalDate fechaFin,
            String motivoRechazo) {
        if (to == null || to.isBlank()) {
            return;
        }
        String subject = "Atlas - Solicitud de Licencia Rechazada";
        StringBuilder body = new StringBuilder();
        body.append("Hola")
                .append(docenteNombreCompleto != null && !docenteNombreCompleto.isBlank() ? " " + docenteNombreCompleto : "")
                .append(",\n\nTe informamos que tu solicitud de licencia ha sido rechazada.\n\n")
                .append("Motivo de Licencia: ").append(motivoNombre != null ? motivoNombre : "-").append("\n")
                .append("Fecha de Inicio: ").append(fechaInicio != null ? fechaInicio : "-").append("\n")
                .append("Fecha de Finalización Estimada: ").append(fechaFin != null ? fechaFin : "-").append("\n");
        if (motivoRechazo != null && !motivoRechazo.isBlank()) {
            body.append("Observación / Motivo de Rechazo: ").append(motivoRechazo.trim()).append("\n");
        }
        body.append("\nTu estado docente en el sistema permanece sin cambios.\n\nSaludos cordiales,\nAtlas");

        if (self != null) {
            self.sendPlainEmailAsync(to, subject, body.toString());
        } else {
            sendPlainEmailAsync(to, subject, body.toString());
        }
    }

    public void sendErrorDatoDocenteNotification(
            String to,
            String docenteNombreCompleto,
            Integer legajo,
            String campoEtiqueta,
            String valorActual,
            String descripcion,
            String reportadoPorNombre,
            String reportadoPorRol,
            List<String> unidadesNombres) {
        if (to == null || to.isBlank()) {
            return;
        }
        String campoLabel = (campoEtiqueta != null && !campoEtiqueta.isBlank()) ? campoEtiqueta : "Dato del docente";
        String subject = "Atlas - Alerta de Corrección de Dato Docente: " + campoLabel;
        StringBuilder body = new StringBuilder();
        body.append("Hola,\n\nSe ha reportado un error en los datos de un docente que requiere corrección en el sistema Atlas.\n\n")
                .append("Docente: ").append(docenteNombreCompleto != null && !docenteNombreCompleto.isBlank() ? docenteNombreCompleto : "-").append("\n")
                .append("Legajo: ").append(legajo != null ? legajo : "-").append("\n");
        if (unidadesNombres != null && !unidadesNombres.isEmpty()) {
            body.append("Unidad(es) Académica(s): ").append(String.join(", ", unidadesNombres)).append("\n");
        } else {
            body.append("Unidad(es) Académica(s): Sin unidad asignada\n");
        }
        body.append("Campo a corregir: ").append(campoLabel).append("\n")
                .append("Valor actual registrado: ").append(valorActual != null && !valorActual.isBlank() ? valorActual : "(Sin valor)").append("\n");
        if (descripcion != null && !descripcion.isBlank()) {
            body.append("Observación / Detalle: ").append(descripcion.trim()).append("\n");
        }
        body.append("Reportado por: ")
                .append(reportadoPorNombre != null && !reportadoPorNombre.isBlank() ? reportadoPorNombre : "-")
                .append(reportadoPorRol != null && !reportadoPorRol.isBlank() ? " (" + reportadoPorRol + ")" : "")
                .append("\n\nPor favor, ingrese al sistema para revisar la alerta y corregir los datos del docente.\n\nSaludos cordiales,\nAtlas");

        if (self != null) {
            self.sendPlainEmailAsync(to, subject, body.toString());
        } else {
            sendPlainEmailAsync(to, subject, body.toString());
        }
    }

    @Async
    public void sendPlainEmailAsync(String to, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
        } catch (Exception e) {
            System.err.println("Error al enviar notificación a " + to + ": " + e.getMessage());
        }
    }
}

    
    
        
    
