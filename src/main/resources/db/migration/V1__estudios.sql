CREATE TABLE estudios.asignatura (
    id             uuid PRIMARY KEY,
    nombre         text        NOT NULL,
    color          text        NOT NULL,
    curso          text,
    creado_en      timestamptz NOT NULL DEFAULT now(),
    actualizado_en timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE estudios.evento (
    id             uuid PRIMARY KEY,
    titulo         text        NOT NULL,
    tipo           text        NOT NULL CHECK (tipo IN ('PRACTICA', 'EXAMEN', 'ENTREGA', 'OTRO')),
    asignatura_id  uuid        REFERENCES estudios.asignatura (id) ON DELETE SET NULL,
    inicio         timestamptz NOT NULL,
    fin            timestamptz,
    todo_el_dia    boolean     NOT NULL,
    estado         text        NOT NULL DEFAULT 'PENDIENTE' CHECK (estado IN ('PENDIENTE', 'HECHO')),
    notas          text,
    origen         text        NOT NULL DEFAULT 'MANUAL' CHECK (origen IN ('MANUAL', 'CAMPUS')),
    uid_externo    text UNIQUE,
    creado_en      timestamptz NOT NULL DEFAULT now(),
    actualizado_en timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX evento_inicio_idx ON estudios.evento (inicio);
