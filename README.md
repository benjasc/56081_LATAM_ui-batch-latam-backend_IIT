# 56081_LATAM_ui-batch-latam-backend_IIT

Minimal Spring Boot application using Java 21 and Maven. The project follows
the reference project's domain, parent POM, and REST service module layout.
The domain module uses Lombok to generate accessors; enable annotation
processing in your IDE and install its Lombok support if required.

Set `JAVA_HOME` to a Java 21 JDK, then build and run from the project root:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn clean package
java -jar ui-batch-latam-backend-rest-service\target\ui-batch-latam-backend-rest-service-1.0.0-SNAPSHOT.jar
```

The application starts a web server on port 8080.

### Tests and Spring Boot 4

Run the test suite from the project root with `mvn test`. Tests use the `test`
profile, an in-memory H2 database, and mocked cloud clients; real Google Cloud
credentials and the `local` profile are not required.

The test suite uses Spring Framework's `@MockitoBean` and `@MockitoSpyBean`
instead of the removed Boot `@MockBean` and `@SpyBean`. Boot 4 test annotations
come from their feature modules: `webmvc.test.autoconfigure` for MVC,
`data.jpa.test.autoconfigure` for JPA, and `jdbc.test.autoconfigure` for test
databases (all under `org.springframework.boot`). Management tests enable
metrics with `@AutoConfigureMetrics` and explicitly enable their HTTP client
with `@AutoConfigureTestRestTemplate`. The corresponding test starters are
declared in the REST service POM.

Spring Cloud 2025.1.x and Google Cloud Spring 8.x are used with Spring Boot 4.
Let Boot manage the Jakarta Persistence API version so it stays compatible
with Hibernate.

Actuator management endpoints use the `/manage` base path. With the local
context path, health is available without a token at
`http://localhost:8080/ui-batch-latam-backend/manage/health`. Only endpoints
listed in `management.endpoints.web.exposure.include` are exposed; the local
profile exposes health, info, metrics, and Prometheus metrics without
authentication. Restrict network access to management endpoints as needed.

To use the `local` profile, supply `JWT_ISSUER_URI`, `CONFIGURATOR_API_URL`,
`AUTH_CLIENT_ID` and `AUTH_CLIENT_SECRET` as environment
variables. The profile configures the token URL, grant type, server port, and
token cache lifetime. Set the cache lifetime no longer than the token's actual
lifetime. `CONFIGURATOR_TIMEOUT_SECONDS` is optional and defaults to `30`.

```powershell
java -jar ui-batch-latam-backend-rest-service\target\ui-batch-latam-backend-rest-service-1.0.0-SNAPSHOT.jar --spring.profiles.active=local
```

The local profile uses issuer-based JWT validation and does not disable
security. Real endpoints and credentials are required to use the API.

The `local` profile also requires `DB_URL` (a PostgreSQL JDBC URL such as
`jdbc:postgresql://localhost:5432/batch`), `DB_USERNAME`, and `DB_PASSWORD`.
Create the database beforehand and give the configured user permission to
create tables and constraints. On startup, Hibernate's `update` mode creates
missing tables for the JPA entities and may alter existing tables; use it only
against a development database. It does not create the database itself or
replace versioned schema migrations. Other profiles do not enable schema
updates by default. Tests use an isolated in-memory H2 database.

Spring Cloud discovery and OpenFeign support are enabled. A discovery provider
and its configuration must be added separately when service registration or
discovery is needed.

Organization processing loads orchestration names from the configurator API.
Call `GET /api/organizations` with a bearer token in the authorization header
to retrieve the authenticated user's organizations and their orchestrations.
Spring Security validates the JWT and requires one of the configured roles
(`security.roles`; by default `LATAM_UI_BATCH_USER` or `LATAM_UI_BATCH_ADMIN`,
which appear in the token as `EFX_IC_ROLE_LATAM_UI_BATCH_USER` and
`EFX_IC_ROLE_LATAM_UI_BATCH_ADMIN`). `LATAM_UI_IC_USER` alone is not enough. Configure JWT validation using
`spring.security.oauth2.resourceserver.jwt.issuer-uri` or
`spring.security.oauth2.resourceserver.jwt.jwk-set-uri` for your identity
provider; do not put credentials in the repository.

Set the following properties through environment variables or application
configuration before calling the service:

| Property | Purpose |
| --- | --- |
| `service.configurator.uri` | Full URL for the configurator request |
| `service.ic.auth.uri` | Token endpoint URL |
| `service.ic.auth.client-id` | Client ID for the configurator token request |
| `service.ic.auth.grant-type` | Token request grant type |
| `service.ic.auth.scope` | Scope used by the separate `TokenObtainerService` |
| `service.ic.auth.config.token-ttl-in-mins` | Token cache lifetime in minutes |
| `service.configurator.timeout-seconds` | Timeout for each request (default: 30) |

