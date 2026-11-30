/*
 *  Copyright (c) 2025 Metaform Systems, Inc.
 *
 *  This program and the accompanying materials are made available under the
 *  terms of the Apache License, Version 2.0 which is available at
 *  https://www.apache.org/licenses/LICENSE-2.0
 *
 *  SPDX-License-Identifier: Apache-2.0
 *
 *  Contributors:
 *       Metaform Systems, Inc. - initial API and implementation
 *
 */

plugins {
    id("application")
    alias(libs.plugins.edc.build)
    alias(libs.plugins.shadow)
    alias(libs.plugins.docker)
}

dependencies {

    // the virtual control plane with DCP, SQL persistence, the HashiCorp Vault, the polling and the task-based (NATS)
    // state machine, NATS event publishing, NKey authentication, metrics and the console and OpenTelemetry monitors.
    // Which features are loaded is selected through the "edc.feature.*" configuration, see the README
    runtimeOnly(libs.edc.bom.controlplane)
    runtimeOnly(libs.bouncyCastle.bcprovJdk18on)
    runtimeOnly(libs.opentelemetry.exporter.otlp)
}

tasks.shadowJar {
    mergeServiceFiles()
    archiveFileName.set("${project.name}.jar")
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
}

application {
    mainClass.set("org.eclipse.edc.boot.system.runtime.BaseRuntime")
}

