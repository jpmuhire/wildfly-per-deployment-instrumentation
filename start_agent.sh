#!/usr/bin/env bash

# export SPLUNK_ACCESS_TOKEN=
# export SPLUNK_API_URL=https://api.eu0.signalfx.com
# export SPLUNK_INGEST_URL=https://ingest.eu0.signalfx.com
# export SPLUNK_GATEWAY_URL=unset
# export SPLUNK_HEC_URL=unset

/usr/local/bin/otelcol_darwin_arm64 --config agent_config_debug.yaml

brew install java
export PATH="/opt/homebrew/opt/openjdk/bin:$PATH"
java-application-server/wildfly-39.0.1.Final/bin/standalone.sh

# For the system Java wrappers to find this JDK, symlink it with
#   sudo ln -sfn /opt/homebrew/opt/openjdk/libexec/openjdk.jdk /Library/Java/JavaVirtualMachines/openjdk.jdk

# openjdk is keg-only, which means it was not symlinked into /opt/homebrew,
# because macOS provides similar software and installing this software in
# parallel can cause all kinds of trouble.

# If you need to have openjdk first in your PATH, run:
#   echo 'export PATH="/opt/homebrew/opt/openjdk/bin:$PATH"' >> ~/.zshrc

# For compilers to find openjdk you may need to set:
#   export CPPFLAGS="-I/opt/homebrew/opt/openjdk/include"


otel-cli span --endpoint http://localhost:4318 --service testservice --attrs service.name=val --name spanname