Supply the configurator client secret through a secure external configuration
source, not a committed properties file. The configurator token request sends the client ID
and secret in its form body. The separate `TokenObtainerService` still uses
`service.ic.auth.auth-header` for Basic authentication. The configurator receives a GET request with a JSON
body; it must support request bodies on GET. Organization names beginning with
EC, PE, or CL use the `pa` route; AR, PY, and UY use the `ar` route. Other
prefixes are rejected. The configurator variable uses the organization name
in lowercase. If no orchestrations are found for an organization containing
`banco`, the lookup is retried with `banco` replaced by `bco`. If there are
still no results, the organization is returned with an empty orchestration
list, an error is logged, and processing continues with the remaining organizations.

Create a process with `POST /api/batch-processes`, an authorized bearer token,
and `Organization` and `Orchestration` headers. The JSON body contains
`fileName` and a non-negative integer `recordsQuantity`, for example:

```json
{"fileName":"input.csv","recordsQuantity":100}
```

`filename` is also accepted as an alias for `fileName`. Invalid requests return
a problem response with a `detail` explaining the validation failure, and a
warning is logged without including the request body or bearer token.

The organization must be listed in the JWT's `organizations` claim, and the
JWT must contain a `UserId` claim. The orchestration is accepted as provided;
it is not checked against the configurator. A successful response is `201`
with the process ID, file details, status code and name, organization, and
orchestration. The database must already contain the pending status with code
`001`. Each process is linked to the user, organization, orchestration, and
pending status; related records are reused when found. Creation requests
through this service serialize on the pending status row to avoid duplicate
find-or-create records. Other database writers need their own coordination or
database uniqueness constraints.

Each new process also gets an initial `batch_process_detail` row referencing
the process, with the same creation timestamp. Its remaining fields stay null
until that information is available. Both rows are saved in one transaction;
if either insertion fails, the creation is rolled back.

On process creation, the user's `UserId` and `name` come from the JWT through
`InfoAuthExtractor`. The user's admin flag follows the extractor's
`BATCH_ADMIN` role check, and last access is updated to the creation time.
Existing users are refreshed on each creation; an absent or blank name does
not overwrite a stored name, and names over 255 characters are rejected. The
`uid` and `given_name` claims are not persisted because the current user entity
has no fields for them.

List processes with `GET /api/listall`, supplying the same bearer token
and required `Organization` and `Orchestration` headers (no request body).
The response is a JSON array containing only processes whose user ID matches
the JWT's `UserId` and whose organization and orchestration match the headers.
Organization and orchestration matching is case-insensitive; the organization
must also be authorized by the token. All matching processes are returned in
descending process-ID order, or `[]` if none match. Listing does not create
records or update user data.

Each list item includes `id`, `fileName`, `fileProcess`, `recordsQuantity`,
`createdAt`, `processDate`, `processEndDate`, `uniqueFileName`, `statusUpdatedAt`,
`statusCode`, `status`, `organization`, `orchestration`, `hasErrors`,
`errorFilename`, `hasSuccess`, `successFilename`, and the owner's `userId` and
`userName`. Dates use ISO-8601 UTC strings; unavailable values are null.
Related JPA entities are not serialized.

Search processes with `GET /api/batch-processes/search`, using the same
authorization, `Organization`, and `Orchestration` headers. Query parameters:

| Parameter | Meaning |
| --- | --- |
| `allUsers` | `false` (default) lists only the token's `UserId`; `true` lists all users in the selected organization and orchestration (requires `LATAM_UI_BATCH_ADMIN`) |
| `startDate` | Optional inclusive lower bound on `createdAt`, in `dd/MM/yyyy HH:mm:ss` UTC format |
| `endDate` | Optional inclusive upper bound on `createdAt`, in `dd/MM/yyyy HH:mm:ss` UTC format |

Either date can be omitted. With no dates, processes without a creation
date are included; when either bound is supplied, those processes are excluded.
Pending processes are included when their `createdAt` matches the range,
even if processing has not started and `processDate` is null.
The end bound is the exact timestamp provided, not the end of that second or
day. Invalid dates or a start after the end return `400` with a descriptive
problem response and warning log. `allUsers=true` requires the
`LATAM_UI_BATCH_ADMIN` role (`EFX_IC_ROLE_LATAM_UI_BATCH_ADMIN` in the token);
other users receive `403`. The token must still have a valid `UserId`.

For example, pass these query parameters (URL-encode spaces and slashes when
building the URL):

```text
allUsers=true
startDate=01/11/2026 00:00:00
endDate=30/11/2026 23:59:59
```

The response uses the same list-item format and descending ID order as
`/api/listall`, which remains unchanged.

