package io.github.diogopires2003.api.estudios;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(schema = "estudios", name = "evento")
public class Evento {

    @Id
    private UUID id;

    private String titulo;

    @Enumerated(EnumType.STRING)
    private TipoEvento tipo;

    @Column(name = "asignatura_id")
    private UUID asignaturaId;

    private Instant inicio;

    private Instant fin;

    @Column(name = "todo_el_dia")
    private boolean todoElDia;

    @Enumerated(EnumType.STRING)
    private EstadoEvento estado = EstadoEvento.PENDIENTE;

    private String notas;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private OrigenEvento origen = OrigenEvento.MANUAL;

    @Column(name = "uid_externo")
    private String uidExterno;

    @CreationTimestamp
    @Column(name = "creado_en", updatable = false)
    private Instant creadoEn;

    @UpdateTimestamp
    @Column(name = "actualizado_en")
    private Instant actualizadoEn;

    protected Evento() {
    }

    public Evento(UUID id) {
        this.id = id;
    }

    public UUID getId() {
        return id;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public TipoEvento getTipo() {
        return tipo;
    }

    public void setTipo(TipoEvento tipo) {
        this.tipo = tipo;
    }

    public UUID getAsignaturaId() {
        return asignaturaId;
    }

    public void setAsignaturaId(UUID asignaturaId) {
        this.asignaturaId = asignaturaId;
    }

    public Instant getInicio() {
        return inicio;
    }

    public void setInicio(Instant inicio) {
        this.inicio = inicio;
    }

    public Instant getFin() {
        return fin;
    }

    public void setFin(Instant fin) {
        this.fin = fin;
    }

    public boolean isTodoElDia() {
        return todoElDia;
    }

    public void setTodoElDia(boolean todoElDia) {
        this.todoElDia = todoElDia;
    }

    public EstadoEvento getEstado() {
        return estado;
    }

    public void setEstado(EstadoEvento estado) {
        this.estado = estado;
    }

    public String getNotas() {
        return notas;
    }

    public void setNotas(String notas) {
        this.notas = notas;
    }

    public OrigenEvento getOrigen() {
        return origen;
    }

    public String getUidExterno() {
        return uidExterno;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }
}
