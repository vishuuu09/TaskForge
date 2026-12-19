#!/bin/sh
# TaskForge Maven wrapper (custom self-downloading script)
# Downloads Maven 3.9.6 to ~/.m2/wrapper/dists on first use

set -e

MAVEN_VERSION=3.9.6
MAVEN_DIR="apache-maven-${MAVEN_VERSION}"
MAVEN_HOME="${HOME}/.m2/wrapper/dists/${MAVEN_DIR}"
MAVEN_BIN="${MAVEN_HOME}/bin/mvn"
MAVEN_URL="https://archive.apache.org/dist/maven/maven-3/${MAVEN_VERSION}/binaries/${MAVEN_DIR}-bin.tar.gz"

if [ ! -x "$MAVEN_BIN" ]; then
    echo "Maven not found. Downloading Maven ${MAVEN_VERSION}..."
    MAVEN_TMP="$(mktemp -d)"
    curl -sSL "$MAVEN_URL" -o "$MAVEN_TMP/maven.tar.gz"
    tar -xzf "$MAVEN_TMP/maven.tar.gz" -C "$HOME/.m2/wrapper/dists" >/dev/null
    chmod +x "$MAVEN_BIN"
    rm -rf "$MAVEN_TMP"
fi

exec "$MAVEN_BIN" "$@"