For a JSON-based frontend request, use `POST /api/batch-processes/search` with
the same bearer token, `Organization`, and `Orchestration` headers, plus
`Content-Type: application/json`. Supply dates without a time:

```json
{
  "startDate": "01/11/2026",
  "endDate": "30/11/2026",
  "allUsers": false,
  "userId": "some.user",
  "timeZone": "America/Santiago"
}
```

The backend starts at midnight on `startDate` and searches up to, but not
including, midnight on the day after `endDate`, in `timeZone` (an IANA zone
such as `America/Santiago`; UTC when omitted). This includes the entire end
day, including fractional seconds. Both dates are optional; an empty JSON
object searches the current user's processes without a date filter. The filter
uses `createdAt`, not `processDate`.

Who is searched:

| Body | Result | Role |
| --- | --- | --- |
| neither `allUsers` nor `userId` | the token user's processes | any |
| `"allUsers": true` | every user's processes in the organization and orchestration | `LATAM_UI_BATCH_ADMIN` |
| `"userId": "x"` | that user's processes (the token's own `UserId` is allowed for anyone) | `LATAM_UI_BATCH_ADMIN` for other users |

Combining `allUsers: true` with `userId`, invalid dates, reversed ranges, or an
invalid `timeZone` return descriptive `400` responses; searching other users
without the admin role returns `403`. The existing GET search retains its
timestamp query-parameter behavior and also requires the admin role for
`allUsers=true`.

List the users that have processes in an organization and orchestration with
`GET /api/batch-processes/users` (bearer token plus `Organization` and
`Orchestration` headers). It returns `[{"userId": "...", "name": "..."}]`
sorted by name and then `userId`, and requires `LATAM_UI_BATCH_ADMIN`
(`403` otherwise). It feeds the admin's user selector in the search screen.

The initial MFT endpoint is `GET /api/mft/session`. It requires a valid bearer
token with the configured API role and returns the externally configured
MFT credential as plain text with `Cache-Control: no-store`.
No request body or organization/orchestration headers are needed, and no MFT
request is executed yet. A missing or blank key returns `503` with a descriptive
problem response; the key is never logged.

Supply the MFT credential through secure external configuration, never a
committed literal value. This endpoint exposes the key to authorized callers:
use it only for a client-facing MFT key. Keep server-only MFT credentials on
the backend and proxy MFT operations instead of returning them to a browser.
Use HTTPS outside local development.

## Google Cloud Secret Manager

The REST service includes `spring-cloud-gcp-starter-secretmanager`, with
versions managed by the Google Cloud BOM compatible with this project's
Spring Boot version. Support is disabled by default, including in tests.
No existing property values have been migrated.

Enable the Secret Manager API in your Google Cloud project and grant the
application identity `roles/secretmanager.secretAccessor` on the required
secrets. Use Application Default Credentials (ADC): for local development,
run `gcloud auth application-default login`; on Google Cloud, prefer an
attached service account or Workload Identity. Do not commit credential files
or set credentials to secret payloads.

The Secret Manager profile sets `spring.cloud.gcp.secretmanager.project-id`.
To override that project without editing the file, set the environment
variable below and enable the opt-in profile:

```powershell
$env:SPRING_CLOUD_GCP_SECRETMANAGER_PROJECT_ID = 'your-project-id'
java -jar ui-batch-latam-backend-rest-service\target\ui-batch-latam-backend-rest-service-1.0.0-SNAPSHOT.jar --spring.profiles.active=local,secretmanager
```

The `secretmanager` profile enables GCP support and imports the `sm@` config
data source. Other required application settings still need to be provided.
For sensitive settings, bind the MFT credential, configurator client secret,
and database password to Secret Manager references in external deployment
configuration. Do not copy secret payloads into configuration files.

This README intentionally omits credential assignments and sample secret names.
No secret names are configured by default. Short references use
`spring.cloud.gcp.secretmanager.project-id` and the latest secret version.
To select an explicit project and version, use the fully qualified
Secret Manager reference syntax documented in the
[Google Cloud Spring reference](https://googlecloudplatform.github.io/spring-cloud-gcp/8.3.1/reference/html/index.html#secret-manager).
Existing `@Value` and `@ConfigurationProperties` consumers resolve these references
without custom secret-fetching code. Configure the property in a source with
sufficient precedence: a local profile value or environment variable can
override the same property in a lower-priority source. When combining profiles,
put `secretmanager` last.

Missing credentials, denied access, or missing required secrets must be
corrected rather than replaced with an empty/default credential. Secret values
are read when their properties are resolved; restart the application after
changing a value used by a singleton consumer. No public refresh endpoint has
been added. Loading an MFT key from Secret Manager does not make it safe to
expose a server-only key through the existing MFT endpoint.