#!/bin/bash
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

cd "$SCRIPT_DIR/app1" && mvn clean package
cd "$SCRIPT_DIR/app2" && mvn clean package

WILDFLY_DEPLOYMENTS="$SCRIPT_DIR/wildfly-39.0.1.Final/standalone/deployments"

cp "$SCRIPT_DIR/app1/target/app1.war" "$WILDFLY_DEPLOYMENTS/"
cp "$SCRIPT_DIR/app2/target/app2.war" "$WILDFLY_DEPLOYMENTS/"
