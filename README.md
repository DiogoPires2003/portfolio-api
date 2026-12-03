# portfolio-api

Backend del portfolio de Diogo Pires ([diogopires2003.github.io](https://diogopires2003.github.io)).
Spring Boot 3, Java 21 y Maven, desplegado en Render (plan Free) con Docker y con la base de datos en Neon Postgres.

## Arrancar en local

Necesitas Java 21, Maven y un Postgres. Con Docker:

```bash
docker run -d --name portfolio-db -p 5432:5432 -e POSTGRES_USER=portfolio -e POSTGRES_PASSWORD=portfolio -e POSTGRES_DB=portfolio postgres:16-alpine
```

```bash
mvn spring-boot:run
```

La aplicación escucha en `http://localhost:8080` (o en `PORT`). Flyway crea los esquemas `estudios` y `hexterra` al arrancar.

Para probar la imagen de producción:

```bash
docker build -t portfolio-api .
```

## Variables de entorno

| Variable | Por defecto | Descripción |
|---|---|---|
| `PORT` | `8080` | Puerto HTTP (Render lo define solo) |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/portfolio` | URL **JDBC** de Postgres. Para Neon: `jdbc:postgresql://<host>/<db>?sslmode=require` |
| `DATABASE_USER` | `portfolio` | Usuario de Postgres |
| `DATABASE_PASSWORD` | `portfolio` | Contraseña de Postgres |
| `ALLOWED_ORIGINS` | `https://diogopires2003.github.io,http://localhost:4321` | Orígenes permitidos (CORS y WebSocket), separados por comas |

## Tests

```bash
mvn test
```

Los tests `*IntegrationTest` levantan Postgres con Testcontainers y **solo se ejecutan si hay Docker**; sin Docker se marcan como omitidos.

## Despliegue

El `Dockerfile` compila con Maven y ejecuta el jar sobre `eclipse-temurin:21-jre` con
`-XX:MaxRAMPercentage=75 -XX:+UseSerialGC` para caber en los 512 MB de Render Free.
`render.yaml` define el servicio (plan Free, health check en `/healthz`).

Neon Free suspende el compute tras 5 minutos sin uso: el pool de Hikari no mantiene conexiones
abiertas (`minimum-idle=0`, `idle-timeout=60000`, `maximum-pool-size=3`, sin keepalive) para no impedirlo.
