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
| `JWT_SECRET` | — (obligatoria) | Clave HS256 de los tokens de estudios; al menos 32 bytes |
| `ESTUDIOS_PASSWORD_HASH` | — | Hash BCrypt de la contraseña de `/estudios/` |

En local puedes ponerlas en un fichero `.env` en la raíz (copia `.env.example`): la aplicación lo lee al
arrancar y Git lo ignora, así que nunca se sube. En Render van en *Environment*.

Sin `JWT_SECRET` la aplicación no arranca. También puedes exportarla antes de `mvn spring-boot:run`:

```bash
export JWT_SECRET="$(openssl rand -base64 48)"
```

### Generar el hash BCrypt de la contraseña

Con Docker (no necesitas instalar nada):

```bash
docker run --rm httpd:2.4-alpine htpasswd -nbBC 10 "" 'tu-contraseña' | tr -d ':\n'
```

O con Python:

```bash
python3 -c "import bcrypt, getpass; print(bcrypt.hashpw(getpass.getpass().encode(), bcrypt.gensalt(10)).decode())"
```

(requiere `pip install bcrypt`). El resultado (`$2y$10$…` o `$2b$10$…`) va entero en `ESTUDIOS_PASSWORD_HASH`.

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

## Hexterra: relay WebSocket (`/ws/hexterra`)

El servidor solo hace de canal entre el anfitrión y los invitados: **no conoce las reglas**. El navegador del
anfitrión sigue siendo la autoridad (aplica movimientos, mueve los bots y envía a cada invitado su estado redactado).

- WebSocket plano con mensajes JSON; todos llevan un campo `t`. El campo `data` es opaco para el servidor.
- Salas en memoria con código de 5 caracteres (mismo alfabeto que el cliente) y como máximo 3 invitados.
- Mensajes de texto de hasta 512 KB.
- Si el anfitrión se cae, la sala espera **3 minutos** (`hostAway` a los invitados). Vuelve con `resume` y su `hostToken`.
- Las salas sin actividad caducan a las 2 horas. Las conexiones sin ningún mensaje en 75 s (tres heartbeats) se cierran.
- El anfitrión envía un `snapshot` (`{state, seats}` sin redactar) y el servidor guarda el último en
  `hexterra.room_snapshot` (solo el hash SHA-256 del `hostToken`). Si Render reinicia, `resume` (o un `join`)
  reconstruye la sala desde la base de datos. Los snapshots de más de 7 días se borran solos.

| Dirección | Mensaje |
|---|---|
| anfitrión → servidor | `{t:"create"}` → `{t:"created", room, hostToken}` |
| anfitrión → servidor | `{t:"resume", room, hostToken}` → `{t:"resumed", room, guests, snapshot}` |
| invitado → servidor | `{t:"join", room}` → `{t:"joined", room, you}` |
| servidor → anfitrión | `{t:"guestJoined", id}` / `{t:"guestLeft", id}` |
| invitado → servidor | `{t:"toHost", data}` → al anfitrión como `{t:"fromGuest", from, data}` |
| anfitrión → servidor | `{t:"toGuest", to, data}` → al invitado como `{t:"fromHost", data}` |
| anfitrión → servidor | `{t:"snapshot", data}` |
| servidor → invitados | `{t:"hostAway"}` / `{t:"hostBack"}` |
| servidor → cliente | `{t:"error", code}` con `NO_ROOM`, `FULL`, `BAD_TOKEN` o `BAD_MESSAGE` |
| ambos | `{t:"ping"}` → `{t:"pong"}` (cada 25 s) |

## Estudios: calendario (`/api/estudios`)

Un solo usuario. `POST /api/auth/login` con `{"password": "…"}` compara con `ESTUDIOS_PASSWORD_HASH` y devuelve
`{"token": "…"}`, un JWT HS256 que caduca a los 30 días. El resto de endpoints piden `Authorization: Bearer <token>`
y responden `401` sin él. Tras 5 intentos fallidos desde una IP en 15 minutos, el login responde `429`.

| Método | Ruta | Cuerpo |
|---|---|---|
| `GET` | `/api/estudios/asignaturas` | |
| `POST` / `PUT /{id}` | `/api/estudios/asignaturas` | `{nombre, color, curso?}` |
| `DELETE` | `/api/estudios/asignaturas/{id}` | Sus eventos se quedan sin asignatura |
| `GET` | `/api/estudios/eventos?desde=ISO&hasta=ISO` | Eventos que se solapan con `[desde, hasta)` |
| `POST` / `PUT /{id}` | `/api/estudios/eventos` | `{titulo, tipo, asignaturaId?, inicio, fin?, todoElDia, notas?}` |
| `PATCH` | `/api/estudios/eventos/{id}/estado` | `{estado: "PENDIENTE" \| "HECHO"}` |
| `DELETE` | `/api/estudios/eventos/{id}` | |

`tipo` es `PRACTICA`, `EXAMEN`, `ENTREGA` u `OTRO`. Las fechas van en ISO-8601 y se guardan en UTC.
Los campos `origen` y `uidExterno` ya existen para la futura importación del campus (upsert por `uid_externo`).

## Pasos manuales para el despliegue

1. Crear el repo `diogopires2003/portfolio-api` en GitHub y subir este código.
2. Crear un proyecto en [Neon](https://neon.tech) (plan Free) y copiar la cadena de conexión. Neon la da como
   `postgresql://usuario:contraseña@host/db?sslmode=require`; aquí va separada:
   `DATABASE_URL=jdbc:postgresql://host/db?sslmode=require`, `DATABASE_USER=usuario`, `DATABASE_PASSWORD=contraseña`.
3. En Render: *New → Blueprint* apuntando a este repo (usa `render.yaml`; o *Web Service* con Docker, plan Free)
   y rellenar las variables de entorno.
4. Generar `JWT_SECRET` (`openssl rand -base64 48`) y el hash BCrypt de la contraseña (ver arriba).
5. En el repo del portfolio, poner la URL de Render en `PUBLIC_API_URL` (`env:` del paso de build de
   `.github/workflows/deploy.yml`).
