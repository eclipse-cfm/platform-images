# Migration images

Container images that apply the SQL migration scripts of an EDC component to its PostgreSQL database. There is one
image per component. An image contains [Flyway](https://github.com/flyway/flyway) (open source edition, Apache-2.0),
the PostgreSQL JDBC driver and the migration scripts of exactly one component, so nothing has to be mounted.

| Image                                                          | Scripts of      | Published by                                                          |
|----------------------------------------------------------------|-----------------|-----------------------------------------------------------------------|
| `ghcr.io/eclipse-cfm/platform-images/controlplane-migrations`  | `controlplane`  | [eclipse-edc/Connector](https://github.com/eclipse-edc/Connector)     |
| `ghcr.io/eclipse-cfm/platform-images/identity-hub-migrations`  | `identityhub`   | [eclipse-edc/IdentityHub](https://github.com/eclipse-edc/IdentityHub) |
| `ghcr.io/eclipse-cfm/platform-images/issuerservice-migrations` | `issuerservice` | [eclipse-edc/IdentityHub](https://github.com/eclipse-edc/IdentityHub) |

A migration image has the same tag as the runtime image it belongs to, and contains the scripts of the EDC version that
the runtime image is built from. Run it before the runtime starts: the container applies the pending scripts and
exits. The exit code is `0` if the database is up to date afterwards, anything else means that the runtime must not
start.

The background is described in the
[decision record](https://github.com/eclipse-edc/Connector/tree/main/docs/developer/decision-records/2026-12-07-database-migrations)
of the EDC Connector.

## Usage

```bash
docker run --rm \
  -e FLYWAY_URL=jdbc:postgresql://postgres:5432/controlplane \
  -e FLYWAY_USER=edc \
  -e FLYWAY_PASSWORD=password \
  ghcr.io/eclipse-cfm/platform-images/controlplane-migrations:latest
```

- [docker-compose](examples/docker-compose/docker-compose.yaml): the migration containers of the three components,
  and a runtime that waits for its migration container
- [Kubernetes, init container](examples/kubernetes/controlplane-deployment.yaml): every pod migrates before the runtime
  starts. Good option if only one single replica of the component runtime is deployed.
- [Kubernetes, Job](examples/kubernetes/controlplane-migrations-job.yaml): one migration per rollout, for example as
  a Helm hook. Use this if several replica of the component runtime are deployed, and the migration should be applied
  before any of them start.

It is safe to start several migration containers of a component at the same time, Flyway takes a lock in the
database while it migrates.

## Configuration

The images are configured with the environment variables of Flyway, see its
[configuration reference](https://documentation.red-gate.com/flyway/reference/configuration). The most important ones:

| Variable                 | Default                             | Description                                                          |
|--------------------------|-------------------------------------|----------------------------------------------------------------------|
| `FLYWAY_URL`             |                                     | JDBC URL of the database, required                                   |
| `FLYWAY_USER`            |                                     | database user, needs the permission to create tables                 |
| `FLYWAY_PASSWORD`        |                                     | password of the database user                                        |
| `FLYWAY_SCHEMAS`         | default schema of the connection    | schema of the component, Flyway creates it if it does not exist      |
| `FLYWAY_TABLE`           | `flyway_schema_history_<component>` | schema history table                                                 |
| `FLYWAY_CONNECT_RETRIES` | `30`                                | attempts to connect, the image waits about a minute for the database |
| `JAVA_ARGS`              |                                     | additional arguments of the JVM                                      |

`FLYWAY_URL`, `FLYWAY_USER` and `FLYWAY_PASSWORD` can also be read from a file, for example from a mounted secret:
set `FLYWAY_URL_FILE`, `FLYWAY_USER_FILE` or `FLYWAY_PASSWORD_FILE` to the path of the file.

The arguments of the container are passed to Flyway. The default is `migrate`, other useful commands are `info`
(state of the database), `validate` and `repair`:

```bash
docker run --rm -e FLYWAY_URL=... -e FLYWAY_USER=... -e FLYWAY_PASSWORD=... \
  ghcr.io/eclipse-cfm/platform-images/controlplane-migrations:latest info
```

The scripts of an image are always applied completely and in the order of their versions. The images therefore do not
support other script locations, `outOfOrder`, `ignoreMigrationPatterns`, `cherryPick`, `skipExecutingMigrations`,
`clean` and `undo`.

### Components that share a database

Every component brings its own scripts, and the scripts of different components have the same versions. We recommend
a database or a schema (`FLYWAY_SCHEMAS`) per component, the runtime then selects its schema in the JDBC URL
(`?currentSchema=<schema>`).

Components can also share one schema: every image has its own schema history table. Flyway refuses to migrate a schema
that already contains tables but no history table, which is the case for the second component. Allow it with:

```
FLYWAY_BASELINE_ON_MIGRATE=true
FLYWAY_BASELINE_VERSION=0
```

The same two settings are needed once for a database whose tables were not created by a migration image.

## Building

An image is built with Docker alone, from this folder as the build context. The [Dockerfile](Dockerfile) needs the
component (`COMPONENT`: `controlplane`, `identityhub` or `issuerservice`) and its migration scripts, which come either
from a URL or from a local file.

### Scripts from a URL

`MIGRATIONS` is the URL of a `tar.gz` archive:

```bash
docker buildx build --load \
  --build-arg COMPONENT=controlplane \
  --build-arg MIGRATIONS=https://github.com/eclipse-edc/Connector/releases/download/v1.0.0/controlplane-migrations-1.0.0.tar.gz \
  -t ghcr.io/eclipse-cfm/platform-images/controlplane-migrations:1.0.0 \
  migrations
```

The scripts of a component are published as the asset `<component>-migrations-<version>.tar.gz` of the release
`v<version>` of its repository, with the scripts at the root of the archive. The source archive of a repository works
as well, the scripts are then taken from its folder `migrations/<component>`, for example
`https://github.com/eclipse-edc/Connector/archive/refs/heads/main.tar.gz`.

### Scripts from a local file

The additional build context `source` is the local folder that contains the `tar.gz` archive, and no other archive:

```bash
docker buildx build --load \
  --build-arg COMPONENT=controlplane \
  --build-context source=/path/to/Connector/build/migrations \
  -t ghcr.io/eclipse-cfm/platform-images/controlplane-migrations:latest \
  migrations
```

The folder can also contain the scripts themselves, for example `source=/path/to/Connector/migrations/controlplane`.
An archive or a folder inside of the build context can be passed as `MIGRATIONS` instead, relative to this folder.

### Details

Flyway is copied from its official image, reduced to the command line and the PostgreSQL support.

CI builds the images with the scripts of the EDC version in [`libs.versions.toml`](../gradle/libs.versions.toml), which
is the version the runtime images are built from: the release asset for a release, the `main` branch for a snapshot.

[`smoke-test.sh`](smoke-test.sh) applies an image to an empty PostgreSQL database, CI runs it for every image before
it is published:

```bash
migrations/smoke-test.sh ghcr.io/eclipse-cfm/platform-images/controlplane-migrations:latest
```
