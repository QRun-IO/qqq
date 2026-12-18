#!/usr/bin/env bash
# Copyright (c) 2026 QRunIO, LLC
# SPDX-License-Identifier: Apache-2.0
# Run inside the private Core job. Nothing is uploaded or added to a shared cache.
set -euo pipefail
umask 077
root=$PWD
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
export GIT_TERMINAL_PROMPT=0

checkout() {
  local repo=$1 sha=$2 path="$work/$1"
  git init -q "$path"
  git -C "$path" -c credential.helper= fetch -q --no-tags --depth=1 \
    "https://git.kof22.com/QRun-IO/$repo.git" "$sha"
  git -C "$path" checkout -q --detach "$sha"
  test "$(git -C "$path" rev-parse HEAD)" = "$sha"
  echo "$repo $sha"
}
checkout qbit-bom 5a848f2de783e45315863666c641018e2596e7af
checkout qbit-cdn aae5a610254e9a13880aeeaff7333cd19cf9d0c4

# Expose only the reviewed Maven files. Everything else comes from the Central proxy.
mkdir "$work/stage"
cat > "$work/settings.xml" <<EOF
<settings>
  <mirrors>
    <mirror><id>kof22-maven-proxy</id><mirrorOf>*,!pilot</mirrorOf><url>https://maven.kof22.com/maven2/</url></mirror>
  </mirrors>
  <profiles><profile><id>handoff</id><repositories>
    <repository><id>pilot</id><url>file://$work/stage</url>
      <releases><checksumPolicy>fail</checksumPolicy></releases>
      <snapshots><enabled>false</enabled></snapshots>
    </repository>
  </repositories>
  <!-- Checkstyle resolves guardrails as a plugin dependency. -->
  <pluginRepositories>
    <pluginRepository><id>pilot</id><url>file://$work/stage</url>
      <releases><checksumPolicy>fail</checksumPolicy></releases>
      <snapshots><enabled>false</enabled></snapshots>
    </pluginRepository>
  </pluginRepositories></profile></profiles>
  <activeProfiles><activeProfile>handoff</activeProfile></activeProfiles>
</settings>
EOF

build() {
  local dir=$1 name=$2
  shift 2
  (
    cd "$dir"
    mvn -B -ntp -s "$work/settings.xml" -Dmaven.repo.local="$work/$name-cache" \
      -Dproject.build.outputTimestamp="$(git log -1 --format=%ct)" "$@"
  )
}

stage() {
  local cache="$work/$1-cache" group=$2 artifact=$3 version=$4 ext file
  shift 4
  for ext in "$@"; do
    file="com/kingsrook/$group$artifact/$version/$artifact-$version.$ext"
    mkdir -p "$work/stage/$(dirname "$file")"
    cp "$cache/$file" "$work/stage/$file"
    (cd "$work/stage" && sha1sum "$file" | cut -d' ' -f1 > "$file.sha1" && sha256sum "$file")
  done
}

# The required maven job already ran the full Core suite, including Docker tests.
# Repackage that revision here without exposing a Docker socket to downstream builds.
build "$root" core -pl :qqq-parent-project,:qqq-bom-pom,:qqq-backend-core -am clean install -DskipTests
stage core qqq/ qqq-parent-project 4.3.0-RC.1 pom
stage core qqq/ qqq-bom-pom 4.3.0-RC.1 pom
stage core qqq/ qqq-backend-core 4.3.0-RC.1 pom jar
build "$work/qbit-bom" parent clean install
stage parent '' qbit-build-parent 3.0.0-RC.1 pom
stage parent '' qbit-guardrails 3.0.0-RC.1 pom jar
build "$work/qbit-cdn" cdn clean install
stage cdn qbits/ qbit-cdn 0.2.0-RC.1 pom jar

# Resolve the staged POMs from scratch with CDN as the only product dependency.
build "$root/.gitea/cdn-consumer" app clean verify
for file in "$work/stage"/com/kingsrook/qbit-guardrails/*/*.{pom,jar}; do
  cmp "$file" "$work/cdn-cache/${file#"$work/stage/"}"
done
count=0
for file in "$work/stage"/com/kingsrook/{qbit-build-parent,qqq/*,qbits/qbit-cdn}/*/*.{pom,jar}; do
  [[ -f $file ]] || continue
  cmp "$file" "$work/app-cache/${file#"$work/stage/"}"
  count=$((count + 1))
done
test "$count" = 7
echo 'Private Core to CDN consumer verification passed.'
