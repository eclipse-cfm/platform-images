# platform-images

Runtime assemblies and Docker images for the Eclipse CFM platform. Each module bundles a set of
[Eclipse Dataspace Components (EDC)](https://github.com/eclipse-edc) BOMs into a runnable fat JAR and
packages it as a container image published to the GitHub Container Registry (GHCR).

## Modules

| Module          | Description                                      | Image                                               |
|-----------------|--------------------------------------------------|-----------------------------------------------------|
| `controlplane`  | EDC virtual control plane with DCP, all-in-one   | `ghcr.io/eclipse-cfm/platform-images/controlplane`  |
| `identity-hub`  | EDC IdentityHub with OAuth2, all-in-one          | `ghcr.io/eclipse-cfm/platform-images/identity-hub`  |
| `issuerservice` | EDC IssuerService with OAuth2, all-in-one        | `ghcr.io/eclipse-cfm/platform-images/issuerservice` |

Each module is built from the all-in-one BOM of its component (`controlplane-all-in-one`, `identityhub-all-in-one`,
`issuerservice-all-in-one`). These BOMs have all major features on the classpath, see [Features](#features).

Please note that the `issuerservice` is "unpinionated", that means it does not have any specific attestation sources. In
a production environment, one would likely want to build an opinionated image that includes specific use-case-related
attestation sources. Learn more about attestation sources in
the [IdentityHub documentation](https://github.com/eclipse-edc/IdentityHub/blob/e4714ef4f4447537c113973399ea842a1f606897/docs/developer/architecture/issuer/issuance/issuance.process.md).

In addition there is one migration image per component, which applies the SQL migration scripts of the component to
its PostgreSQL database before the runtime starts, see [migrations](migrations/README.md):

| Image                                                          | Migrates the database of |
|----------------------------------------------------------------|--------------------------|
| `ghcr.io/eclipse-cfm/platform-images/controlplane-migrations`  | `controlplane`           |
| `ghcr.io/eclipse-cfm/platform-images/identity-hub-migrations`  | `identity-hub`           |
| `ghcr.io/eclipse-cfm/platform-images/issuerservice-migrations` | `issuerservice`          |

All runtime images are based on `eclipse-temurin` JRE, ship the
[OpenTelemetry Java agent](https://opentelemetry.io/docs/zero-code/java/agent/) for observability,
and expose a health check at `http://localhost:8080/api/check/health`.

## Features

The images contain all major features, but none of them is active by default. A feature is selected with its
configuration key, for example with the environment variable `EDC_FEATURE_PERSISTENCE=postgres`. See the
[decision record](https://github.com/eclipse-edc/Connector/tree/main/docs/developer/decision-records/2026-11-24-conditional-dependency-resolution)
of the EDC Connector for details.

| Key                         | Value       | Feature                                           | Images                          | Without the key                    |
|-----------------------------|-------------|---------------------------------------------------|---------------------------------|------------------------------------|
| `edc.feature.persistence`   | `postgres`  | SQL stores                                        | all                             | in-memory stores                   |
| `edc.feature.vault`         | `hashicorp` | HashiCorp Vault                                   | all                             | in-memory vault                    |
| `edc.feature.statemachine`  | `task`      | task-based state machine on NATS                  | `controlplane`                  | polling state machine (`polling`)  |
| `edc.feature.keypairs`      | `transit`   | key pairs in the transit engine of HashiCorp Vault | `identity-hub`, `issuerservice` | key pairs in the vault             |
| `edc.feature.events`        | `nats`      | event publishing to NATS                          | all                             | no event publishing                |
| `edc.feature.nats.auth`     | `nkey`      | NKey authentication of the NATS connections       | all                             | no authentication                  |
| `edc.feature.observability` | `true`      | Micrometer metrics                                | all                             | no metrics                         |

Notes:

- A feature that is selected needs its configuration, e.g. the datasource for `edc.feature.persistence=postgres`.
- `edc.feature.keypairs=transit` also requires `edc.feature.vault=hashicorp`.
- `edc.feature.nats.auth=nkey` requires `edc.nats.auth.nkey.seed.path`.
- A value that the image does not know fails the startup. A runtime logs the extensions it skips at debug level.

## Building locally

The project uses the Gradle wrapper; a JDK 23 (or newer) toolchain is expected.

Build a module's fat JAR:

```bash
./gradlew :controlplane:shadowJar
```

The JAR is written to `<module>/build/libs/<module>.jar`.

### Building a Docker image locally

The container build uses the module's `Dockerfile` (under `<module>/src/main/docker/`) with two build
arguments — the fat JAR and the OpenTelemetry agent:

```bash
# 1. build the fat JAR and download the OTel agent
./gradlew :controlplane:dockerize
```

Optional Docker build args:

- `JVM_ARGS` — extra JVM flags (e.g. memory settings) passed to the runtime.

## Running

```bash
docker run --rm -p 8080:8080 ghcr.io/eclipse-cfm/platform-images/controlplane:latest
```

## Continuous integration

CI is defined in [`.github/workflows/docker-images.yaml`](.github/workflows/docker-images.yaml) and runs on
every push (all branches and tags). It builds each module's image and each migration image in a matrix, and
publishes to GHCR depending on the trigger:

| Trigger                     | Images built | Published tags                        | GitHub release |
|-----------------------------|:------------:|---------------------------------------|:--------------:|
| Push to any branch          |      ✅       | — (build only, not pushed)            |       —        |
| Push to `main`              |      ✅       | `latest`, `<short-sha>`               |       —        |
| Tag created (e.g. `v1.2.3`) |      ✅       | `latest`, `<short-sha>`, `<tag-name>` |  ✅ (tag name)  |

### Cutting a release

Push a tag to publish tagged images and create the corresponding GitHub release:

```bash
git tag v1.2.3
git push origin v1.2.3
```
