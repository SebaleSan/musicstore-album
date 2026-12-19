# album

Microservicio del catálogo de álbumes musicales de Music Store. Generado desde el arquetipo `microservice-base-archetype` y completado con el dominio `Album`.

## Estructura

| Paquete | Contenido |
|---|---|
| `com.duoc.album` | `AlbumApplication`, clase principal |
| `controller` | `AlbumController` (`/api/albums`) y `StatusController` (`/api/status`) |
| `dto` | `AlbumRequest`, `AlbumResponse`, `StatusResponse` |
| `model` | Entidad `Album`, con Builder de Lombok |
| `repository` | `AlbumRepository` |
| `service` | `AlbumService` |
| `error` | `ErrorResponse`, `GlobalExceptionHandler`, `ResourceNotFoundException` |
| `pattern` | `ErrorResponseBuilder`, patrón Builder para las respuestas de error |
| `security` | `SecurityConfig` y `JwtConfig`, validación de tokens JWT |

## Requisitos

- Java 21
- Oracle Cloud con wallet
- Microservicio de usuarios para obtener tokens (`POST /api/auth/login`)

## Variables de entorno

| Variable | Descripción | Valor por defecto |
|---|---|---|
| `DB_URL` | URL JDBC de Oracle | obligatoria |
| `DB_USER` | Usuario de la base de datos | obligatoria |
| `DB_PASSWORD` | Contraseña de la base de datos | obligatoria |
| `SERVER_PORT` | Puerto HTTP | `8080` |
| `JWT_SECRET` | Secreto compartido con el microservicio de usuarios para validar los tokens, mínimo 32 caracteres | obligatoria |
| `CORS_ORIGIN` | Origen permitido del frontend | `http://localhost:4200` |

Con wallet de Oracle Cloud, la URL indica el alias de `tnsnames.ora` y la ruta del wallet, sin espacios. El wallet no se sube al repositorio (`wallet/` está en `.gitignore`).

```powershell
$env:DB_URL = "jdbc:oracle:thin:@alias_tp?TNS_ADMIN=C:/ruta/wallet"
$env:DB_USER = "USUARIO"
$env:DB_PASSWORD = "CONTRASEÑA"
$env:JWT_SECRET = "EL_MISMO_SECRETO_DEL_MICROSERVICIO_USER"
```

## Base de datos

Flyway crea y carga la tabla al iniciar:

| Script | Contenido |
|---|---|
| `V1__create_album_table.sql` | Tabla `ALBUM` |
| `V2__insert_initial_albums.sql` | 20 álbumes iniciales |

Hibernate usa `ddl-auto=validate`: comprueba que la entidad coincida con la tabla y no crea ni modifica nada. El schema debe estar vacío la primera vez que se ejecuta Flyway.

## Seguridad

La autenticación usa tokens JWT emitidos por el microservicio de usuarios en `POST /api/auth/login`. Cada petición envía el encabezado `Authorization: Bearer <token>`. El microservicio valida el token por su cuenta con Spring Security (Resource Server): comprueba la firma HMAC-SHA256 con `JWT_SECRET`, la expiración y el emisor `musicstore-user`, y obtiene el rol desde el claim `roles`. No consulta al microservicio de usuarios en cada petición.

| Petición | Anónimo | `USER` | `ADMIN` |
|---|---|---|---|
| `GET /api/status` | Sí | Sí | Sí |
| `GET /api/albums`, `GET /api/albums/{id}` | Sí | Sí | Sí |
| `POST /api/albums`, `PUT /api/albums/{id}`, `DELETE /api/albums/{id}` | No (401) | No (403) | Sí |
| `POST /api/albums/stock/decrease` | No (401) | No (403) | No (403) |

`POST /api/albums/stock/decrease` solo acepta el rol `ORDER_SERVICE`, que va en el token que firma el microservicio de pedidos con emisor `musicstore-order`. Por eso el microservicio acepta dos emisores: `musicstore-user` para los clientes y `musicstore-order` para el servicio de pedidos. Ese rol no da acceso a ninguna otra ruta.

El catálogo es público para que los clientes puedan ver los álbumes sin iniciar sesión. Si se envía un token inválido o vencido, la respuesta es 401 aunque la ruta sea pública.

## Endpoints

| Método | Ruta | Respuesta |
|---|---|---|
| GET | `/api/status` | 200, estado del servicio |
| GET | `/api/albums` | 200, lista de álbumes |
| GET | `/api/albums/{id}` | 200, o 404 si no existe |
| POST | `/api/albums` | 201, álbum creado |
| PUT | `/api/albums/{id}` | 200, álbum actualizado |
| DELETE | `/api/albums/{id}` | 204 |
| POST | `/api/albums/stock/decrease` | 200, álbumes con el stock ya descontado |

Cuerpo para `POST` y `PUT`:

```json
{
  "artist": "Boris",
  "title": "Pink",
  "year": 2005,
  "genre": "Stoner Rock",
  "price": 31990,
  "stock": 69,
  "coverArt": null
}
```

`artist`, `title`, `genre`, `price` y `stock` son obligatorios. `year` va de 1900 a 2100.

### Descuento de stock

El microservicio de pedidos llama a `POST /api/albums/stock/decrease` al confirmar una compra, con su propio token de servicio:

```json
{
  "items": [
    { "albumId": 3, "quantity": 2 },
    { "albumId": 7, "quantity": 1 }
  ]
}
```

El descuento es todo o nada, en una sola transacción. Los álbumes se bloquean mientras se revisa el stock, para que dos compras simultáneas no vendan la misma unidad. Si un álbum no existe responde 404, y si alguno no tiene stock suficiente responde 409 indicando cuál. En ambos casos no se descuenta nada. Si el mismo álbum aparece dos veces, se suman sus cantidades. La respuesta trae cada álbum con su precio actual, que el microservicio de pedidos usa para calcular el total.

## Errores

Todas las respuestas de error tienen el mismo formato, construido con `ErrorResponseBuilder`:

```json
{
  "timestamp": "2026-11-22T06:40:00Z",
  "status": 400,
  "message": "Solicitud inválida",
  "path": "/api/albums",
  "fields": { "genre": "El género es obligatorio" }
}
```

| Código | Caso |
|---|---|
| 400 | Validación, JSON incorrecto o id no numérico |
| 401 | Sin token, o token inválido o vencido |
| 403 | El rol no tiene permiso |
| 404 | Álbum inexistente |
| 409 | Stock insuficiente al descontar |

## Ejecución

```powershell
.\mvnw.cmd spring-boot:run
```

```powershell
Invoke-RestMethod http://localhost:8080/api/status
```

## Pruebas

```powershell
.\mvnw.cmd test
```

No necesitan base de datos ni el microservicio de usuarios; los tokens se simulan con Spring Security Test:

- `AlbumControllerTest`: acceso por rol, validaciones de precio, stock, año y largo de campos, JSON mal formado, id no numérico y 404 en los endpoints de álbumes.
- `StockEndpointTest`: descuento de stock solo con el token del servicio de pedidos, rechazo de tokens de cliente, de admin y de emisores desconocidos, validaciones y 409.
- `AlbumServiceTest`: alta, edición y eliminación de álbumes, y 404 sin guardar ni borrar nada cuando el álbum no existe, con Mockito.
- `AlbumStockServiceTest`: descuento todo o nada, cantidades repetidas, stock insuficiente y álbum inexistente, con Mockito.
- `SecurityRulesTest`: reglas de seguridad generales y respuestas 401 y 403.
- `ErrorResponseBuilderTest`: patrón Builder.
