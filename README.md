# Brazi Blog API: Spring Boot + JWT

The REST API behind **Brazi Blog**, a small social blog: accounts with email verification, posts with images, likes, comments and profiles.
The web app that uses it lives in its own repository: **[braziyass/blog-front-vuejs](https://github.com/braziyass/blog-front-vuejs)**.

| | URL |
|---|---|
| ⚙️ **API** | https://blog-oawu.onrender.com |
| 📖 **API docs (Swagger UI)** | https://blog-oawu.onrender.com/swagger-ui/index.html |
| 📄 **OpenAPI JSON** | https://blog-oawu.onrender.com/v3/api-docs |
| 🌐 **Live web app** | https://blog-front-labrazi.onrender.com |
| 🧩 **Front-end source code** | https://github.com/braziyass/blog-front-vuejs |

> Hosted on Render's free plan: the first request after a quiet period can take up to a minute while the service wakes up.

![The web app using this API](docs/screenshots/app-feed.png)

## Features

- **JWT authentication**: register, verify by email, log in; protected routes need `Authorization: Bearer <token>`.
- **Email verification** sent through the **Brevo** HTTP API. The link opens the web app's `/verify` page, which logs the user in.
- **Posts**: create, read, update, delete (only the author can edit or delete). Up to 5,000 characters; newest first.
- **Likes**: one like per user and post; unlike.
- **Comments**: add, list, delete (allowed for the comment's author and the post's author).
- **Profiles**: read and update name and email (a new JWT is returned, since the token is tied to the email); profile pictures.
- **Image uploads** on **Cloudinary**, stored per user, so a user can only delete their own files. Images only, max 5 MB.
- **Opaque IDs**: posts are addressed by a random `publicId` (UUID), not database IDs.
- **Clear JSON errors**: `400` invalid input, `401` not logged in, `403` not yours, `404` not found, `409` already liked or email taken.
- **Optional Redis cache** for the feed; if Redis is down, requests fall back to the database instead of failing.

## API documentation

Interactive docs are generated with springdoc-openapi: open [Swagger UI](https://blog-oawu.onrender.com/swagger-ui/index.html), click **Authorize**, paste a JWT, and try any endpoint.

![Swagger UI overview](docs/screenshots/swagger.png)

| An endpoint: request and response | Schemas |
|---|---|
| ![Endpoint details](docs/screenshots/swagger-endpoint.png) | ![Schemas](docs/screenshots/swagger-schemas.png) |

## Endpoints

🔒 = requires `Authorization: Bearer <token>`.

### Authentication

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/auth/register` | Create an account and send the verification email |
| `GET` | `/api/auth/verify?token=…` | Verify the account; returns a JWT |
| `POST` | `/api/auth/authenticate` | Log in; returns a JWT |

### Posts

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/blogs` | All posts, newest first |
| `GET` | `/api/blogs/{publicId}` | One post with its likes and comments |
| `GET` | `/api/blogs/{userId}/blog` | Posts by one user |
| `GET` | `/api/blogs/my-blogs` 🔒 | Your posts |
| `POST` | `/api/blogs` 🔒 | Create a post (body: plain text) |
| `PUT` | `/api/blogs/{publicId}` 🔒 | Edit your post (body: plain text) |
| `DELETE` | `/api/blogs/{publicId}` 🔒 | Delete your post |

### Likes and comments

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/blogs/{publicId}/like` 🔒 | Like (409 if already liked) |
| `DELETE` | `/api/blogs/{publicId}/like` 🔒 | Unlike |
| `GET` | `/api/blogs/{publicId}/likes` | Who liked a post |
| `POST` | `/api/blogs/{publicId}/comment` 🔒 | Comment (body: plain text) |
| `GET` | `/api/blogs/{publicId}/comments` | Comments of a post |
| `DELETE` | `/api/blogs/{publicId}/comments/{commentId}` 🔒 | Delete a comment (its author or the post's author) |

### Profile and files

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/blogs/profile` 🔒 | Your profile |
| `PUT` | `/api/blogs/profile` 🔒 | Update name and email; returns a new JWT |
| `POST` | `/api/files/upload` 🔒 | Upload an image for a post (multipart `file`); returns `{ "url": … }` |
| `POST` | `/api/files/profile-picture` 🔒 | Upload and set your profile picture (multipart `file`) |
| `DELETE` | `/api/files/delete?url=…` 🔒 | Delete one of your own uploads |

## Examples

```bash
API=https://blog-oawu.onrender.com

# Register (a verification email is sent)
curl -X POST $API/api/auth/register -H 'Content-Type: application/json' \
  -d '{"firstName":"Salma","lastName":"Idrissi","email":"salma@example.com","password":"a-strong-password"}'

# Log in once verified
TOKEN=$(curl -s -X POST $API/api/auth/authenticate -H 'Content-Type: application/json' \
  -d '{"email":"salma@example.com","password":"a-strong-password"}' | jq -r .token)

# Write a post (plain-text body)
curl -X POST $API/api/blogs -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: text/plain' --data 'Salam from Casablanca 🇲🇦'

# Like and comment
curl -X POST $API/api/blogs/<publicId>/like -H "Authorization: Bearer $TOKEN"
curl -X POST $API/api/blogs/<publicId>/comment -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: text/plain' --data 'Zwin bzaf!'

# Upload a profile picture
curl -X POST $API/api/files/profile-picture -H "Authorization: Bearer $TOKEN" -F file=@avatar.png
```

A post as returned by the API:

```json
{
  "publicId": "aed4d547-ec55-4eb5-991a-19d9f9cff1c5",
  "content": "Salam from Casablanca 🇲🇦",
  "firstName": "Salma",
  "lastName": "Idrissi",
  "authorId": 7,
  "authorPictureUrl": "https://res.cloudinary.com/…/blog/users/7/profile/….png",
  "createdAt": "2026-12-17T04:13:24Z",
  "numberLikes": 1,
  "numberComments": 1,
  "likes": [{ "userId": 8, "firstName": "Amine", "lastName": "Benali" }],
  "comments": [{ "id": 12, "content": "Zwin bzaf!", "firstName": "Amine", "lastName": "Benali", "authorId": 8, "createdAt": "…" }]
}
```

Errors are JSON too, for example `{"message": "You are not authorized to update this blog"}` with status `403`.

## Architecture

| System | Security and JWT flow |
|---|---|
| ![System architecture](diagrams/system%20architecture.png) | ![Security and JWT flow](diagrams/Security%20%26%20jwt%20flow.png) |

| Post operations | Redis caching |
|---|---|
| ![Blog operation flow](diagrams/Blog%20Operation%20Flow.png) | ![Redis caching](diagrams/redis%20caching.png) |

## Tech stack

- **Java 21**, **Spring Boot 3.3** (Web, Security, Data JPA, Data Redis, Mail)
- **JWT** (jjwt) for stateless authentication
- **PostgreSQL** (hosted on Neon in production), Hibernate
- **Redis** cache (optional)
- **Brevo** for transactional email, **Cloudinary** for images (AWS S3 still supported as a fallback)
- **springdoc-openapi** for Swagger UI
- **Docker**, deployed on **Render**

## Configuration

Everything is configured with environment variables:

| Variable | Purpose |
|---|---|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | PostgreSQL connection |
| `JWT_SECRET` | Secret used to sign tokens |
| `BREVO_API_KEY` | Brevo API key for verification emails |
| `SPRING_MAIL_FROM`, `SPRING_MAIL_FROM_NAME` | Sender address (must be verified in Brevo) and name |
| `SPRING_MAIL_ENABLED` | `false` to skip sending emails (local development) |
| `FRONTEND_URL` | Web app URL used in the verification link |
| `CORS_ALLOWED_ORIGINS` | Comma-separated origins allowed to call the API |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_UPLOAD_PRESET` | Cloudinary uploads with an unsigned preset |
| `CLOUDINARY_URL`, `CLOUDINARY_API_SECRET` | Optional: signed uploads, which also delete replaced images |
| `CACHE_ENABLED` | `false` to turn off the Redis cache |
| `SPRING_REDIS_URL` or `SPRING_REDIS_HOST` / `SPRING_REDIS_PORT` | Redis connection, when the cache is on |

Never commit real secrets: set them in your shell, a local `.env` that git ignores, or your host's dashboard.

## Run it locally

Requires Java 21 and Maven (or Docker).

```bash
git clone https://github.com/braziyass/blogApi.git
cd blogApi

# A local PostgreSQL (Docker shown here)
docker run -d --name blog-db -e POSTGRES_DB=blog -e POSTGRES_PASSWORD=postgres -p 5432:5432 postgres:15-alpine

export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/blog
export SPRING_DATASOURCE_USERNAME=postgres
export SPRING_DATASOURCE_PASSWORD=postgres
export JWT_SECRET=$(openssl rand -base64 48)
export CACHE_ENABLED=false
export SPRING_MAIL_ENABLED=false   # or set BREVO_API_KEY and SPRING_MAIL_FROM to send real emails

./mvnw spring-boot:run
```

The API starts on http://localhost:8080 and Swagger UI on http://localhost:8080/swagger-ui/index.html.
Tables are created automatically. With emails turned off, read the `verification_token` column of the `_user` table to verify an account.

To use the web app against your local API, see the [front-end README](https://github.com/braziyass/blog-front-vuejs#run-it-locally).

## License

MIT: see [LICENSE](LICENSE).
