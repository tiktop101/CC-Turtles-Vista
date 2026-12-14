#!/usr/bin/env bash

set -euo pipefail
cd "$(dirname "$0")"
base="$HOME/.m2/repository/com/tom/visturtle-deps"

install_artifact() {
    local aid="$1" ver="$2" file="$3"
    local dir="$base/$aid/$ver"
    mkdir -p "$dir"
    cp "libs/$file" "$dir/$aid-$ver.jar"
    cat > "$dir/$aid-$ver.pom" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.tom.visturtle-deps</groupId>
  <artifactId>$aid</artifactId>
  <version>$ver</version>
  <packaging>jar</packaging>
</project>
EOF
    echo "installed $aid $ver"
}

install_artifact vista 1.20-3.1.3-forge vista-1.20-3.1.3-forge.jar
install_artifact moonlight 1.20-2.16.39-forge moonlight-1.20-2.16.39-forge.jar
install_artifact architectury 9.2.14-forge architectury-9.2.14-forge.jar
