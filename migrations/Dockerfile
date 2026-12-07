# Flyway: the command line, the PostgreSQL support and what these need to start. The rest of the distribution are the
# drivers and the SDKs of every other supported database. The JARs are the same for every platform.
FROM --platform=$BUILDPLATFORM flyway/flyway:13.13.0-alpine AS flyway

RUN mkdir /slim \
    && cp /flyway/lib/flyway/flyway-commandline-*.jar \
          /flyway/lib/flyway/flyway-core-*.jar \
          /flyway/lib/flyway/flyway-command-mcp-*.jar \
          /flyway/lib/flyway/flyway-database-postgresql-*.jar \
          /flyway/lib/jackson-databind-3.*.jar \
          /flyway/lib/jackson-core-3.*.jar \
          /flyway/lib/jackson-dataformat-toml-3.*.jar \
          /flyway/lib/jackson-annotations-*.jar \
          /flyway/drivers/postgresql-*.jar \
          /slim/

# Where the migration scripts come from: the URL of a tar.gz archive, or a tar.gz archive or a directory in the build
# context. Docker downloads a URL, unpacks a local archive and copies a directory.
#
# A source outside of the build context replaces this stage: --build-context source=<directory>
FROM scratch AS source

ARG MIGRATIONS

ADD ${MIGRATIONS} /

# The migration scripts of one component. Like the Flyway stage, this runs on the platform of the build, so that an
# image for another platform is built without emulation.
FROM flyway AS scripts

# the component whose migration scripts the image contains: controlplane, identityhub or issuerservice
ARG COMPONENT

COPY --from=source / /src/

# The scripts are either at the root (release asset of the component, folder of the component) or in
# "migrations/<component>" below the top-level folder (source archive of the repository).
RUN set -e; \
    test -n "${COMPONENT}" || { echo "the build argument COMPONENT is missing" >&2; exit 1; }; \
    for file in /src/*; do \
        if [ -f "$file" ] && tar -tzf "$file" > /dev/null 2>&1; then tar -xzf "$file" -C /src; fi; \
    done; \
    mkdir /migrations; \
    if ls /src/V*.sql > /dev/null 2>&1; then \
        cp /src/V*.sql /migrations/; \
    elif ls /src/*/migrations/${COMPONENT}/V*.sql > /dev/null 2>&1; then \
        cp /src/*/migrations/${COMPONENT}/V*.sql /migrations/; \
    else \
        echo "no migration scripts (V*.sql) for '${COMPONENT}': set the build argument MIGRATIONS or the build context 'source'" >&2; \
        exit 1; \
    fi; \
    chmod -R a=rX /migrations; \
    ls -l /migrations

# same base image as the runtime images, so that its layers are shared with them
FROM eclipse-temurin:27.0.1.1_4-jre-alpine

ARG COMPONENT

COPY --from=flyway /slim /flyway/lib
COPY --from=scripts /migrations /migrations
COPY --chmod=0755 migrate.sh /flyway/migrate.sh

# - every component has its own schema history table, so that components can share a database schema
# - wait about a minute for the database, so that the container can be started together with it
# - reject scripts that do not follow the Flyway naming scheme, instead of silently skipping them
# - no usage data: the container must work without internet access
ENV MIGRATIONS_COMPONENT=${COMPONENT} \
    FLYWAY_TABLE=flyway_schema_history_${COMPONENT} \
    FLYWAY_CONNECT_RETRIES=30 \
    FLYWAY_CONNECT_RETRIES_INTERVAL=2 \
    FLYWAY_VALIDATE_MIGRATION_NAMING=true \
    REDGATE_DISABLE_TELEMETRY=true

# an unprivileged user; everything is readable for an arbitrary user of the root group as well (OpenShift)
USER 10001:0
WORKDIR /flyway

ENTRYPOINT ["/flyway/migrate.sh"]
CMD ["migrate"]
