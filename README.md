# RailWayJava17

Simple Java HTTP server running on Railway.

## Overview

A lightweight HTTP server built with Java 17's built-in `com.sun.net.httpserver` package and packaged as an executable fat JAR using Gradle. Responds with `Hello from Railway!` on all routes and binds to the port defined by the `PORT` environment variable (default: `8080`).

## Requirements

- Java 17+
- Gradle 8.5+ (or use the included `./gradlew` wrapper)

## Build

```bash
./gradlew build
```

The fat JAR will be produced at `build/libs/railway-java-app.jar`.

## Run

```bash
java -jar build/libs/railway-java-app.jar
```

The server starts on port `8080` by default. Override with the `PORT` environment variable:

```bash
PORT=9090 java -jar build/libs/railway-java-app.jar
```

## Deploy on Railway

Railway automatically detects the `Dockerfile` and builds a two-stage image:

1. **Build stage** — compiles the project with `gradle build`
2. **Runtime stage** — runs the JAR with `java -jar app.jar`

No additional configuration is required.
